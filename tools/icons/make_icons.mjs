/**
 * Writes the launcher icon files for Android and the Google Play listing image.
 * Run from the project folder: node tools/icons/make_icons.mjs   (needs Node 22+ and Google Chrome)
 *
 * The drawing and colors match BuildGateLogo.kt and AppIcon.kt. A new icon also needs an entry there,
 * an <activity-alias> in the manifest and a line in LauncherIconSwitcher.kt.
 */
import { spawn } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const CHROME = process.env.CHROME ?? "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";
const RES = "androidApp/src/main/res";
const ICONS = [
  { name: "", tile: "#17142B", arch: "#FFFFFF", threshold: "#FFC928" },
  { name: "_sunny", tile: "#FFC928", arch: "#17142B", threshold: "#FFFFFF" },
  { name: "_sky", tile: "#74B2FF", arch: "#17142B", threshold: "#FFFFFF" },
  { name: "_paper", tile: "#FFFFFF", arch: "#17142B", threshold: "#FF8068" },
  { name: "_mint", tile: "#35D39A", arch: "#17142B", threshold: "#FFFFFF" },
  { name: "_blackout", tile: "#000000", arch: "#8A8A92", threshold: "#8A8A92" },
];
const DENSITIES = { mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 };

const write = (path, content) => {
  mkdirSync(join(path, ".."), { recursive: true });
  writeFileSync(path, content);
};

const vector = (sizeDp, viewport, scale, x, y, arch, threshold) => `<?xml version="1.0" encoding="utf-8"?>
<!-- Written by tools/icons/make_icons.mjs -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="${sizeDp}dp"
    android:height="${sizeDp}dp"
    android:viewportWidth="${viewport}"
    android:viewportHeight="${viewport}">
    <group
        android:scaleX="${scale}"
        android:scaleY="${scale}"
        android:translateX="${x}"
        android:translateY="${y}">
        <path
            android:pathData="M78,182 L78,112 A50,50 0 0,1 178,112 L178,182"
            android:strokeWidth="28"
            android:strokeColor="${arch}" />
        <path
            android:fillColor="${threshold}"
            android:pathData="M52,182 h152 v20 h-152 z" />
    </group>
</vector>
`;
// The gate is 152 x 154 around (128, 125). At 0.3 it fits the 66dp circle every launcher mask keeps.
const layer = (arch, threshold) => vector(108, 108, 0.3, 15.6, 16.5, arch, threshold);

for (const { name, tile, arch, threshold } of ICONS) {
  write(`${RES}/drawable/ic_launcher${name}_foreground.xml`, layer(arch, threshold));
  write(
    `${RES}/drawable/ic_launcher${name}_background.xml`,
    `<?xml version="1.0" encoding="utf-8"?>
<!-- Written by tools/icons/make_icons.mjs -->
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="${tile}" />
</shape>
`
  );
  const adaptive = `<?xml version="1.0" encoding="utf-8"?>
<!-- Written by tools/icons/make_icons.mjs -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher${name}_background" />
    <foreground android:drawable="@drawable/ic_launcher${name}_foreground" />
    <monochrome android:drawable="@drawable/ic_gate_mono" />
</adaptive-icon>
`;
  write(`${RES}/mipmap-anydpi-v26/ic_launcher${name}.xml`, adaptive);
  write(`${RES}/mipmap-anydpi-v26/ic_launcher${name}_round.xml`, adaptive);
}
write(`${RES}/drawable/ic_gate_mono.xml`, layer("#FFFFFF", "#FFFFFF"));
write(`${RES}/drawable/ic_notification.xml`, vector(24, 176, 1, -40, -37, "#FFFFFF", "#FFFFFF"));

// Android 7 has no layered icons, and Google Play wants a PNG.
const png = (icon, radius) =>
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="100%" height="100%" style="display:block"><rect width="256" height="256" rx="${radius}" fill="${icon.tile}"/><path d="M78 182V112A50 50 0 0 1 178 112V182" fill="none" stroke="${icon.arch}" stroke-width="28"/><rect x="52" y="182" width="152" height="20" fill="${icon.threshold}"/></svg>`;
const jobs = [{ path: "docs/play-store/icon-512.png", size: 512, svg: png(ICONS[0], 0) }];
for (const icon of ICONS) {
  for (const [density, size] of Object.entries(DENSITIES)) {
    if (icon.name && density !== "xxxhdpi") continue;
    jobs.push({ path: `${RES}/mipmap-${density}/ic_launcher${icon.name}.png`, size, svg: png(icon, 56) });
    jobs.push({ path: `${RES}/mipmap-${density}/ic_launcher${icon.name}_round.png`, size, svg: png(icon, 128) });
  }
}

const profile = mkdtempSync(join(tmpdir(), "buildgate-icons-"));
const chrome = spawn(CHROME, ["--headless=new", "--remote-debugging-port=0", `--user-data-dir=${profile}`, "--no-first-run", "about:blank"], {
  stdio: ["ignore", "ignore", "pipe"],
});
const port = await new Promise((resolve, reject) => {
  let log = "";
  chrome.on("error", reject);
  chrome.stderr.on("data", (chunk) => {
    const found = /127\.0\.0\.1:(\d+)/.exec((log += chunk));
    if (found) resolve(found[1]);
  });
});
const target = await (await fetch(`http://127.0.0.1:${port}/json/new?about:blank`, { method: "PUT" })).json();
const socket = new WebSocket(target.webSocketDebuggerUrl);
await new Promise((resolve) => (socket.onopen = resolve));
const waiting = new Map();
let nextId = 0;
socket.onmessage = ({ data }) => {
  const message = JSON.parse(data);
  waiting.get(message.id)?.(message.result);
};
const send = (method, params = {}) =>
  new Promise((resolve) => {
    waiting.set(++nextId, resolve);
    socket.send(JSON.stringify({ id: nextId, method, params }));
  });
await send("Emulation.setDefaultBackgroundColorOverride", { color: { r: 0, g: 0, b: 0, a: 0 } });
const { frameTree } = await send("Page.getFrameTree");
for (const { path, size, svg } of jobs) {
  await send("Emulation.setDeviceMetricsOverride", { width: size, height: size, deviceScaleFactor: 1, mobile: false });
  await send("Page.setDocumentContent", { frameId: frameTree.frame.id, html: `<!doctype html><body style="margin:0">${svg}` });
  const { data } = await send("Page.captureScreenshot", { format: "png" });
  write(path, Buffer.from(data, "base64"));
}
socket.close();
chrome.kill();
await new Promise((resolve) => chrome.on("exit", resolve));
rmSync(profile, { recursive: true, force: true, maxRetries: 5 });
console.log(`Wrote ${jobs.length} images.`);
