#!/usr/bin/env node
// Reliable, CDP-driven cold/warm load benchmark for the BTC Map web app.
//
// Serves the production wasmJs distribution locally with the same Cache-Control
// policy as deploy/app.btcmap.org.caddy, emulates network/CPU/device profiles
// through Chrome DevTools Protocol, and mocks external map/API hosts so runs
// measure this app rather than OpenFreeMap/CDN conditions.
//
// Usage:
//   node webApp/benchmark/run.mjs --help

import { spawn, execFileSync } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import http from "node:http";
import os from "node:os";
import path from "node:path";
import zlib from "node:zlib";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(HERE, "../..");
const DEFAULT_CONFIG = path.join(HERE, "config.json");
const FIXTURES_DIR = path.join(HERE, "fixtures", "api");
const TRANSPARENT_PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
  "base64",
);

const HELP = `Usage: node webApp/benchmark/run.mjs [options]

Options:
  --dist <dir>          Production web distribution
                        (default: webApp/build/dist/wasmJs/productionExecutable)
  --config <file>       Profiles/routes config (default: webApp/benchmark/config.json)
  --routes <list>       Comma-separated route paths or names (default: all config routes)
  --profiles <list>     Comma-separated profile names (default: config defaultProfiles)
  --cache <mode>        cold, warm or both (default: cold)
  --runs <n>            Measured samples per profile/route/cache (default: 5)
  --warmup <n>          Unmeasured cold warmups per profile/route (default: 1)
  --external <mode>     mock or live (default: mock)
  --renderer <name>     Override profile renderer: swiftshader or hardware
  --chromium <binary>   Chromium executable (default: $CHROMIUM_BIN or chromium)
  --timeout <ms>        Per-load timeout (default: 120000)
  --seed-timeout <ms>   Warmup wait for bundled seeding (default: 60000)
  --settle-ms <ms>      Extra wait after route shown before collecting request
                        sizes/resources (default: 500)
  --out <file>          Write JSON result to file instead of stdout
  --help                Show this help

Examples:
  node webApp/benchmark/run.mjs --runs 5
  node webApp/benchmark/run.mjs --profiles pixel-10a-wifi --cache cold --runs 10 --out perf.json
  node webApp/benchmark/run.mjs --profiles desktop,pixel-10a-slow4g --cache both --runs 5
  node webApp/benchmark/run.mjs --external live --profiles pixel-10a-lte --runs 3
`;

function parseArgs(argv) {
  const args = {
    dist: path.join(REPO_ROOT, "webApp/build/dist/wasmJs/productionExecutable"),
    config: DEFAULT_CONFIG,
    routes: null,
    profiles: null,
    cache: "cold",
    runs: 5,
    warmup: 1,
    external: "mock",
    renderer: null,
    chromium: process.env.CHROMIUM_BIN || "chromium",
    timeout: 120000,
    seedTimeout: 60000,
    settleMs: 500,
    out: null,
  };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    const next = () => {
      if (i + 1 >= argv.length) throw new Error(`missing value for ${a}`);
      return argv[++i];
    };
    switch (a) {
      case "--help":
      case "-h":
        args.help = true;
        break;
      case "--dist":
        args.dist = path.resolve(next());
        break;
      case "--config":
        args.config = path.resolve(next());
        break;
      case "--routes":
        args.routes = next().split(",").map((v) => v.trim()).filter(Boolean);
        break;
      case "--profiles":
        args.profiles = next().split(",").map((v) => v.trim()).filter(Boolean);
        break;
      case "--cache":
        args.cache = next();
        break;
      case "--runs":
        args.runs = Number(next());
        break;
      case "--warmup":
        args.warmup = Number(next());
        break;
      case "--external":
        args.external = next();
        break;
      case "--renderer":
        args.renderer = next();
        break;
      case "--chromium":
        args.chromium = next();
        break;
      case "--timeout":
        args.timeout = Number(next());
        break;
      case "--seed-timeout":
        args.seedTimeout = Number(next());
        break;
      case "--settle-ms":
        args.settleMs = Number(next());
        break;
      case "--out":
        args.out = path.resolve(next());
        break;
      default:
        throw new Error(`unknown option: ${a}`);
    }
  }
  if (args.cache !== "cold" && args.cache !== "warm" && args.cache !== "both") {
    throw new Error("--cache must be cold, warm or both");
  }
  if (args.external !== "mock" && args.external !== "live") {
    throw new Error("--external must be mock or live");
  }
  if (!Number.isFinite(args.runs) || args.runs < 1) throw new Error("--runs must be >= 1");
  if (!Number.isFinite(args.warmup) || args.warmup < 0) throw new Error("--warmup must be >= 0");
  return args;
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function runGit(args) {
  try {
    return execFileSync("git", args, { cwd: REPO_ROOT, encoding: "utf8" }).trim();
  } catch {
    return null;
  }
}

