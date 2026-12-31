import { ANDROID_URL, escapeHtml, renderPage } from "./layout.ts";
import { isLive, isTestOver, type TestEnd } from "./testEnd.ts";

export interface PublicAppListingRow extends TestEnd {
  id: number;
  title: string;
  package_name: string;
  category?: string | null;
  short_summary?: string | null;
  icon_url?: string | null;
  google_group_url?: string | null;
  play_store_opt_in_url?: string | null;
  current_build_version?: string | null;
  target_testers?: number | null;
  target_days?: number | null;
  active_testers_count?: number | null;
  external_testers_count?: number | null;
  cohort_started_at?: string | null;
  cohort_ends_at?: string | null;
  production_play_url?: string | null;
}

/** Google's minimum for a closed test. */
const TESTERS_NEEDED = 12;

/** A mistyped link can hold a broken % code. Show it as it is rather than fail. */
export function safeDecode(raw: string): string {
  try {
    return decodeURIComponent(raw);
  } catch {
    return raw;
  }
}

const STYLES = `<style>
    .narrow { max-width:720px; }
    .app-top { padding-top:24px; padding-bottom:112px; display:flex; align-items:center; gap:18px; }
    .app-top h1 { font-size:clamp(30px, 6vw, 44px); line-height:1.08; }
    .app-top p { margin-top:6px; font-size:16px; line-height:22px; }
    .app-icon { flex:none; width:76px; height:76px; border-radius:20px; background:var(--ink); color:#ffffff; object-fit:cover; display:grid; place-items:center; font-size:32px; font-weight:700; }
    .panel { margin-top:-80px; padding-bottom:56px; }
    .panel > div { background:var(--card); border-radius:20px; padding:24px; display:grid; gap:20px; }
    .spots { font:600 34px/38px var(--numbers); }
    .facts { display:grid; gap:4px; font-size:17px; line-height:25px; }
    .stack { display:grid; gap:12px; }
    .pair { display:grid; grid-template-columns:repeat(auto-fit, minmax(min(220px, 100%), 1fr)); gap:12px; }
    .help { margin-top:24px; font-size:17px; }
    .notice { padding-top:56px; padding-bottom:96px; display:grid; gap:20px; justify-items:start; }
    .notice h1 { font-size:clamp(34px, 6vw, 52px); }
  </style>`;

const hubLink = (packageName: string, origin: string) => escapeHtml(`${origin}/hub#/app/${encodeURIComponent(packageName)}`);

export function renderAppFallback(packageName: string, origin: string): string {
  return renderPage({
    title: `${packageName} on BuildGate`,
    head: STYLES,
    body: `
    <div class="wrap narrow notice">
      <h1>We couldn’t find this test</h1>
      <p>There’s no open test for <strong>${escapeHtml(packageName)}</strong>. It may have finished, or the link may be mistyped.</p>
      <a class="button main" href="${hubLink(packageName, origin)}">Open in BuildGate</a>
    </div>
  `,
  });
}

/** Cloudflare's guess at the visitor's time zone can be missing or unknown to the runtime. */
function formatDay(date: Date, zone = "UTC"): string {
  const options = { month: "long", day: "numeric", year: "numeric" } as const;
  try {
    return date.toLocaleDateString("en-US", { ...options, timeZone: zone });
  } catch {
    return date.toLocaleDateString("en-US", { ...options, timeZone: "UTC" });
  }
}

/** The first full day after the test ends, so it is never early. Keep in step with safeUninstallDay() in the app. */
function formatSafeDay(endsAt: string, zone?: string): string {
  return formatDay(new Date(Date.parse(endsAt) + 24 * 60 * 60 * 1000), zone);
}

function storeUrl(app: PublicAppListingRow, packageName: string): string {
  const own = app.production_play_url?.trim();
  return own?.startsWith("https://") ? own : `https://play.google.com/store/apps/details?id=${encodeURIComponent(packageName)}`;
}

