# Web performance benchmark

`run.mjs` is a CDP-driven benchmark for the production web build. It serves the
WASM distribution locally with the production cache policy, emulates the CPU,
network, viewport and user agent, mocks external services, and records
route-level milestones for:

| Route | Screen |
| --- | --- |
| `/` | Main map |
| `/merchant/20423` | Chit Hole Phuket Brewery place screen |
| `/areas/bitcoin-powerhouse` | Phuket Bitcoin area screen |
| `/events/193` | Bangtao Bitcoin Meetup event screen |

It has no npm dependency: it uses Node's built-in WebSocket and the Chrome
DevTools Protocol.

## Build and run

Build the production distribution first:

```bash
./gradlew :webApp:wasmJsBrowserDistribution
```

Then run the benchmark:

```bash
# Default: desktop + pixel-10a-wifi, cold cache, 4 routes, 5 samples each
node webApp/benchmark/run.mjs

# One Pixel 10a profile, write JSON for history tracking
node webApp/benchmark/run.mjs \
  --profiles pixel-10a-wifi \
  --routes /,/merchant/20423,/areas/bitcoin-powerhouse,/events/193 \
  --cache cold --runs 10 \
  --out webApp/benchmark/results/$(date -u +%F)-pixel-10a-wifi.json

# Other useful combinations
node webApp/benchmark/run.mjs --profiles desktop,pixel-10a-lte --cache both --runs 5
node webApp/benchmark/run.mjs --profiles pixel-10a-slow4g --routes / --runs 3
node webApp/benchmark/run.mjs --external live --profiles pixel-10a-wifi --runs 3
```

`--help` lists all options. The summary table is printed to stderr; JSON is
written to `--out` (or stdout when `--out` is omitted). Each run launches a
fresh Chromium process with a fresh profile, and the default cold run performs
one unmeasured warmup sample per profile/route before the measured samples.

Requirements:

- `chromium` on `PATH` (or pass `--chromium /path/to/chromium` / set `CHROMIUM_BIN`)
- Node 22+ for the built-in WebSocket and `zstd` support (Node 26 is what this
  harness was developed on)
- A fixed runner for meaningful long-term tracking; absolute numbers are
  hardware-dependent

## Profiles

Profiles live in `webApp/benchmark/config.json`. The Pixel 10a profiles model
the same hardware approximation:

