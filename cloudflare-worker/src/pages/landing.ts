import { ANDROID_URL, GROUP_URL, escapeHtml, renderPage } from "./layout.ts";
import { isLive, isTestOver, type TestEnd } from "./testEnd.ts";

/** The columns of `app_discovery_feed` this page reads. */
export interface FeedRow extends TestEnd {
  title: string;
  package_name: string;
  category?: string | null;
  icon_url?: string | null;
  active_testers_count?: number | null;
  target_testers?: number | null;
}

export interface RecruitingApp {
  title: string;
  packageName: string;
  category: string | null;
  iconUrl: string | null;
  openSpots: number;
}

export interface LandingData {
  inTesting: number;
  openSpots: number;
  onPlay: number;
  recruiting: RecruitingApp[];
}

const RECRUITING_SHOWN = 3;
const DEFAULT_TARGET_TESTERS = 16;

/** Expects the rows in the order Discover shows them. */
export function summarizeFeed(rows: FeedRow[]): LandingData {
  const testing = rows
    .filter((row) => !isTestOver(row))
    .map((row) => ({
      title: row.title,
      packageName: row.package_name,
      category: row.category ?? null,
      iconUrl: row.icon_url ?? null,
      openSpots: Math.max(0, Number(row.target_testers ?? DEFAULT_TARGET_TESTERS) - Number(row.active_testers_count ?? 0)),
    }));
  return {
    inTesting: testing.length,
    openSpots: testing.reduce((sum, app) => sum + app.openSpots, 0),
    onPlay: rows.filter(isLive).length,
    recruiting: testing.filter((app) => app.openSpots > 0).slice(0, RECRUITING_SHOWN),
  };
}

const STYLES = `<style>
    section > .wrap { padding-top:80px; padding-bottom:80px; }
    .white { background:var(--card); }
    .hero > .wrap { display:flex; flex-wrap:wrap; align-items:center; gap:48px; padding-top:40px; padding-bottom:72px; }
    .hero .words { flex:1 1 340px; min-width:0; }
    .hero .words p { margin:24px 0 32px; font-size:21px; line-height:30px; max-width:30em; }
    .nowrap { white-space:nowrap; }
    .gate { flex:1 1 280px; min-width:0; padding:44px 24px; border-radius:20px; background:var(--ink); }
    .gate svg { display:block; width:100%; max-width:340px; height:auto; margin:0 auto; }
    .counts > .wrap { display:flex; flex-wrap:wrap; gap:12px 32px; padding-top:28px; padding-bottom:28px; }
    .counts p { flex:1 1 220px; display:flex; align-items:baseline; gap:12px; font-weight:500; }
    .counts b { font:600 56px/60px var(--numbers); }
    .lead { margin:14px 0 32px; font-size:19px; line-height:28px; max-width:38em; }
    .cards { display:grid; grid-template-columns:repeat(auto-fit, minmax(min(230px, 100%), 1fr)); gap:14px; list-style:none; margin:0; padding:0; }
    .cards.apps { grid-template-columns:repeat(auto-fit, minmax(min(280px, 100%), 1fr)); margin-top:32px; }
    .stage { border-radius:20px; padding:24px; font-size:17px; line-height:25px; }
    .stage h3 { margin:28px 0 8px; font-size:26px; line-height:30px; }
    .stage svg { display:block; }
    .sides { display:flex; flex-wrap:wrap; gap:48px 64px; margin-top:40px; }
    .side { flex:1 1 300px; min-width:0; scroll-margin-top:24px; }
    .side h3 { font-size:26px; line-height:32px; }
    .steps { list-style:none; counter-reset:step; margin:24px 0 0; padding:0; display:grid; gap:22px; }
    .steps li { counter-increment:step; position:relative; padding-left:56px; font-size:17px; line-height:25px; min-height:40px; }
    .steps li::before { content:counter(step); position:absolute; left:0; top:0; width:40px; height:40px; border-radius:14px; background:var(--ink); color:#ffffff; font:600 22px/40px var(--numbers); text-align:center; }
    .steps h4 { margin:0 0 2px; font-size:20px; line-height:26px; font-weight:600; }
    .app { display:flex; flex-direction:column; gap:14px; border-radius:20px; padding:20px; background:var(--card); }
    .app-head { display:flex; align-items:center; gap:14px; }
    .app-head h3 { font-size:20px; line-height:26px; font-weight:600; }
    .app-head p { font-size:16px; line-height:22px; }
    .app-icon { flex:none; width:52px; height:52px; border-radius:14px; background:var(--sunken); object-fit:cover; display:grid; place-items:center; font-size:22px; font-weight:700; }
    .app-foot { display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; margin-top:auto; padding-top:8px; border-top:1px solid var(--line); font-size:17px; font-weight:500; }
    .app-foot .link { text-decoration:underline; }
    .start { background:var(--confirmed); }
    .start > .wrap { display:flex; flex-wrap:wrap; align-items:center; gap:28px 48px; padding-top:64px; padding-bottom:64px; }
    .start h2 { flex:1 1 300px; }
  </style>`;

