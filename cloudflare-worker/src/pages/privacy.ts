import { renderPage } from "./layout.ts";

/** Update this whenever the wording below changes. */
const EFFECTIVE_DATE = "December 30, 2026";

/** Google Play and older links point at `#account-deletion`: keep that id. Titles and text are HTML. */
const SECTIONS: { id: string; title: string; html: string }[] = [
  {
    id: "who",
    title: "Who We Are",
    html: `      <p>BuildGate Hub ("BuildGate", "we", "us") is a closed-testing verification and QA collaboration platform for independent Android developers and testers, operated by MKD Interactive.</p>`,
  },
  {
    id: "collect",
    title: "Information We Collect",
    html: `      <ul>
        <li><strong>Account Information:</strong> Email address, chosen developer/tester handle, and authentication identifiers managed via Supabase Auth.</li>
        <li><strong>Testing &amp; Campaign Activity:</strong> Enrolled apps, daily 60-second verification timestamps, 14-day continuity streaks, QA mission checkoffs, and Karma ledger history.</li>
        <li><strong>Time Zone:</strong> Your device's difference from UTC, so each check-in day ends at your own midnight and dates and daily updates match your day. We do not collect your location for this.</li>
        <li><strong>Bug Reports &amp; Optional Media:</strong> Bug titles, reproduction notes, hardware metadata (device model, Android OS version, screen resolution), and optional screenshots or 15-second screen clips that you explicitly capture and submit. Media files are stored on Cloudflare R2 and served over HTTPS.</li>
        <li><strong>Crash Reports:</strong> If the Android app crashes, Firebase Crashlytics (Google) receives the error details, device model, Android version, app version and an installation identifier so we can fix the problem.</li>
        <li><strong>Notification Token:</strong> If you use the Android app while signed in, Firebase Cloud Messaging (Google) gives us a device token. We store it with your account so we can send notifications.</li>
        <li><strong>AI Features:</strong> When you ask BuildGate to translate text, suggest test missions or polish Play Console answers, the text or app details needed for that request are sent to Google Gemini. We keep translations so the same text is not sent again.</li>
      </ul>`,
  },
  {
    id: "permissions",
    title: "Android Sensitive Permissions &amp; How They Are Used",
    html: `      <ul>
        <li><strong>Usage Access (<code>PACKAGE_USAGE_STATS</code> — Optional):</strong> Only used if you explicitly opt in after reviewing our in-app disclosure. During an active 60-second QA testing session, BuildGate checks solely whether the enrolled target app remains in the foreground so the timer pauses if you switch away or lock your screen. We <strong>never</strong> read messages, browsing history, or upload lists of unrelated apps to our servers.</li>
        <li><strong>Screen Capture (<code>MediaProjection</code> &amp; Foreground Service):</strong> Starts only after you tap <em>Screenshot</em> or <em>15s Clip</em> in the floating overlay and approve Android’s prompt. That approval covers further screenshots and clips you choose to take until the session ends. Nothing is captured unless you tap.</li>
        <li><strong>Display Over Other Apps (<code>SYSTEM_ALERT_WINDOW</code>):</strong> Powers the optional floating QA timer pill and inline bug-reporting sheet while you test a closed-beta app. You can close the pill at any time via the in-pill Close button or persistent notification.</li>
        <li><strong>Installed Package Checks:</strong> Uses Android's PackageManager solely to verify whether an app you explicitly enrolled in is installed and matches the developer's minimum build version code.</li>
        <li><strong>Notifications (<code>POST_NOTIFICATIONS</code>):</strong> Used for the active QA session controls, optional local daily queue streak reminders (configurable in the Account tab), and alerts such as replies to your bug reports.</li>
      </ul>
      <div class="note good">
        <strong>Zero Ad Trackers &amp; No Data Selling:</strong> BuildGate does not sell your personal data, does not run third-party advertising SDKs, and does not track you across unrelated apps.
      </div>`,
  },
  {
    id: "account-deletion",
    title: "Account &amp; Data Deletion (Double-Verified Self-Service)",
    html: `      <p>You can permanently delete your BuildGate account and all associated data at any time from either the <strong>BuildGate Android app</strong> or the <strong>BuildGate website</strong> (<a href="https://buildgatehub.com">https://buildgatehub.com</a>):</p>
      <ol>
        <li>Sign in and open the <strong>Account</strong> tab.</li>
        <li>Scroll to <strong>Delete account</strong> at the bottom and tap <strong>Delete account</strong>.</li>
        <li><strong>Step 1 Verification:</strong> Review the summary of data to be permanently erased and tap <em>Continue</em>.</li>
        <li><strong>Step 2 Verification:</strong> Type <code>DELETE</code> to confirm and tap <em>Delete account</em>.</li>
      </ol>
      <div class="note bad">
        <strong>What Is Permanently Deleted Immediately:</strong> Your authentication credentials, developer/tester profile, Karma balance &amp; ledger history, published app campaigns, QA missions, active/completed enrollments, daily verification logs, and submitted bug reports are immediately and irreversibly deleted via cascading database deletion. Any uploaded bug media files can also be purged upon request by emailing <a href="mailto:support@buildgatehub.com">support@buildgatehub.com</a>.
      </div>`,
  },
  {
    id: "security",
    title: "Security &amp; Infrastructure",
    html: `      <p>All traffic between the BuildGate Android app, website, Supabase (PostgreSQL with Row Level Security), and Cloudflare Workers/R2 is encrypted in transit using HTTPS/TLS.</p>`,
  },
  {
    id: "contact",
    title: "Contact Us",
    html: `      <p>Questions, privacy requests, or manual data-deletion requests? Email us at <a href="mailto:support@buildgatehub.com">support@buildgatehub.com</a>.</p>`,
  }
];