/** Where the 14 days stand, for a test that is still open. */
function clockLine(app: PublicAppListingRow, joined: number, zone?: string): string {
  if (!app.cohort_started_at || !app.cohort_ends_at) {
    return `Still gathering testers: ${joined} of the ${TESTERS_NEEDED} Google asks for have joined.`;
  }
  return Date.parse(app.cohort_ends_at) > Date.now()
    ? `The test is running. Keep the app installed until ${formatSafeDay(app.cohort_ends_at, zone)}.`
    : `The planned test days ended on ${formatDay(new Date(app.cohort_ends_at), zone)}.`;
}

export function renderSharedApp(app: PublicAppListingRow, packageName: string, origin: string, zone?: string): string {
  const title = app.title || packageName;
  const active = Number(app.active_testers_count ?? 0);
  const target = Number(app.target_testers ?? 16);
  const days = Number(app.target_days ?? 16);
  const open = Math.max(0, target - active);
  const over = isTestOver(app);
  const status = isLive(app)
    ? "Now on Google Play"
    : over
      ? "Testing has finished"
      : open === 0
        ? "This test is full"
        : `${open} of ${target} spots open`;
  const joined = active + Number(app.external_testers_count ?? 0);

  const summary = app.short_summary?.trim();
  const pageTitle = over ? `${title} on BuildGate` : `Test ${title} on BuildGate`;
  const description = `${summary ? `${summary} ` : ""}${over ? "Tested on BuildGate" : `${days}-day Android test on BuildGate`}. ${status}.`;
  const image = escapeHtml(app.icon_url?.trim() || `${origin}/favicon.svg`);
  const url = escapeHtml(`${origin}/app/${encodeURIComponent(packageName)}`);

  const head = `<meta property="og:title" content="${escapeHtml(pageTitle)}" />
  <meta property="og:description" content="${escapeHtml(description)}" />
  <meta property="og:image" content="${image}" />
  <meta property="og:url" content="${url}" />
  <meta property="og:type" content="website" />
  <meta name="twitter:card" content="summary" />
  <meta name="twitter:title" content="${escapeHtml(pageTitle)}" />
  <meta name="twitter:description" content="${escapeHtml(description)}" />
  <meta name="twitter:image" content="${image}" />
  ${STYLES}`;

  const icon = app.icon_url
    ? `<img class="app-icon" src="${escapeHtml(app.icon_url)}" alt="" width="76" height="76" />`
    : `<span class="app-icon" aria-hidden="true">${escapeHtml(title.slice(0, 1).toUpperCase())}</span>`;
  const about = [app.category || "Android app", app.current_build_version ? `version ${app.current_build_version}` : "", packageName]
    .filter(Boolean)
    .map(escapeHtml)
    .join(", ");

  const joinLinks = [
    app.google_group_url ? `<a class="button" href="${escapeHtml(app.google_group_url)}">1. Join the Google Group</a>` : "",
    app.play_store_opt_in_url ? `<a class="button" href="${escapeHtml(app.play_store_opt_in_url)}">2. Join on Google Play</a>` : "",
  ].join("");

  const body = `
    <div class="blue"><div class="wrap narrow app-top">
      ${icon}
      <div><h1>${escapeHtml(title)}</h1><p>${about}</p></div>
    </div></div>
    <div class="wrap narrow panel">
      <div>
        <p class="spots">${status}</p>
        ${summary ? `<p>${escapeHtml(summary)}</p>` : ""}
        ${over ? "" : `<div class="facts soft"><p>${days}-day test. Testers earn 10 Karma for each daily check-in.</p><p>${clockLine(app, joined, zone)}</p></div>`}
        <div class="stack">
          ${isLive(app) ? `<a class="button main" href="${escapeHtml(storeUrl(app, packageName))}">Get it on Google Play</a>` : ""}
          <a class="button${isLive(app) ? "" : " main"}" href="${escapeHtml(`buildgate://app/${encodeURIComponent(packageName)}`)}">Open in the BuildGate app</a>
          ${joinLinks && !over ? `<div class="pair">${joinLinks}</div>` : ""}
          <a class="button" href="${hubLink(packageName, origin)}">Open in the web Dev Hub</a>
        </div>
      </div>
      <p class="help">Don’t have the app yet? <a href="${ANDROID_URL}">Get BuildGate for Android</a>, or <a href="/">see how BuildGate works</a>.</p>
    </div>
  `;

  return renderPage({ title: pageTitle, description, head, body });
}