function quantile(sorted, q) {
  if (sorted.length === 0) return null;
  if (sorted.length === 1) return sorted[0];
  const pos = (sorted.length - 1) * q;
  const lo = Math.floor(pos);
  const hi = Math.ceil(pos);
  return sorted[lo] + (sorted[hi] - sorted[lo]) * (pos - lo);
}

function summarize(values) {
  const finite = values.filter((v) => typeof v === "number" && Number.isFinite(v)).sort((a, b) => a - b);
  if (finite.length === 0) return null;
  const median = quantile(finite, 0.5);
  const deviations = finite.map((v) => Math.abs(v - median)).sort((a, b) => a - b);
  return {
    n: finite.length,
    median,
    mean: finite.reduce((a, b) => a + b, 0) / finite.length,
    min: finite[0],
    p10: quantile(finite, 0.1),
    p90: quantile(finite, 0.9),
    max: finite[finite.length - 1],
    mad: quantile(deviations, 0.5),
  };
}

// ---------------------------------------------------------------------------
// Local production-like static server
// ---------------------------------------------------------------------------

const MIME = {
  ".html": "text/html; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".mjs": "text/javascript; charset=utf-8",
  ".wasm": "application/wasm",
  ".json": "application/json",
  ".ttf": "font/ttf",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".ico": "image/x-icon",
  ".css": "text/css; charset=utf-8",
  ".txt": "text/plain; charset=utf-8",
  ".xml": "application/xml",
};
const COMPRESSIBLE = new Set([".html", ".js", ".mjs", ".wasm", ".json", ".ttf", ".svg", ".css", ".txt", ".xml", ".cvr"]);

function loadDist(distDir) {
  if (!fs.existsSync(distDir)) {
    throw new Error(`distribution directory not found: ${distDir} (run ./gradlew :webApp:wasmJsBrowserDistribution first)`);
  }
  const files = new Map();
  const walk = (dir) => {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) walk(full);
      else files.set("/" + path.relative(distDir, full).split(path.sep).join("/"), full);
    }
  };
  walk(distDir);
  return files;
}

function cacheControlFor(pathname, isSpaFallback) {
  if (isSpaFallback) return "public, max-age=300";
  if (pathname === "/" || pathname === "/index.html" || pathname.endsWith(".html")) {
    return "public, max-age=0, s-maxage=300, must-revalidate";
  }
  if (pathname.startsWith("/bundles/") || pathname.startsWith("/map-styles/")) {
    return "public, max-age=86400";
  }
  if (pathname.endsWith(".js") || pathname.endsWith(".mjs") || pathname === "/sqlite3.wasm") {
    return "public, max-age=0, s-maxage=300, must-revalidate";
  }
  if ((pathname.endsWith(".wasm") && pathname !== "/sqlite3.wasm") || pathname.endsWith(".ttf")) {
    return "public, max-age=31536000, immutable";
  }
  return "public, max-age=0, s-maxage=300, must-revalidate";
}

function createStaticServer(distDir, files) {
  const compressedCache = new Map();
  const responseFor = (filePath, encoding) => {
    const key = `${filePath}\0${encoding}`;
    let cached = compressedCache.get(key);
    if (!cached) {
      const raw = fs.readFileSync(filePath);
      const ext = path.extname(filePath).toLowerCase();
      const contentEncoding = COMPRESSIBLE.has(ext) && encoding === "zstd" ? "zstd"
        : COMPRESSIBLE.has(ext) && encoding === "gzip" ? "gzip"
        : null;
      let body = raw;
      if (contentEncoding === "zstd" && typeof zlib.zstdCompressSync === "function") {
        body = zlib.zstdCompressSync(raw);
      } else if (contentEncoding === "gzip") {
        body = zlib.gzipSync(raw, { level: 6 });
      } else if (contentEncoding === "zstd") {
        body = zlib.gzipSync(raw, { level: 6 });
      }
      const actualEncoding = contentEncoding === "zstd" && typeof zlib.zstdCompressSync !== "function"
        ? "gzip"
        : contentEncoding;
      const hash = crypto.createHash("sha256").update(raw).digest("hex").slice(0, 16);
      cached = {
        body,
        contentType: MIME[ext] || "application/octet-stream",
        contentEncoding: actualEncoding,
        etag: `W/"${hash}${actualEncoding ? `-${actualEncoding}` : ""}"`,
      };
      compressedCache.set(key, cached);
    }
    return cached;
  };

  const server = http.createServer((req, res) => {
    try {
      const url = new URL(req.url, "http://127.0.0.1");
      let pathname;
      try {
        pathname = decodeURIComponent(url.pathname);
      } catch {
        res.writeHead(400);
        res.end("bad path");
        return;
      }
      if (pathname === "/") pathname = "/index.html";
      let filePath = files.get(pathname);
      let isSpaFallback = false;
      if (!filePath) {
        const ext = path.extname(pathname);
        if (ext && ext !== ".html") {
          res.writeHead(404, { "Content-Type": "text/plain" });
          res.end("not found");
          return;
        }
        filePath = files.get("/index.html");
        isSpaFallback = true;
      }
      const accept = String(req.headers["accept-encoding"] || "");
      const encoding = accept.includes("zstd") && typeof zlib.zstdCompressSync === "function"
        ? "zstd"
        : accept.includes("gzip") ? "gzip" : null;
      const asset = responseFor(filePath, encoding);
      const headers = {
        "Content-Type": asset.contentType,
        "Cache-Control": cacheControlFor(pathname, isSpaFallback),
        "ETag": asset.etag,
        "X-Content-Type-Options": "nosniff",
      };
      if (asset.contentEncoding) {
        headers["Content-Encoding"] = asset.contentEncoding;
        headers["Vary"] = "Accept-Encoding";
      }
      const ifNoneMatch = req.headers["if-none-match"];
      if (ifNoneMatch && String(ifNoneMatch).split(",").some((v) => v.trim() === asset.etag)) {
        res.writeHead(304, headers);
        res.end();
        return;
      }
      headers["Content-Length"] = asset.body.length;
      res.writeHead(200, headers);
      if (req.method === "HEAD") res.end();
      else res.end(asset.body);
    } catch (error) {
      res.writeHead(500, { "Content-Type": "text/plain" });
      res.end(String(error));
    }
  });
  return new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(0, "127.0.0.1", () => {
      const address = server.address();
      resolve({ server, port: address.port, origin: `http://127.0.0.1:${address.port}` });
    });
  });
}