| Setting | Value |
| --- | --- |
| Device | Google Pixel 10a (roughly Pixel 9a internals: Tensor G4, 8 GB RAM, Mali-G715 MP7) |
| OS / browser | Android 16, Chrome for Android user agent |
| Physical display | 1080×2424 (6.3", 20:9, ~422 ppi) |
| CSS screen | 412×924 at DPR 2.625 (1080/2.625 × 2424/2.625) |
| Emulated viewport | 412×848 portrait (leaves room for Chrome's UI, matching Playwright-style device descriptors) |
| CPU throttle | 4× via `Emulation.setCPUThrottlingRate` |
| JS / DOM | `hardwareConcurrency: 8`, mobile touch enabled |
| WebGL renderer | SwiftShader (`--use-angle=swiftshader --enable-unsafe-swiftshader`) |

Why the approximations: Chrome can emulate the viewport, DPR, UA, touch and
hardware concurrency exactly, but it cannot emulate a Tensor G4 or Mali-G715
GPU. CPU throttle is a relative multiplier, not a Tensor G4 model; calibrate it
on your benchmark runner if you want a closer proxy. SwiftShader gives stable
software rendering and removes host GPU/driver variance, at the cost of not
representing real Mali GPU performance. Use a dedicated physical Pixel 10a or
a fixed hardware runner if real-GPU numbers are required.

Network profiles are separate fields on each profile:

| Profile | RTT | Download | Upload |
| --- | ---: | ---: | ---: |
| `desktop` | none | none | none |
| `pixel-10a-wifi` | 20 ms | 20 Mbps | 10 Mbps |
| `pixel-10a-lte` | 70 ms | 10 Mbps | 5 Mbps |
| `pixel-10a-slow4g` | 150 ms | 1.6 Mbps | 750 kbps |

Network emulation uses
`Network.emulateNetworkConditions` with byte-per-second throughput converted
from the kbps values in the config. `pixel-10a-slow4g` matches Lighthouse's
`mobileSlow4G` preset; it is slow because the first-frame payload is ~6 MB
compressed (~18 MiB raw), so expect roughly 30+ seconds per load.

Add or edit profiles in `config.json` for a different device or network; use
`--renderer hardware` (and `--chromium` with GPU access) when testing the real
GPU path instead of SwiftShader.

## External services are mocked by default

`--external mock` (default) uses CDP `Fetch` interception:

- `api.btcmap.org/v4/places/20423`, `/v4/areas/bitcoin-powerhouse` and
  `/v4/events/193` return committed fixtures from `fixtures/api/`.
- Other `api.btcmap.org` GETs return `[]` (empty deltas/seed checks), and CORS
  preflight requests are answered locally. This keeps sync deterministic.
- `static.btcmap.org` and API image URLs return a 1×1 transparent PNG.
- `tiles.openfreemap.org` tile/sprite/glyph requests are failed immediately so
  map-tile network variance cannot affect route-loading metrics. Expect
  MapLibre mock errors in the sample's `consoleErrors`; route timing and
  exceptions remain valid.

Use `--external live` to measure with the real API/OpenFreeMap instead; this is
intended for occasional sanity checks, not long-term trend tracking. The
fixtures are point-in-time snapshots; refresh them if the route content or API
shape changes.

Track what the benchmark actually sees in each sample's `device` object
(userAgent, viewport, DPR, hardwareConcurrency, touch points) and `title`.

## Application performance marks

The measured milestones come from standard `performance.mark()` calls added to
`webApp/src/wasmJsMain/kotlin/org/btcmap/web/Main.kt`:

| Mark | Meaning |
| --- | --- |
| `btcmap:first-frame` | First Compose frame painted; `#startup` removed |
| `btcmap:services-ready` | SQLite opened, settings/font loaded, services built |
| `btcmap:deep-link-resolved` | Route data resolved (DB or API) before rendering |
| `btcmap:route:<path>` | Route changed and composed (e.g. `btcmap:route:/events/193`) |
| `btcmap:seed:places` / `events` / `comments` / `areas` | Bundled seeding phase completed |

The benchmark records the first occurrence of each mark, plus
`mapStyleLoadedMs` from the `/map-styles/*.json` resource timing when it lands
inside `--settle-ms`, and byte totals before first frame and route shown from
the Navigation/Resource Timing APIs.

## Output

The result JSON contains:

- `meta`: commit/branch, config, Chromium version, host CPU/arch, route/profile
  list, cache/external mode, and the full resolved `profileConfigs`.
- `samples`: one entry per load with `ok`, `error`, `title`, `device`,
  `marks`, `metrics`, `resources`, `exceptions`, `consoleErrors` and
  `fetchErrors`.
- `summary`: grouped `profile | cache | route` statistics with `n`, `median`,
  `mean`, `min`, `p10`, `p90`, `max` and `mad` for every numeric metric.

Example summary row:

```
profile         cache route              ok/n firstFrameMs       servicesMs       resolvedMs       routeShownMs
pixel-10a-wifi  cold  /                  5/5  3676.2 (3600–3750) 4092.1 (4000–4150) 4092.2 (4000–4150) 4559.0 (4450–4660)
```

## Tracking over time

Recommended setup for a regression signal:

1. Run on the **same physical runner** with the same Chromium binary, kernel and
   flags. Record `meta` with every result.
2. Keep device/network profiles and the route list unchanged; run at least 5–10
   samples per cell and use the **median** plus p10/p90 to see noise. Look at
   `mad` to judge stability.
3. Store one JSON per run in a timestamped history (a `perf-data` branch,
   CI artifact, or `webApp/benchmark/results/` if you choose to commit it).
   `meta.commit` makes each result traceable to a source revision.
4. Compare the rolling median of the last N runs and alert on regressions
   beyond a threshold (for example >10% on `routeShownMs` or `firstFrameMs`).
   For a version-to-version decision, run baseline and candidate **alternately
   in the same job** and compare paired differences; this cancels host drift.
5. Track deterministic byte totals (`bytesBeforeFirstFrame`,
   `bytesBeforeRouteShown`) alongside timings. They have no runner noise and
   catch accidental payload regressions immediately.

A small CI job can be added later around the same script: build the
distribution, run the pixel profile with a fixed runner, upload the JSON
artifact, and publish the summary. Keep the real CDN probe (headers, edge hit
ratio, TTFB) separate from this app-level benchmark.
