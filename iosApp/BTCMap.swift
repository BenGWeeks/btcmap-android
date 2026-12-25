import CoreLocation
import UserNotifications
import BTCMapKit
import SwiftUI

private struct MapHost: UIViewControllerRepresentable {
    let nearby: NearbyDriver
    func makeUIViewController(context: Context) -> UIViewController {
        MainKt.mainViewController(nearby: nearby)
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

@main
struct BTCMapApp: App {
    @UIApplicationDelegateAdaptor(NearbyDriver.self) private var nearby
    var body: some Scene {
        WindowGroup {
            MapHost(nearby: nearby).ignoresSafeArea()
        }
    }
}

// A visible, user-authorised location session. Do not request Always or restart
// location tracking on a background launch.
private final class NearbyDriver: NSObject, UIApplicationDelegate, CLLocationManagerDelegate,
    UNUserNotificationCenterDelegate, NearbyStarter, NearbyTracker {
    private lazy var location = CLLocationManager()
    private let center = UNUserNotificationCenter.current()
    private weak var session: NearbySession?
    private var starting = false
    private var requesting = false
    private let directions = "nearby.directions"
    private let category = "nearby.place"

    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        center.delegate = self
        NotificationCenter.default.addObserver(self, selector: #selector(resumeStart),
            name: UIApplication.didBecomeActiveNotification, object: nil)
        return true
    }

    func openSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) {
            UIApplication.shared.open(url)
        }
    }

    func start(session: NearbySession, requestPermissions: Bool) {
        let route = UNNotificationAction(identifier: directions, title: session.directionsLabel, options: [.foreground])
        center.setNotificationCategories([UNNotificationCategory(identifier: category, actions: [route],
            intentIdentifiers: [], options: [])])
        self.session = session
        starting = true
        requesting = requestPermissions
        location.delegate = self
        resumeStart()
    }

    @objc private func resumeStart() {
        guard starting, UIApplication.shared.applicationState == .active, let session else { return }
        switch location.authorizationStatus {
        case .notDetermined where requesting:
            location.requestWhenInUseAuthorization()
            return
        case .authorizedWhenInUse, .authorizedAlways:
            break
        default:
            starting = false
            session.unavailable()
            return
        }
        starting = false
        guard location.accuracyAuthorization == .fullAccuracy else { session.unavailable(); return }
        center.getNotificationSettings { settings in
            if settings.authorizationStatus == .notDetermined && self.requesting {
                self.center.requestAuthorization(options: [.alert, .sound]) { granted, _ in
                    DispatchQueue.main.async { self.begin(granted) }
                }
            } else {
                DispatchQueue.main.async { self.begin(settings.authorizationStatus == .authorized) }
            }
        }
    }

    private func begin(_ allowed: Bool) {
        guard let session else { return }
        guard allowed else { session.unavailable(); return }
        guard UIApplication.shared.applicationState == .active else { starting = true; return }
        guard session.activate(device: self) else { return }
        location.activityType = .fitness
        location.pausesLocationUpdatesAutomatically = false
        location.allowsBackgroundLocationUpdates = true
        location.showsBackgroundLocationIndicator = true
        location.startUpdatingLocation()
    }

    func setIdle(idle: Bool) {
        location.desiredAccuracy = idle ? kCLLocationAccuracyThreeKilometers : kCLLocationAccuracyNearestTenMeters
        location.distanceFilter = idle ? 500 : 40
    }

    func stopTracking() {
        starting = false
        center.removeDeliveredNotifications(withIdentifiers: ["nearby"])
        location.stopUpdatingLocation()
        location.allowsBackgroundLocationUpdates = false
        session = nil
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        if starting { resumeStart() }
        else if manager.authorizationStatus == .denied || manager.authorizationStatus == .restricted ||
                    manager.accuracyAuthorization != .fullAccuracy { session?.unavailable() }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        if (error as? CLError)?.code != .locationUnknown { session?.unavailable() }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let fix = locations.last else { return }
        session?.update(latitude: fix.coordinate.latitude, longitude: fix.coordinate.longitude,
                        accuracy: fix.horizontalAccuracy, speed: fix.speed,
                        epochMillis: Int64(fix.timestamp.timeIntervalSince1970 * 1000))
    }

    func post(placeId: Int64, title: String, body: String, latitude: Double, longitude: Double, receipt: NearbyReceipt) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        content.categoryIdentifier = category
        content.userInfo = ["place": String(placeId), "destination": "\(latitude),\(longitude)"]
        center.add(UNNotificationRequest(identifier: "nearby", content: content, trigger: nil)) { error in
            DispatchQueue.main.async { receipt.finish(accepted: error == nil) }
        }
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completion: @escaping (UNNotificationPresentationOptions) -> Void) {
        completion([.banner, .sound, .list])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completion: @escaping () -> Void) {
        let data = response.notification.request.content.userInfo
        DispatchQueue.main.async {
            defer { completion() }
            if response.actionIdentifier == self.directions, let target = data["destination"] as? String,
               let url = URL(string: "https://maps.apple.com/?daddr=" + target) {
                UIApplication.shared.open(url)
            } else if response.actionIdentifier == UNNotificationDefaultActionIdentifier,
                      let raw = data["place"] as? String, let id = Int64(raw) {
                NearbyLink.shared.open(id: id)
            }
        }
    }
}
