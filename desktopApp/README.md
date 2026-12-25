# BTC Map desktop app

## Windows release artifacts

The Windows release is built by Conveyor and published by
`./devtools deploy --windows` under the stable `/builds` site:

- CDN base: `https://cdn.static.btcmap.org/builds`
- Origin: `btcmap-api:/srv/http/static.btcmap.org/builds/`

Conveyor builds a versioned package named
`btcmap-<version>-<revision>.x64.msix`. Before uploading,
`prepare_windows_release_site` stages the files below with stable names, so
download links and the update feed never change.

| File | Stable URL | Purpose |
| --- | --- | --- |
| `btcmap.exe` | `https://cdn.static.btcmap.org/builds/btcmap.exe` | The Windows installer download. It installs the MSIX and trusts the certificate at `btcmap.crt`. |
| `btcmap.msix` | `https://cdn.static.btcmap.org/builds/btcmap.msix` | The current MSIX package, copied from Conveyor's versioned file and overwritten on every deploy. The update feed points here. |
| `btcmap.appinstaller` | `https://cdn.static.btcmap.org/builds/btcmap.appinstaller` | The MSIX update feed. Installed apps poll it in the background; its `MainPackage` URI points at the stable `btcmap.msix` and its own URI names this stable feed URL. |
| `btcmap.crt` | `https://cdn.static.btcmap.org/builds/btcmap.crt` | The self-signed signing certificate the installer trusts. |
| `metadata.properties` | `https://cdn.static.btcmap.org/builds/metadata.properties` | Conveyor's package metadata: version/revision, MSIX hash, package family name, site base URL and update-escape-hatch settings. Installed copies and the next Conveyor build read it. This is not the shared `builds/metadata.json` used by Android and the Linux AppImage. |

The names are derived from `app.fsname = btcmap` in `desktopApp/conveyor.conf`.
Conveyor bakes `btcmap.appinstaller` and `btcmap.crt` into the installer, so
those names must stay stable. `append-publisher-id-to-appinstaller` is disabled
so the feed keeps the plain `btcmap.appinstaller` name instead of gaining a
publisher-id suffix when Conveyor sees the old closed-beta metadata on the
server.

The generated download page, PowerShell installer, site copy of
`updatecheck.exe` and any macOS files are not published.

### Updates

Installed Windows copies use the App Installer background update mechanism
(`updates = background` in `conveyor.conf`). Each
`./devtools deploy --windows` run rewrites the feed, replaces the stable files
in place and purges their URLs from BunnyCDN so clients see the new build
immediately.

For existing installs to receive an update:

- Bump `versionName` and `versionCode` in `app/build.gradle.kts` for every
  release. The MSIX version is derived from them as
  `versionName.revision`; deploying the same version/revision again is not
  newer and will not be installed.
- Keep the same Conveyor signing root key (`conveyor.signing.key`) and the same
  `fsname`/package identity (`Btcmap_0benygh7zs3j8`). Changing either changes
  the Windows package identity and breaks updates.
- Keep `btcmap.appinstaller` at the same URL; it is the location installed
  copies remember.

The earlier closed-beta Windows files (`btcmap-beta.*`, `btc-map.*` and the
old `/desktop/release` layout) are not used by the release pipeline.
