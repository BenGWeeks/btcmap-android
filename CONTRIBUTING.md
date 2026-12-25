# Contributing to BTC Map

For missing places or incorrect map data, start with the
[mapping guide](https://btcmap.org/join-us). For app bugs and feature requests,
check the [issue tracker](https://github.com/teambtcmap/btcmap-app/issues)
for an existing discussion. Keep suspected vulnerabilities private and follow
the [private reporting guidance](https://github.com/teambtcmap/btcmap-app/security) when available.

## Make a change

Branch from `master` and keep each pull request focused on one change.
Shared Kotlin code lives in `shared/` and Compose screens in `ui/`. The
Android, desktop and web apps live in `app/`, `desktopApp/` and `webApp/`.
See the [iOS simulator guide](iosApp/README.md) for the SwiftUI host.

Use the Gradle wrapper from the repository root. Gradle can provision the
JDK toolchains. Android builds use SDK platform 37.2. For the web build,
install Node.js and Yarn Classic and see the [web app guide](webApp/README.md).

Run the checks relevant to your change.

| Change | Command |
| --- | --- |
| Shared logic and Compose UI tests | `./gradlew :shared:jvmTest :ui:jvmTest` |
| Android build and lint | `./gradlew :app:assembleDebug :app:lintDebug` |
| Web compilation | `./gradlew :webApp:compileKotlinWasmJs` |

Add a regression test for a bug fix where practical. For shared UI changes,
try the affected flow on the platforms you can run and mention any gaps.

## Open a pull request

Start the title with a type, a colon and a space, followed by a short
description. For example, `fix: prevent duplicate saves` or
`feat: filter saved places by business type`. Use one of `feat`, `fix`, `perf`,
`refactor`, `chore`, `ci`, `docs`, `deps`, `test`, `build` or `style`.
An optional scope and breaking change marker are allowed, as in
`fix(map): restore zoom` or `feat!: update the API`. GitHub-generated
`Revert "…"` titles are also accepted.

Explain the problem and how the change addresses it. Link the related issue
or discussion if one exists. If your work depends on another pull request,
link it and describe the review order.

Use a `## Test plan for QA` heading. Include the steps a reviewer can follow,
the expected result and the checks you ran.

### Screenshots and recordings

For a visible change, include a screenshot or a short recording in the pull
request description. Show the same screen before and after a change, or just
the new screen for a new feature. For interactions such as zooming, a short
recording is more useful. Mention the device or browser and platform.

Use a public map location and remove private locations, account details,
tokens and notifications. Upload the media to GitHub or embed a public HTTPS
image. Check that reviewers can view it without access to your machine.

For changes with no visible effect, include a line such as
`No visible change because this updates contributor documentation.`

The **PR title, test plan and screenshots** check runs when a pull request
is ready for review and again when you edit it. It checks the title, summary,
test plan and evidence or explanation. It skips drafts and automated pull
requests. Reviewers still need to confirm the evidence opens and shows the
change.