const CALL_TO_ACTION = `<div class="buttons">
          <a class="button main" href="/hub">List your app</a>
          <a class="button" href="${ANDROID_URL}">Get the Android app</a>
        </div>`;

/** A gate built from one stone per test day, drawn as evenly cut pieces of a single line. */
function fourteenDayGate(today: number): string {
  const days = 14;
  const gap = 7;
  const length = 2 * 280 + Math.PI * 150;
  const stone = (length - (days - 1) * gap) / days;
  const stones = Array.from({ length: days }, (_, i) => {
    const color = i + 1 < today ? "#ffffff" : i + 1 === today ? "#ffc928" : "#4a4566";
    return `<path d="M50 460V180A150 150 0 0 1 350 180V460" stroke="${color}" stroke-dasharray="${stone.toFixed(2)} 2000" stroke-dashoffset="${(-i * (stone + gap)).toFixed(2)}"/>`;
  }).join("");
  return `<svg role="img" aria-label="A gate built from ${days} stones, one for each test day. Today is day ${today}." viewBox="0 0 400 500"><g fill="none" stroke-width="62">${stones}</g><rect y="468" width="400" height="26" fill="#ffc928"/><g fill="#ffffff" text-anchor="middle" font-weight="600"><text x="200" y="290" font-size="112" font-family="Barlow Semi Condensed, Barlow, sans-serif">${today}</text><text x="200" y="335" font-size="28" font-family="Barlow, sans-serif">of ${days} days</text></g></svg>`;
}

function stage(color: string, icon: string, name: string, text: string): string {
  return `<li class="stage" style="background:var(--${color})"><svg aria-hidden="true" width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">${icon}</svg><h3>${name}</h3><p>${text}</p></li>`;
}

const STAGES = [
  stage("found", `<path d="M12 4 21 20H3Z"/><path d="M12 10v4M12 17v.1"/>`, "Found", "A tester sends a report with a screenshot or a 15-second clip."),
  stage("confirmed", `<path d="M6 21V4h11l-2 4 2 4H6"/>`, "Confirmed", "You check it, or copy it into GitHub in one click."),
  stage("fixed", `<path d="M14 7a4 4 0 0 1 5-4l-2 3 1 2 3 0a4 4 0 0 1-5 4L8 20l-3-3 8-8z"/>`, "Fixed", "You upload a new build and mark the bug fixed."),
  stage("retested", `<path d="M5 12l5 5 9-10"/>`, "Retested", "The tester tries it again and tells you if the fix worked."),
].join("");

function spots(count: number): string {
  return count === 1 ? "1 spot open" : `${count} spots open`;
}

function recruitingCard(app: RecruitingApp): string {
  const icon = app.iconUrl
    ? `<img class="app-icon" src="${escapeHtml(app.iconUrl)}" alt="" width="52" height="52" loading="lazy" />`
    : `<span class="app-icon" aria-hidden="true">${escapeHtml(app.title.slice(0, 1).toUpperCase())}</span>`;
  return `<li class="app">
          <div class="app-head">${icon}<div><h3>${escapeHtml(app.title)}</h3><p class="soft">${escapeHtml(app.category || "Android app")}</p></div></div>
          <div class="app-foot"><span>${spots(app.openSpots)}</span><a class="link" href="/app/${escapeHtml(encodeURIComponent(app.packageName))}" aria-label="View the ${escapeHtml(app.title)} test">View test</a></div>
        </li>`;
}