// ---------------------------------------------------------------------------
// Minimal CDP client
// ---------------------------------------------------------------------------

class CDP {
  constructor(ws) {
    this.ws = ws;
    this.id = 0;
    this.pending = new Map();
    this.listeners = new Map();
    ws.onmessage = (event) => {
      const message = JSON.parse(event.data);
      if (message.id && this.pending.has(message.id)) {
        const { resolve, reject } = this.pending.get(message.id);
        this.pending.delete(message.id);
        if (message.error) reject(new Error(JSON.stringify(message.error)));
        else resolve(message.result);
      } else if (message.method) {
        for (const fn of this.listeners.get(message.method) || []) {
          try {
            const result = fn(message.params, message.sessionId);
            if (result && typeof result.catch === "function") result.catch(() => {});
          } catch {
            // A listener error must not break the CDP reader loop.
          }
        }
      }
    };
  }

  send(method, params = {}, sessionId) {
    const id = ++this.id;
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      const payload = { id, method, params };
      if (sessionId) payload.sessionId = sessionId;
      this.ws.send(JSON.stringify(payload));
    });
  }

  on(method, fn) {
    if (!this.listeners.has(method)) this.listeners.set(method, []);
    this.listeners.get(method).push(fn);
    return () => {
      const list = this.listeners.get(method) || [];
      const index = list.indexOf(fn);
      if (index >= 0) list.splice(index, 1);
    };
  }
}

async function launchBrowser({ chromium, profileDir, renderer, windowSize }) {
  const args = [
    "--headless=new",
    "--no-first-run",
    "--no-default-browser-check",
    "--disable-background-networking",
    "--disable-component-update",
    "--disable-sync",
    "--metrics-recording-only",
    "--disable-default-apps",
    "--mute-audio",
    "--hide-scrollbars",
    "--disable-dev-shm-usage",
    `--window-size=${windowSize.width},${windowSize.height}`,
    ...(renderer === "swiftshader"
      ? ["--use-angle=swiftshader", "--enable-unsafe-swiftshader"]
      : ["--enable-gpu", "--ignore-gpu-blocklist"]),
    "--remote-debugging-port=0",
    `--user-data-dir=${profileDir}`,
    "about:blank",
  ];
  const proc = spawn(chromium, args, { stdio: ["ignore", "ignore", "pipe"] });
  let stderr = "";
  let wsUrl;
  try {
    wsUrl = await new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error(`Chromium did not start:\n${stderr}`)), 15000);
      proc.stderr.on("data", (chunk) => {
        stderr += chunk.toString();
        const match = stderr.match(/DevTools listening on (ws:\/\/[^\s]+)/);
        if (match) {
          clearTimeout(timer);
          resolve(match[1]);
        }
      });
      proc.once("error", (error) => {
        clearTimeout(timer);
        reject(error);
      });
      proc.once("exit", (code) => {
        clearTimeout(timer);
        reject(new Error(`Chromium exited (${code}):\n${stderr}`));
      });
    });
  } catch (error) {
    proc.kill("SIGKILL");
    throw error;
  }
  const ws = new WebSocket(wsUrl);
  await new Promise((resolve, reject) => {
    ws.onopen = resolve;
    ws.onerror = reject;
  });
  const cdp = new CDP(ws);
  const version = await cdp.send("Browser.getVersion");
  return { proc, ws, cdp, version, args };
}