const STYLES = `<style>
    .title { padding-top:32px; padding-bottom:48px; }
    .title h1 { font-size:clamp(42px, 6vw, 64px); margin-bottom:12px; }
    .title p { font-size:16px; line-height:24px; }
    .policy { display:flex; flex-wrap:wrap; gap:24px 64px; padding-top:36px; padding-bottom:56px; }
    .contents { flex:1 1 240px; }
    .contents ol { margin:0; padding:0 0 0 20px; font-size:16px; line-height:22px; }
    .contents a { display:block; padding:11px 0; font-weight:500; text-decoration:none; }
    .contents a:hover { text-decoration:underline; }
    .sections { flex:999 1 min(560px, 100%); min-width:0; max-width:720px; counter-reset:section; }
    .sections section { padding:28px 0; border-top:1px solid var(--line); scroll-margin-top:16px; }
    .sections h2 { counter-increment:section; font-size:26px; line-height:32px; margin-bottom:14px; letter-spacing:0; }
    .sections h2::before { content:counter(section) ". "; }
    .sections ul, .sections ol { margin:14px 0 0; padding-left:24px; display:grid; gap:12px; }
    .note { margin-top:20px; padding:18px 20px; border-radius:14px; }
    .good { background:var(--retested); }
    .bad { background:#ffe2db; }
    code { font-size:0.88em; }
  </style>`;

export function renderPrivacy(): string {
  const contents = SECTIONS.map((s) => `<li><a href="#${s.id}">${s.title}</a></li>`).join("");
  const sections = SECTIONS.map((s) => `<section id="${s.id}"><h2>${s.title}</h2>${s.html}</section>`).join("\n");
  return renderPage({
    title: "Privacy Policy | BuildGate",
    description: "What BuildGate collects, why, and how to delete your account and data.",
    head: STYLES,
    body: `
    <div class="blue"><div class="wrap title">
      <h1>Privacy Policy</h1>
      <p>In effect from ${EFFECTIVE_DATE}. Covers the BuildGate Android app (<code>com.buildgatehub.app</code>) and buildgatehub.com.</p>
    </div></div>
    <div class="wrap policy">
      <nav class="contents" aria-label="On this page"><ol>${contents}</ol></nav>
      <div class="sections">${sections}</div>
    </div>
  `,
  });
}