function count(value: number, label: string): string {
  return `<p><b>${value}</b> ${label}</p>`;
}

/** Without data the counts and the app list are left out: never show a made-up number. */
export function renderLanding(data: LandingData | null, origin: string): string {
  const title = "BuildGate: get your app through Google’s 14-day test";
  const description =
    "Find 12 or more real people to test your Android app for 14 days, see who tested each day, and get the bugs they find. Free, and never needs your Play Console login.";

  const head = `<meta property="og:title" content="${escapeHtml(title)}" />
  <meta property="og:description" content="${escapeHtml(description)}" />
  <meta property="og:type" content="website" />
  <meta property="og:url" content="${escapeHtml(origin)}/" />
  <script>
    // Preserve implicit OAuth tokens (#access_token=...) and legacy #/ deep links by forwarding to /hub
    if (window.location.hash && (window.location.hash.includes('access_token=') || window.location.hash.startsWith('#/'))) {
      window.location.replace('/hub' + window.location.search + window.location.hash);
    }
  </script>
  ${STYLES}`;

  const counts = data
    ? `<section class="counts white" aria-label="BuildGate right now"><div class="wrap">
        ${count(data.inTesting, data.inTesting === 1 ? "app in testing now" : "apps in testing now")}
        ${count(data.openSpots, data.openSpots === 1 ? "tester spot open" : "tester spots open")}
        ${count(data.onPlay, data.onPlay === 1 ? "app now on Google Play" : "apps now on Google Play")}
      </div></section>`
    : "";

  const recruiting = data?.recruiting.length
    ? `<section><div class="wrap">
        <h2>Looking for testers right now</h2>
        <ul class="cards apps">${data.recruiting.map(recruitingCard).join("")}</ul>
      </div></section>`
    : "";

  const body = `
    <section class="hero blue"><div class="wrap">
      <div class="words">
        <h1>Get your app through Google’s <span class="nowrap">14-day</span> test</h1>
        <p>Google Play wants at least 12 people testing a new app for 14 days in a row. BuildGate finds them, checks they really tested, and sends you the bugs they find. It’s free.</p>
        ${CALL_TO_ACTION}
      </div>
      <div class="gate">${fourteenDayGate(11)}</div>
    </div></section>
    ${counts}
    <section><div class="wrap">
      <h2>Every bug goes all the way to retested</h2>
      <p class="lead soft">You always know where a report stands, and so does the person who sent it.</p>
      <ol class="cards">${STAGES}</ol>
    </div></section>
    <section class="white" id="how"><div class="wrap">
      <h2>You test theirs. They test yours.</h2>
      <div class="sides">
        <div class="side">
          <h3>If you made an app</h3>
          <ol class="steps">
            <li><h4>List it</h4><p class="soft">Add your Google Group link, your Play testing link and the package name. We never ask for your Play Console login.</p></li>
            <li><h4>Watch the days add up</h4><p class="soft">See who tested today and who still needs a nudge.</p></li>
            <li><h4>Send it to Google</h4><p class="soft">Get your Play Console answers drafted from your real test.</p></li>
          </ol>
        </div>
        <div class="side" id="testers">
          <h3>If you’re testing</h3>
          <ol class="steps">
            <li><h4>Pick an app</h4><p class="soft">Join our <a href="${GROUP_URL}">Google Group</a>, then get the <a href="${ANDROID_URL}">Android app</a> and pick a test.</p></li>
            <li><h4>Use it for 60 seconds a day</h4><p class="soft">A small timer floats over the app. Tap it to send a bug.</p></li>
            <li><h4>Earn Karma</h4><p class="soft">10 for each daily check-in and 25 for a bug the developer confirms. Karma moves your own app up the list.</p></li>
          </ol>
        </div>
      </div>
    </div></section>
    ${recruiting}
    <section class="start"><div class="wrap">
      <h2>Start day 1 today</h2>
      ${CALL_TO_ACTION}
    </div></section>
  `;

  return renderPage({ title, description, head, body });
}