async function closeBrowser(browser, profileDir) {
  try {
    browser.ws?.close();
  } catch {
    // ignore
  }
  try {
    browser.proc.kill("SIGKILL");
  } catch {
    // ignore
  }
  await new Promise((resolve) => {
    if (browser.proc.exitCode !== null || browser.proc.killed) return resolve();
    const timer = setTimeout(resolve, 1000);
    browser.proc.once("exit", () => {
      clearTimeout(timer);
      resolve();
    });
  });
  if (profileDir) {
    try {
      fs.rmSync(profileDir, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
    } catch {
      // A leftover temp profile is harmless.
    }
  }
}

// ---------------------------------------------------------------------------
// Mock external hosts
// ---------------------------------------------------------------------------

const fixtures = new Map([
  ["/v4/places/20423", fs.readFileSync(path.join(FIXTURES_DIR, "places/20423.json"), "utf8")],
  ["/v4/areas/bitcoin-powerhouse", fs.readFileSync(path.join(FIXTURES_DIR, "areas/bitcoin-powerhouse.json"), "utf8")],
  ["/v4/events/193", fs.readFileSync(path.join(FIXTURES_DIR, "events/193.json"), "utf8")],
]);

function responseHeaders(contentType, extra = []) {
  return [
    { name: "Content-Type", value: contentType },
    { name: "Access-Control-Allow-Origin", value: "*" },
    ...extra,
  ];
}

async function fulfill(cdp, sessionId, requestId, status, body, contentType, extra = [], method = "GET") {
  const headers = responseHeaders(contentType, extra);
  const params = {
    requestId,
    responseCode: status,
    responseHeaders: headers,
  };
  if (body != null && method !== "HEAD") {
    params.body = Buffer.from(body).toString("base64");
  }
  await cdp.send("Fetch.fulfillRequest", params, sessionId);
}

async function handleMockFetch(cdp, sessionId, params) {
  const { requestId, request } = params;
  const url = new URL(request.url);
  const host = url.hostname;
  try {
    if (host === "api.btcmap.org") {
      if (request.method === "OPTIONS") {
        const requestedHeaders = request.headers["Access-Control-Request-Headers"] ||
          request.headers["access-control-request-headers"] || "Authorization, Content-Type";
        await fulfill(cdp, sessionId, requestId, 204, null, "text/plain", [
          { name: "Access-Control-Allow-Methods", value: "GET, POST, PATCH, DELETE, OPTIONS" },
          { name: "Access-Control-Allow-Headers", value: requestedHeaders },
          { name: "Access-Control-Max-Age", value: "600" },
        ], request.method);
        return;
      }
      if (url.pathname.endsWith("/image")) {
        await fulfill(cdp, sessionId, requestId, 200, TRANSPARENT_PNG, "image/png", [
          { name: "Cache-Control", value: "no-store" },
        ], request.method);
        return;
      }
      if (fixtures.has(url.pathname)) {
        await fulfill(cdp, sessionId, requestId, 200, fixtures.get(url.pathname), "application/json; charset=utf-8", [
          { name: "Cache-Control", value: "no-store" },
        ], request.method);
        return;
      }
      // List/delta endpoints (places, events, place-comments, areas, notes)
      // decode JSON arrays; an empty array keeps sync deterministic and offline.
      await fulfill(cdp, sessionId, requestId, 200, "[]", "application/json; charset=utf-8", [
        { name: "Cache-Control", value: "no-store" },
      ], request.method);
      return;
    }
    if (host === "static.btcmap.org") {
      await fulfill(cdp, sessionId, requestId, 200, TRANSPARENT_PNG, "image/png", [
        { name: "Cache-Control", value: "no-store" },
      ], request.method);
      return;
    }
    // tiles.openfreemap.org: fail immediately so tile/network variance cannot
    // leak into route-loading metrics.
    await cdp.send("Fetch.failRequest", { requestId, errorReason: "BlockedByClient" }, sessionId);
  } catch {
    try {
      await cdp.send("Fetch.failRequest", { requestId, errorReason: "Failed" }, sessionId);
    } catch {
      // The target may already be gone.
    }
  }
}

// ---------------------------------------------------------------------------
// One page load
// ---------------------------------------------------------------------------

function dispatchMarksExpression() {
  return `performance.getEntriesByType("mark").map((entry) => [entry.name, entry.startTime])`;
}

async function readMarks(cdp, sessionId) {
  const result = await cdp.send("Runtime.evaluate", {
    expression: `JSON.stringify(${dispatchMarksExpression()})`,
    returnByValue: true,
  }, sessionId);
  if (!result?.result?.value) return [];
  return JSON.parse(result.result.value);
}

async function waitForMarks(cdp, sessionId, predicate, timeoutMs, startTime) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    let marks = [];
    try {
      marks = await readMarks(cdp, sessionId);
    } catch {
      // The execution context is replaced during navigation; retry.
    }
    if (predicate(marks)) return { marks, timedOut: false };
    await sleep(10);
  }
  return { marks: [], timedOut: true };
}

