/** The look every public page shares. Keep the colors in step with the app's `shared/theme/Color.kt`. */

export const ANDROID_URL = "https://play.google.com/apps/testing/com.buildgatehub.app";
export const GROUP_URL = "https://groups.google.com/g/mkd-interactive";
const PLAY_LISTING_URL = "https://play.google.com/store/apps/details?id=com.buildgatehub.app";
const SUPPORT_URL = "mailto:support@buildgatehub.com";

/** The app's own font files, which the web build puts here. */
const FONT_DIR = "/composeResources/dev.buildgate.app.resources/font";

const face = (family: string, weight: number, file: string) =>
  `@font-face { font-family:"${family}"; font-weight:${weight}; font-display:swap; src:url("${FONT_DIR}/${file}.ttf") format("truetype"); }`;

const STYLES = `
    ${face("Barlow", 400, "barlow_regular")}
    ${face("Barlow", 500, "barlow_medium")}
    ${face("Barlow", 600, "barlow_semibold")}
    ${face("Barlow", 700, "barlow_bold")}
    ${face("Barlow Semi Condensed", 600, "barlow_semi_condensed_semibold")}
    :root {
      --ink:#17142b; --soft:#565269; --page:#f4f4f8; --card:#ffffff; --sunken:#e6e5ee; --line:#dad9e3;
      --found:#ff8068; --confirmed:#ffc928; --fixed:#74b2ff; --retested:#35d39a;
      --numbers:"Barlow Semi Condensed", Barlow, system-ui, sans-serif;
    }
    * { box-sizing:border-box; }
    html { scroll-behavior:smooth; -webkit-text-size-adjust:100%; }
    body { margin:0; background:var(--page); color:var(--ink); font:400 18px/1.55 Barlow, system-ui, sans-serif; overflow-wrap:anywhere; }
    a { color:var(--ink); text-underline-offset:3px; }
    a:hover { text-decoration-thickness:2px; }
    :focus-visible { outline:3px solid var(--ink); outline-offset:3px; border-radius:6px; }
    h1, h2, h3, p { margin:0; }
    h1 { font-size:clamp(40px, 6vw, 76px); line-height:1; font-weight:700; letter-spacing:-0.02em; text-wrap:balance; }
    h2 { font-size:clamp(32px, 4vw, 46px); line-height:1.08; font-weight:700; letter-spacing:-0.015em; text-wrap:balance; }
    .wrap { width:100%; max-width:1120px; margin:0 auto; padding:0 24px; }
    .blue { background:var(--fixed); }
    .soft { color:var(--soft); }
    .links { display:flex; flex-wrap:wrap; gap:0 24px; }
    .link { display:inline-flex; align-items:center; min-height:44px; font-weight:600; font-size:17px; text-decoration:none; }
    .link:hover { text-decoration:underline; }
    .top .wrap { display:flex; flex-wrap:wrap; align-items:center; gap:4px 24px; padding-top:16px; padding-bottom:16px; }
    .brand { display:flex; align-items:center; gap:12px; min-height:44px; margin-right:auto; font-size:22px; font-weight:700; text-decoration:none; }
    .brand svg { display:block; flex:none; }
    .buttons { display:flex; flex-wrap:wrap; gap:12px; }
    .button { display:inline-flex; align-items:center; justify-content:center; min-height:52px; padding:10px 24px; border:2px solid var(--ink); border-radius:14px; font-size:18px; line-height:1.25; font-weight:600; text-align:center; text-decoration:none; }
    .button:hover { text-decoration:underline; }
    .button.main { background:var(--ink); color:#ffffff; }
    footer .wrap { display:flex; flex-wrap:wrap; align-items:center; gap:4px 24px; padding-top:28px; padding-bottom:36px; font-size:16px; }
    footer p { flex:1 1 300px; }
    @media (prefers-reduced-motion:reduce) { html { scroll-behavior:auto; } }`;

export function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/** The same drawing as the app's `BuildGateLogo` and `favicon.svg`. */
export function gateLogo(size: number): string {
  return `<svg aria-hidden="true" width="${size}" height="${size}" viewBox="0 0 256 256"><rect width="256" height="256" rx="56" fill="#17142b"/><path d="M78 182V112A50 50 0 0 1 178 112V182" fill="none" stroke="#ffffff" stroke-width="28"/><rect x="52" y="182" width="152" height="20" fill="#ffc928"/></svg>`;
}

export interface PageOptions {
  title: string;
  description?: string;
  /** Trusted HTML for the document head: previews, page styles. */
  head?: string;
  /** Trusted HTML. Escape anything that came from the database before it gets here. */
  body: string;
}

export function renderPage({ title, description, head = "", body }: PageOptions): string {
  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>${escapeHtml(title)}</title>
  ${description ? `<meta name="description" content="${escapeHtml(description)}" />` : ""}
  <meta name="theme-color" content="#74b2ff" />
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <link rel="preload" as="font" type="font/ttf" href="${FONT_DIR}/barlow_bold.ttf" crossorigin />
  <style>${STYLES}
  </style>
  ${head}
</head>
<body>
  <header class="top blue">
    <div class="wrap">
      <a class="brand" href="/">${gateLogo(40)}BuildGate</a>
      <nav class="links" aria-label="Main">
        <a class="link" href="/#how">How it works</a>
        <a class="link" href="/#testers">For testers</a>
        <a class="link" href="/hub">Open Dev Hub</a>
      </nav>
    </div>
  </header>
  <main>${body}</main>
  <footer>
    <div class="wrap">
      <p class="soft">© 2026 BuildGate, by MKD Interactive</p>
      <nav class="links" aria-label="Footer">
        <a class="link" href="/hub">Dev Hub</a>
        <a class="link" href="${PLAY_LISTING_URL}">Google Play</a>
        <a class="link" href="/privacy">Privacy</a>
        <a class="link" href="${SUPPORT_URL}">Email support</a>
      </nav>
    </div>
  </footer>
</body>
</html>`;
}

export function htmlResponse(html: string, maxAge: number): Response {
  return new Response(html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": `public, max-age=${maxAge}`,
    },
  });
}