function markMap(marks) {
  const map = {};
  for (const [name, time] of marks) {
    if (!(name in map)) map[name] = time;
  }
  return map;
}

function entrySize(entry) {
  return entry.transferSize || entry.encodedBodySize || entry.decodedBodySize || 0;
}

function bytesUntil(navigation, resources, limit) {
  let total = 0;
  if (navigation && navigation.startTime <= limit) total += entrySize(navigation);
  for (const resource of resources) {
    if (resource.responseEnd <= limit) total += entrySize(resource);
  }
  return total;
}

async function configurePage(cdp, sessionId, profile, external) {
  await cdp.send("Page.enable", {}, sessionId);
  await cdp.send("Runtime.enable", {}, sessionId);
  await cdp.send("Network.enable", {}, sessionId);

  const vp = profile.viewport;
  const orientation = vp.mobile
    ? { type: "portraitPrimary", angle: 0 }
    : { type: "landscapePrimary", angle: 0 };
  await cdp.send("Emulation.setDeviceMetricsOverride", {
    width: vp.width,
    height: vp.height,
    deviceScaleFactor: vp.deviceScaleFactor,
    mobile: !!vp.mobile,
    screenWidth: vp.screenWidth ?? vp.width,
    screenHeight: vp.screenHeight ?? vp.height,
    screenOrientation: orientation,
  }, sessionId);
  if (vp.mobile) {
    await cdp.send("Emulation.setTouchEmulationEnabled", { enabled: true, maxTouchPoints: 5 }, sessionId);
  }
  if (vp.userAgent) {
    await cdp.send("Emulation.setUserAgentOverride", {
      userAgent: vp.userAgent.replaceAll("{chromeMajor}", profile._chromeMajor),
      acceptLanguage: "en-US,en;q=0.9",
      platform: vp.platform || "",
    }, sessionId);
  }
  if (vp.hardwareConcurrency) {
    try {
      await cdp.send("Emulation.setHardwareConcurrencyOverride", {
        hardwareConcurrency: vp.hardwareConcurrency,
      }, sessionId);
    } catch {
      // Older Chromium may not support this; it does not affect the app logic.
    }
  }
  await cdp.send("Emulation.setEmulatedMedia", {
    features: [
      { name: "prefers-color-scheme", value: "light" },
      { name: "prefers-reduced-motion", value: "no-preference" },
    ],
  }, sessionId);

  if (profile.cpuThrottlingRate > 1) {
    await cdp.send("Emulation.setCPUThrottlingRate", { rate: profile.cpuThrottlingRate }, sessionId);
  }
  if (profile.network) {
    await cdp.send("Network.emulateNetworkConditions", {
      offline: false,
      latency: profile.network.latencyMs,
      downloadThroughput: (profile.network.downloadKbps * 1000) / 8,
      uploadThroughput: (profile.network.uploadKbps * 1000) / 8,
      connectionType: "cellular4g",
    }, sessionId);
  }
}

async function openPage(browser, profile, external) {
  const { cdp } = browser;
  const { targetId } = await cdp.send("Target.createTarget", { url: "about:blank" });
  const { sessionId } = await cdp.send("Target.attachToTarget", { targetId, flatten: true });
  await configurePage(cdp, sessionId, profile, external);

  const errors = { exceptions: [], consoleErrors: [], fetchErrors: [] };
  const unsubscribers = [];
  const listen = (method, fn) => {
    unsubscribers.push(cdp.on(method, (params, sid) => {
      if (sid === sessionId) fn(params);
    }));
  };
  listen("Runtime.exceptionThrown", (params) => {
    const details = params.exceptionDetails;
    const description = details?.exception?.description || details?.text || "exception";
    if (errors.exceptions.length < 10) errors.exceptions.push(description.slice(0, 500));
  });
  listen("Runtime.consoleAPICalled", (params) => {
    if (params.type !== "error") return;
    const text = (params.args || []).map((arg) => arg.value ?? arg.description ?? "").join(" ");
    if (errors.consoleErrors.length < 10) errors.consoleErrors.push(text.slice(0, 500));
  });

  if (external === "mock") {
    await cdp.send("Fetch.enable", {
      patterns: [
        { urlPattern: "https://api.btcmap.org/*", requestStage: "Request" },
        { urlPattern: "https://tiles.openfreemap.org/*", requestStage: "Request" },
        { urlPattern: "https://static.btcmap.org/*", requestStage: "Request" },
      ],
    }, sessionId);
    listen("Fetch.requestPaused", (params) => {
      handleMockFetch(cdp, sessionId, params).catch((error) => {
        if (errors.fetchErrors.length < 10) errors.fetchErrors.push(String(error).slice(0, 300));
      });
    });
  }

  return { targetId, sessionId, errors, unsubscribers };
}

async function closePage(browser, page) {
  for (const unsubscribe of page.unsubscribers) unsubscribe();
  try {
    await browser.cdp.send("Target.closeTarget", { targetId: page.targetId });
  } catch {
    // ignore
  }
}

async function navigateAndWait(browser, page, origin, route, opts) {
  const { cdp } = browser;
  const routeMark = `btcmap:route:${route.path}`;
  const result = await cdp.send("Page.navigate", { url: `${origin}${route.path}` }, page.sessionId);
  if (result?.errorText) {
    return { ok: false, error: `navigation failed: ${result.errorText}` };
  }
  const wait = await waitForMarks(
    cdp,
    page.sessionId,
    (marks) => marks.some(([name]) => name === routeMark),
    opts.timeout,
  );
  if (wait.timedOut) {
    let title = "";
    try {
      const evalRes = await cdp.send("Runtime.evaluate", {
        expression: `JSON.stringify({ title: document.title, href: location.href, ready: document.documentElement?.getAttribute("data-app-ready") })`,
        returnByValue: true,
      }, page.sessionId);
      title = evalRes?.result?.value || "";
    } catch {
      // ignore
    }
    return {
      ok: false,
      error: `timeout waiting for ${routeMark} (${title})`,
      marks: markMap(wait.marks),
    };
  }
  if (opts.settleMs > 0) await sleep(opts.settleMs);
  return { ok: true, marks: markMap(wait.marks) };
}

async function collectPageMetrics(browser, page, route, opts) {
  const { cdp } = browser;
  const routeMark = `btcmap:route:${route.path}`;
  const evalResult = await cdp.send("Runtime.evaluate", {
    expression: `JSON.stringify({
      title: document.title,
      href: location.href,
      readyState: document.readyState,
      appReady: document.documentElement?.getAttribute("data-app-ready"),
      device: {
        userAgent: navigator.userAgent,
        hardwareConcurrency: navigator.hardwareConcurrency,
        width: innerWidth,
        height: innerHeight,
        dpr: devicePixelRatio,
        touchPoints: navigator.maxTouchPoints,
      },
      marks: performance.getEntriesByType("mark").map((entry) => [entry.name, entry.startTime]),
      navigation: performance.getEntriesByType("navigation").map((entry) => ({
        name: entry.name, startTime: entry.startTime, duration: entry.duration, responseEnd: entry.responseEnd,
        domContentLoadedEventEnd: entry.domContentLoadedEventEnd, loadEventEnd: entry.loadEventEnd,
        transferSize: entry.transferSize, encodedBodySize: entry.encodedBodySize, decodedBodySize: entry.decodedBodySize
      })),
      resources: performance.getEntriesByType("resource").map((entry) => ({
        name: entry.name, initiatorType: entry.initiatorType, startTime: entry.startTime, duration: entry.duration,
        responseEnd: entry.responseEnd, transferSize: entry.transferSize,
        encodedBodySize: entry.encodedBodySize, decodedBodySize: entry.decodedBodySize
      })),
    })`,
    returnByValue: true,
  }, page.sessionId);
  const data = JSON.parse(evalResult.result.value);
  const marks = markMap(data.marks);
  const navigation = data.navigation?.[0] || null;
  const resources = data.resources || [];
  const firstFrameMs = marks["btcmap:first-frame"] ?? null;
  const routeShownMs = marks[routeMark] ?? null;
  const styleResource = resources
    .filter((resource) => resource.name.includes("/map-styles/") && resource.name.endsWith(".json"))
    .sort((a, b) => a.responseEnd - b.responseEnd)[0];
  return {
    title: data.title,
    href: data.href,
    appReady: data.appReady,
    device: data.device,
    routeShown: routeShownMs != null,
    metrics: {
      firstFrameMs,
      servicesReadyMs: marks["btcmap:services-ready"] ?? null,
      deepLinkResolvedMs: marks["btcmap:deep-link-resolved"] ?? null,
      routeShownMs,
      placesSeedMs: marks["btcmap:seed:places"] ?? null,
      eventsSeedMs: marks["btcmap:seed:events"] ?? null,
      commentsSeedMs: marks["btcmap:seed:comments"] ?? null,
      areasSeedMs: marks["btcmap:seed:areas"] ?? null,
      mapStyleLoadedMs: styleResource ? styleResource.responseEnd : null,
      bytesBeforeFirstFrame: firstFrameMs != null ? bytesUntil(navigation, resources, firstFrameMs) : null,
      bytesBeforeRouteShown: routeShownMs != null ? bytesUntil(navigation, resources, routeShownMs) : null,
      navigation: navigation
        ? {
            domContentLoadedEventEnd: navigation.domContentLoadedEventEnd,
            loadEventEnd: navigation.loadEventEnd,
            transferSize: navigation.transferSize,
            encodedBodySize: navigation.encodedBodySize,
            decodedBodySize: navigation.decodedBodySize,
          }
        : null,
    },
    resources: resources.map((resource) => ({
      name: resource.name,
      initiatorType: resource.initiatorType,
      startTime: resource.startTime,
      responseEnd: resource.responseEnd,
      transferSize: resource.transferSize,
      encodedBodySize: resource.encodedBodySize,
      decodedBodySize: resource.decodedBodySize,
    })),
  };
}

async function loadWarmup(browser, page, origin, route, opts) {
  const ready = await navigateAndWait(browser, page, origin, route, opts);
  if (!ready.ok) return ready;
  const seedMarks = ["btcmap:seed:places", "btcmap:seed:events", "btcmap:seed:comments", "btcmap:seed:areas"];
  const wait = await waitForMarks(
    browser.cdp,
    page.sessionId,
    (marks) => seedMarks.every((name) => marks.some(([entryName]) => entryName === name)),
    opts.seedTimeout,
  );
  // If seeding does not finish (for example on an intentionally restricted
  // mock), still proceed after logging the timeout in the caller's summary.
  await sleep(100);
  return { ok: true, seedsFinished: !wait.timedOut };
}

async function measureSample({ args, profileName, profile, route, cacheMode, runIndex, origin }) {
  const profileDir = fs.mkdtempSync(path.join(os.tmpdir(), "btcmap-bench-"));
  let browser = null;
  const sample = {
    profile: profileName,
    cache: cacheMode,
    route: route.name,
    path: route.path,
    run: runIndex,
    ok: false,
    error: null,
    title: null,
    href: null,
    device: null,
    marks: null,
    metrics: null,
    resources: null,
    exceptions: [],
    consoleErrors: [],
    fetchErrors: [],
    seedsFinished: null,
  };
  try {
    browser = await launchBrowser({
      chromium: args.chromium,
      profileDir,
      renderer: profile.renderer,
      windowSize: profile.viewport,
    });
    const chromeMajor = (browser.version.product.match(/\/(\d+)/) || [, "159"])[1];
    if (!chromiumVersion) chromiumVersion = browser.version.product;
    const resolvedProfile = { ...profile, _chromeMajor: chromeMajor };
    const page = await openPage(browser, resolvedProfile, args.external);
    const navOpts = {
      timeout: args.timeout,
      seedTimeout: args.seedTimeout,
      settleMs: args.settleMs,
    };
    try {
      if (cacheMode === "warm") {
        const warm = await loadWarmup(browser, page, origin, route, navOpts);
        if (!warm.ok) {
          sample.error = warm.error || "warmup failed";
          return sample;
        }
        sample.seedsFinished = warm.seedsFinished;
        // Clear error arrays so only the measured reload counts.
        page.errors.exceptions.length = 0;
        page.errors.consoleErrors.length = 0;
        page.errors.fetchErrors.length = 0;
      }
      const ready = await navigateAndWait(browser, page, origin, route, navOpts);
      if (!ready.ok) {
        sample.error = ready.error;
        sample.marks = ready.marks || null;
        return sample;
      }
      const collected = await collectPageMetrics(browser, page, route, navOpts);
      sample.ok = collected.routeShown && (collected.appReady === "true");
      sample.title = collected.title;
      sample.href = collected.href;
      sample.device = collected.device;
      sample.marks = ready.marks;
      sample.metrics = collected.metrics;
      sample.resources = collected.resources;
      sample.exceptions = [...page.errors.exceptions];
      sample.consoleErrors = [...page.errors.consoleErrors];
      sample.fetchErrors = [...page.errors.fetchErrors];
      if (!sample.ok) sample.error = "route was shown but appReady/routeShown check failed";
      return sample;
    } finally {
      await closePage(browser, page);
    }
  } catch (error) {
    sample.error = error instanceof Error ? error.message : String(error);
    return sample;
  } finally {
    if (browser) await closeBrowser(browser, profileDir);
    else {
      try {
        fs.rmSync(profileDir, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
      } catch {
        // ignore
      }
    }
  }
}

// ---------------------------------------------------------------------------
// Main
// ---------------------------------------------------------------------------

const args = parseArgs(process.argv.slice(2));
if (args.help) {
  process.stdout.write(HELP);
  process.exit(0);
}

const config = JSON.parse(fs.readFileSync(args.config, "utf8"));
const routes = args.routes
  ? args.routes.map((item) => config.routes.find((r) => r.path === item || r.name === item) ||
      (item.startsWith("/") ? { name: item, path: item } : null)).filter(Boolean)
  : config.routes;
if (routes.length === 0) throw new Error("no routes selected");
const profileNames = args.profiles || config.defaultProfiles || ["desktop"];
const profiles = profileNames.map((name) => {
  const profile = config.profiles?.[name];
  if (!profile) throw new Error(`unknown profile: ${name}`);
  const copy = structuredClone(profile);
  if (args.renderer) copy.renderer = args.renderer;
  return [name, copy];
});
const cacheModes = args.cache === "both" ? ["cold", "warm"] : [args.cache];
const distDir = path.resolve(args.dist);
const distFiles = loadDist(distDir);
const server = await createStaticServer(distDir, distFiles);

const meta = {
  schemaVersion: 1,
  generatedAt: new Date().toISOString(),
  commit: runGit(["rev-parse", "HEAD"]),
  branch: runGit(["rev-parse", "--abbrev-ref", "HEAD"]),
  dist: distDir,
  node: process.version,
  platform: process.platform,
  arch: process.arch,
  cpu: os.cpus()[0]?.model || "unknown",
  cpuCount: os.cpus().length,
  chromium: args.chromium,
  config: path.relative(REPO_ROOT, args.config),
  routes: routes.map((route) => route.path),
  profiles: profileNames,
  cache: args.cache,
  runs: args.runs,
  warmup: args.warmup,
  external: args.external,
  profileConfigs: Object.fromEntries(profiles.map(([name, profile]) => [name, profile])),
};

const samples = [];
let chromiumVersion = null;

try {
  for (const [profileName, profile] of profiles) {
    for (const route of routes) {
      for (const cacheMode of cacheModes) {
        if (cacheMode === "cold") {
          for (let i = 0; i < args.warmup; i++) {
            const warmupSample = await measureSample({
              args,
              profileName,
              profile,
              route,
              cacheMode: "cold",
              runIndex: 0,
              origin: server.origin,
            });
            if (warmupSample.error) {
              console.error(`warmup failed ${profileName} ${route.path}: ${warmupSample.error}`);
            }
          }
        }
        for (let i = 1; i <= args.runs; i++) {
          const sample = await measureSample({
            args,
            profileName,
            profile,
            route,
            cacheMode,
            runIndex: i,
            origin: server.origin,
          });
          samples.push(sample);
          const metric = sample.metrics?.routeShownMs;
          console.error(
            `${sample.ok ? "ok " : "ERR"} ${profileName}/${cacheMode} ${route.path} #${i}` +
              (metric != null ? ` route=${metric.toFixed(1)}ms first=${sample.metrics.firstFrameMs?.toFixed(1)}ms` : ` ${sample.error || ""}`),
          );
        }
      }
    }
  }
} finally {
  await new Promise((resolve) => server.server.close(resolve));
}

// Group and summarize.
const summary = {};
for (const sample of samples) {
  const key = `${sample.profile}|${sample.cache}|${sample.path}`;
  if (!summary[key]) {
    summary[key] = { profile: sample.profile, cache: sample.cache, path: sample.path, route: sample.route, ok: 0, n: 0, metrics: {} };
  }
  const group = summary[key];
  group.n++;
  if (sample.ok) group.ok++;
  for (const [metric, value] of Object.entries(sample.metrics || {})) {
    if (typeof value !== "number") continue;
    if (!group.metrics[metric]) group.metrics[metric] = [];
    group.metrics[metric].push(value);
  }
}
for (const group of Object.values(summary)) {
  for (const metric of Object.keys(group.metrics)) {
    group.metrics[metric] = summarize(group.metrics[metric]);
  }
}

meta.chromiumVersion = chromiumVersion;
const result = { meta, samples, summary };
const json = JSON.stringify(result, null, 2) + "\n";

if (args.out) {
  fs.mkdirSync(path.dirname(args.out), { recursive: true });
  fs.writeFileSync(args.out, json);
  console.error(`wrote ${args.out}`);
} else {
  process.stdout.write(json);
}

// Human-readable summary on stderr.
const header = ["profile", "cache", "route", "ok/n", "firstFrameMs", "servicesMs", "resolvedMs", "routeShownMs", "styleMs"];
console.error("\n" + header.join("\t"));
for (const group of Object.values(summary)) {
  const m = group.metrics;
  const fmt = (stat) => stat ? `${stat.median.toFixed(1)} (${stat.p10.toFixed(1)}–${stat.p90.toFixed(1)})` : "-";
  console.error([
    group.profile,
    group.cache,
    group.path,
    `${group.ok}/${group.n}`,
    fmt(m.firstFrameMs),
    fmt(m.servicesReadyMs),
    fmt(m.deepLinkResolvedMs),
    fmt(m.routeShownMs),
    fmt(m.mapStyleLoadedMs),
  ].join("\t"));
}
