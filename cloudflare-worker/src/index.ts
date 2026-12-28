export interface Env {
  ASSETS: Fetcher;
  MEDIA_BUCKET?: R2Bucket;
  SUPABASE_URL: string;
  SUPABASE_PUBLISHABLE_KEY: string;
  PUBLIC_ORIGIN: string;
  DIGEST_CRON_SECRET?: string;
}

const MAX_UPLOAD_BYTES = 15 * 1024 * 1024; // 15 MB (covers WebP/PNG screenshots & 15s 720p MP4 clips)
const ALLOWED_MIME_TYPES = new Set([
  "image/webp",
  "image/png",
  "image/jpeg",
  "video/mp4",
  "video/webm",
]);

function corsHeaders(request: Request): Headers {
  const origin = request.headers.get("Origin") || "*";
  const headers = new Headers();
  headers.set("Access-Control-Allow-Origin", origin);
  headers.set("Access-Control-Allow-Methods", "GET, HEAD, POST, OPTIONS");
  headers.set("Access-Control-Allow-Headers", "Authorization, Content-Type, Range");
  headers.set("Access-Control-Expose-Headers", "Content-Range, Accept-Ranges, ETag");
  headers.set("Vary", "Origin");
  return headers;
}

function jsonResponse(request: Request, body: unknown, status = 200): Response {
  const headers = corsHeaders(request);
  headers.set("Content-Type", "application/json; charset=utf-8");
  return new Response(JSON.stringify(body), { status, headers });
}

function sanitizeSegment(raw: string, fallback: string): string {
  const cleaned = raw.replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 80);
  return cleaned.length > 0 ? cleaned : fallback;
}

async function verifySupabaseUser(request: Request, env: Env): Promise<{ id: string } | null> {
  const authHeader = request.headers.get("Authorization");
  if (!authHeader || !authHeader.startsWith("Bearer ")) return null;
  if (!env.SUPABASE_URL || !env.SUPABASE_PUBLISHABLE_KEY) return null;

  const res = await fetch(`${env.SUPABASE_URL}/auth/v1/user`, {
    method: "GET",
    headers: {
      Authorization: authHeader,
      apikey: env.SUPABASE_PUBLISHABLE_KEY,
    },
  });
  if (!res.ok) return null;
  const user = (await res.json()) as { id?: string };
  return user?.id ? { id: user.id } : null;
}

async function handleMediaUpload(request: Request, env: Env, url: URL): Promise<Response> {
  if (!env.MEDIA_BUCKET) {
    return jsonResponse(
      request,
      { error: "R2 bucket MEDIA_BUCKET is not bound yet. Enable R2 and bind buildgate-media." },
      503
    );
  }

  const user = await verifySupabaseUser(request, env);
  if (!user) {
    return jsonResponse(request, { error: "Unauthorized: valid Supabase session required." }, 401);
  }

  const contentType = (request.headers.get("Content-Type") || "").split(";")[0].trim().toLowerCase();
  if (!ALLOWED_MIME_TYPES.has(contentType)) {
    return jsonResponse(
      request,
      { error: `Unsupported Content-Type '${contentType}'. Allowed: webp, png, jpeg, mp4, webm.` },
      415
    );
  }

  const contentLengthHeader = request.headers.get("Content-Length");
  if (contentLengthHeader && Number(contentLengthHeader) > MAX_UPLOAD_BYTES) {
    return jsonResponse(request, { error: "File exceeds 15 MB upload limit." }, 413);
  }

  const bodyBytes = await request.arrayBuffer();
  if (bodyBytes.byteLength === 0) {
    return jsonResponse(request, { error: "Empty upload body." }, 400);
  }
  if (bodyBytes.byteLength > MAX_UPLOAD_BYTES) {
    return jsonResponse(request, { error: "File exceeds 15 MB upload limit." }, 413);
  }

  const appId = sanitizeSegment(url.searchParams.get("appId") || "general", "general");
  const defaultExt = contentType.includes("video") ? "clip.mp4" : "screenshot.webp";
  const fileName = sanitizeSegment(url.searchParams.get("fileName") || defaultExt, defaultExt);
  const key = `feedback/${user.id}/${appId}/${Date.now()}_${fileName}`;

  await env.MEDIA_BUCKET.put(key, bodyBytes, {
    httpMetadata: {
      contentType,
      cacheControl: "public, max-age=31536000, immutable",
    },
    customMetadata: {
      uploaderId: user.id,
      appId,
    },
  });

  const publicOrigin = (env.PUBLIC_ORIGIN || url.origin).replace(/\/$/, "");
  return jsonResponse(
    request,
    {
      key,
      url: `${publicOrigin}/media/${key}`,
      bytes: bodyBytes.byteLength,
      contentType,
    },
    201
  );
}

async function handleMediaServe(request: Request, env: Env, url: URL): Promise<Response> {
  if (!env.MEDIA_BUCKET) {
    return jsonResponse(request, { error: "R2 bucket MEDIA_BUCKET not configured." }, 503);
  }

  const key = decodeURIComponent(url.pathname.replace(/^\/media\//, ""));
  if (!key || key.includes("..")) {
    return new Response("Not Found", { status: 404 });
  }

  const rangeHeader = request.headers.get("Range");
  let range: R2Range | undefined;
  if (rangeHeader) {
    const match = /^bytes=(\d+)-(\d*)$/.exec(rangeHeader.trim());
    if (match) {
      const start = Number(match[1]);
      const end = match[2] ? Number(match[2]) : undefined;
      range = end !== undefined ? { offset: start, length: end - start + 1 } : { offset: start };
    }
  }

  const object =
    request.method === "HEAD"
      ? await env.MEDIA_BUCKET.head(key)
      : await env.MEDIA_BUCKET.get(key, range ? { range } : undefined);

  if (!object) {
    return new Response("Not Found", { status: 404, headers: corsHeaders(request) });
  }

  const headers = corsHeaders(request);
  object.writeHttpMetadata(headers);
  headers.set("ETag", object.httpEtag);
  headers.set("Accept-Ranges", "bytes");
  if (!headers.has("Cache-Control")) {
    headers.set("Cache-Control", "public, max-age=31536000, immutable");
  }

  if (request.method === "HEAD") {
    headers.set("Content-Length", String(object.size));
    return new Response(null, { status: 200, headers });
  }

  const bodyObj = object as R2ObjectBody;
  if (range && "offset" in range && range.offset !== undefined) {
    const start = range.offset;
    const length = range.length ?? object.size - start;
    const end = Math.min(start + length - 1, object.size - 1);
    headers.set("Content-Range", `bytes ${start}-${end}/${object.size}`);
    headers.set("Content-Length", String(end - start + 1));
    return new Response(bodyObj.body, { status: 206, headers });
  }

  headers.set("Content-Length", String(object.size));
  return new Response(bodyObj.body, { status: 200, headers });
}

function handlePrivacyPolicyPage(): Response {
  const html = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Privacy Policy — BuildGate Hub</title>
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <style>
    :root { --bg:#0f172a; --card:#1e293b; --text:#f8fafc; --muted:#94a3b8; --accent:#818cf8; --mint:#34d399; --danger:#f87171; --border:rgba(148,163,184,0.2); }
    * { box-sizing:border-box; }
    body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Inter","Segoe UI",Roboto,sans-serif; background:var(--bg); color:var(--text); line-height:1.65; }
    .wrap { max-width:820px; margin:0 auto; padding:36px 20px 64px; }
    header { display:flex; align-items:center; justify-content:space-between; gap:16px; border-bottom:1px solid var(--border); padding-bottom:20px; margin-bottom:28px; flex-wrap:wrap; }
    .brand { display:flex; align-items:center; gap:12px; text-decoration:none; color:var(--text); font-weight:800; font-size:20px; }
    .brand img { width:36px; height:36px; }
    .back { color:var(--accent); text-decoration:none; font-weight:600; font-size:14px; }
    h1 { font-size:30px; margin:0 0 8px; }
    .updated { color:var(--muted); font-size:13px; margin-bottom:28px; }
    section { background:var(--card); border:1px solid var(--border); border-radius:16px; padding:22px; margin-bottom:18px; }
    h2 { font-size:18px; margin:0 0 10px; color:#e2e8f0; }
    p, li { color:#cbd5e1; font-size:15px; }
    ul { padding-left:20px; margin:8px 0 0; }
    li { margin-bottom:6px; }
    .callout { border-left:4px solid var(--mint); padding:12px 14px; background:rgba(16,185,129,0.08); border-radius:8px; margin-top:10px; }
    .danger { border-left:4px solid var(--danger); padding:12px 14px; background:rgba(248,113,113,0.08); border-radius:8px; margin-top:10px; }
    code { background:rgba(15,23,42,0.7); padding:2px 6px; border-radius:6px; font-size:13px; color:#c7d2fe; }
    footer { text-align:center; color:var(--muted); font-size:13px; margin-top:32px; padding-top:20px; border-top:1px solid var(--border); }
    a { color:var(--accent); }
  </style>
</head>
<body>
  <div class="wrap">
    <header>
      <a class="brand" href="/">
        <img src="/favicon.svg" alt="BuildGate Logo" />
        <span>BuildGate Hub</span>
      </a>
      <a class="back" href="/">← Back to BuildGate App</a>
    </header>

    <h1>Privacy Policy</h1>
    <p class="updated">Effective Date: November 27, 2026 &nbsp;•&nbsp; App Package: <code>com.buildgatehub.app</code> &nbsp;•&nbsp; Website: <a href="https://buildgatehub.com">buildgatehub.com</a></p>

    <section>
      <h2>1. Who We Are</h2>
      <p>BuildGate Hub ("BuildGate", "we", "us") is a closed-testing verification and QA collaboration platform for independent Android developers and testers, operated by MKD Interactive.</p>
    </section>

    <section>
      <h2>2. Information We Collect</h2>
      <ul>
        <li><strong>Account Information:</strong> Email address, chosen developer/tester handle, and authentication identifiers managed via Supabase Auth.</li>
        <li><strong>Testing &amp; Campaign Activity:</strong> Enrolled apps, daily 60-second verification timestamps, 14-day continuity streaks, QA mission checkoffs, and Karma ledger history.</li>
        <li><strong>Bug Reports &amp; Optional Media:</strong> Bug titles, reproduction notes, hardware metadata (device model, Android OS version, screen resolution), and optional screenshots or 15-second screen clips that you explicitly capture and submit. Media files are stored on Cloudflare R2 and served over HTTPS.</li>
      </ul>
    </section>

    <section>
      <h2>3. Android Sensitive Permissions &amp; How They Are Used</h2>
      <ul>
        <li><strong>Usage Access (<code>PACKAGE_USAGE_STATS</code> — Optional):</strong> Only used if you explicitly opt in after reviewing our in-app disclosure. During an active 60-second QA testing session, BuildGate checks solely whether the enrolled target app remains in the foreground so the timer pauses if you switch away or lock your screen. We <strong>never</strong> read messages, browsing history, or upload lists of unrelated apps to our servers.</li>
        <li><strong>Screen Capture (<code>MediaProjection</code> &amp; Foreground Service):</strong> Activated strictly on demand after Android's system consent prompt when you tap <em>Screenshot</em> or <em>15s Clip</em> inside the floating QA overlay to attach bug evidence.</li>
        <li><strong>Display Over Other Apps (<code>SYSTEM_ALERT_WINDOW</code>):</strong> Powers the optional floating QA timer pill and inline bug-reporting sheet while you test a closed-beta app. You can close the pill at any time via the in-pill Close button or persistent notification.</li>
        <li><strong>Installed Package Checks:</strong> Uses Android's PackageManager solely to verify whether an app you explicitly enrolled in is installed and matches the developer's minimum build version code.</li>
        <li><strong>Notifications (<code>POST_NOTIFICATIONS</code>):</strong> Used for the active QA session controls and optional local daily queue streak reminders (configurable in the Account tab).</li>
      </ul>
      <div class="callout">
        <strong>Zero Ad Trackers &amp; No Data Selling:</strong> BuildGate does not sell your personal data, does not run third-party advertising SDKs, and does not track you across unrelated apps.
      </div>
    </section>

    <section id="account-deletion">
      <h2>4. Account &amp; Data Deletion (Double-Verified Self-Service)</h2>
      <p>You can permanently delete your BuildGate account and all associated data at any time from either the <strong>BuildGate Android app</strong> or the <strong>BuildGate website</strong> (<a href="https://buildgatehub.com">https://buildgatehub.com</a>):</p>
      <ol style="color:#cbd5e1;font-size:15px;padding-left:20px;">
        <li>Sign in and open the <strong>Account</strong> tab.</li>
        <li>Scroll to the <strong>Danger Zone</strong> section and tap <strong>Delete Account &amp; All Data</strong>.</li>
        <li><strong>Step 1 Verification:</strong> Review the summary of data to be permanently erased and tap <em>Continue to Final Confirmation</em>.</li>
        <li><strong>Step 2 Verification:</strong> Type <code>DELETE</code> to confirm and tap <em>Permanently Delete Account</em>.</li>
      </ol>
      <div class="danger">
        <strong>What Is Permanently Deleted Immediately:</strong> Your authentication credentials, developer/tester profile, Karma balance &amp; ledger history, published app campaigns, QA missions, active/completed enrollments, daily verification logs, and submitted bug reports are immediately and irreversibly deleted via cascading database deletion. Any uploaded bug media files can also be purged upon request by emailing <a href="mailto:support@buildgatehub.com">support@buildgatehub.com</a>.
      </div>
    </section>

    <section>
      <h2>5. Security &amp; Infrastructure</h2>
      <p>All traffic between the BuildGate Android app, website, Supabase (PostgreSQL with Row Level Security), and Cloudflare Workers/R2 is encrypted in transit using HTTPS/TLS.</p>
    </section>

    <section>
      <h2>6. Contact Us</h2>
      <p>Questions, privacy requests, or manual data-deletion requests? Email us at <a href="mailto:support@buildgatehub.com">support@buildgatehub.com</a>.</p>
    </section>

    <footer>
      © 2026 BuildGate Hub (MKD Interactive) &nbsp;•&nbsp; <a href="https://buildgatehub.com">buildgatehub.com</a> &nbsp;•&nbsp; <a href="https://buildgatehub.com/privacy">Privacy Policy</a>
    </footer>
  </div>
</body>
</html>`;

  return new Response(html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "public, max-age=300",
    },
  });
}

function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

interface PublicAppListingRow {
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
}

async function fetchPublicStats(env: Env): Promise<{ activeApps: number; graduatedApps: number; activeTesters: number; openSlots: number }> {
  if (!env.SUPABASE_URL || !env.SUPABASE_PUBLISHABLE_KEY) {
    return { activeApps: 0, graduatedApps: 0, activeTesters: 0, openSlots: 0 };
  }
  try {
    const res = await fetch(
      `${env.SUPABASE_URL}/rest/v1/app_discovery_feed?select=active_testers_count,target_testers,graduated_at`,
      {
        headers: {
          apikey: env.SUPABASE_PUBLISHABLE_KEY,
          Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
        },
        cf: { cacheTtl: 60, cacheEverything: true } as RequestInitCfProperties,
      }
    );
    if (!res.ok) return { activeApps: 0, graduatedApps: 0, activeTesters: 0, openSlots: 0 };
    const rows = (await res.json()) as Array<{ active_testers_count?: number; target_testers?: number; graduated_at?: string | null }>;
    let activeApps = 0;
    let graduatedApps = 0;
    let activeTesters = 0;
    let openSlots = 0;
    for (const r of rows) {
      const active = Number(r.active_testers_count ?? 0);
      const target = Number(r.target_testers ?? 16);
      if (r.graduated_at) {
        graduatedApps += 1;
      } else {
        activeApps += 1;
        activeTesters += active;
        openSlots += Math.max(0, target - active);
      }
    }
    return { activeApps, graduatedApps, activeTesters, openSlots };
  } catch {
    return { activeApps: 0, graduatedApps: 0, activeTesters: 0, openSlots: 0 };
  }
}

async function fetchPublicAppByPackage(env: Env, packageName: string): Promise<PublicAppListingRow | null> {
  if (!env.SUPABASE_URL || !env.SUPABASE_PUBLISHABLE_KEY) return null;
  try {
    const encodedPkg = encodeURIComponent(packageName);
    const res = await fetch(
      `${env.SUPABASE_URL}/rest/v1/app_discovery_feed?package_name=eq.${encodedPkg}&select=id,title,package_name,category,short_summary,icon_url,google_group_url,play_store_opt_in_url,current_build_version,target_testers,target_days,active_testers_count,external_testers_count,cohort_started_at,cohort_ends_at&limit=1`,
      {
        headers: {
          apikey: env.SUPABASE_PUBLISHABLE_KEY,
          Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
        },
        cf: { cacheTtl: 60, cacheEverything: true } as RequestInitCfProperties,
      }
    );
    if (!res.ok) return null;
    const rows = (await res.json()) as PublicAppListingRow[];
    return rows.length > 0 ? rows[0] : null;
  } catch {
    return null;
  }
}

async function handleLandingPage(env: Env, url: URL): Promise<Response> {
  // Preserve OAuth PKCE callbacks (?code=...) seamlessly by forwarding to /hub
  if (url.searchParams.has("code") || url.searchParams.has("error") || url.searchParams.has("error_description")) {
    return Response.redirect(`${url.origin}/hub${url.search}`, 302);
  }

  const stats = await fetchPublicStats(env);
  const publicOrigin = (env.PUBLIC_ORIGIN || url.origin).replace(/\/$/, "");
  const statsBanner =
    stats.activeApps > 0 || stats.graduatedApps > 0
      ? `<div class="stats">
          <div class="stat"><div class="num">${stats.activeApps}</div><div class="lbl">Active Closed Tests</div></div>
          <div class="stat"><div class="num">${stats.activeTesters}</div><div class="lbl">Active Tester Slots</div></div>
          <div class="stat"><div class="num">${stats.openSlots}</div><div class="lbl">Open Slots Recruiting</div></div>
          <div class="stat"><div class="num">${stats.graduatedApps > 0 ? stats.graduatedApps : "0"}</div><div class="lbl">${stats.graduatedApps > 0 ? "🏆 Shipped to Play" : "Play Console Access Needed"}</div></div>
        </div>`
      : `<div class="stats">
          <div class="stat"><div class="num">100%</div><div class="lbl">Free Karma-Powered</div></div>
          <div class="stat"><div class="num">14–30d</div><div class="lbl">Synced Play Cohort Clock</div></div>
          <div class="stat"><div class="num">60s</div><div class="lbl">Real On-Device Verification</div></div>
          <div class="stat"><div class="num">0</div><div class="lbl">Play Console Access Needed</div></div>
        </div>`;

  const html = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>BuildGate Hub — Android Closed Testing &amp; Developer QA Companion</title>
  <meta name="description" content="Get 12+ real Android closed testers for 14+ days — free, zero Play Console access, verified daily check-ins, floating QA bug overlay, and desktop Dev Hub." />
  <meta property="og:title" content="BuildGate Hub — Android Closed Testing & Developer QA Companion" />
  <meta property="og:description" content="Get 12+ real Android closed testers for 14+ days — free, zero Play Console access, verified daily check-ins, and a full desktop Dev Hub." />
  <meta property="og:type" content="website" />
  <meta property="og:url" content="${publicOrigin}/" />
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <script>
    // Preserve implicit OAuth tokens (#access_token=...) and legacy #/ deep links by forwarding to /hub
    if (window.location.hash && (window.location.hash.includes('access_token=') || window.location.hash.startsWith('#/'))) {
      window.location.replace('/hub' + window.location.search + window.location.hash);
    }
  </script>
  <style>
    :root { --bg:#0b1120; --surface:#111a2e; --card:#17223a; --text:#f8fafc; --muted:#94a3b8; --accent:#818cf8; --accent-strong:#6366f1; --mint:#34d399; --border:rgba(148,163,184,0.18); }
    * { box-sizing:border-box; }
    body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Inter","Segoe UI",Roboto,sans-serif; background:radial-gradient(circle at top center, #1e1b4b 0%, var(--bg) 48%); color:var(--text); line-height:1.6; }
    .wrap { max-width:1040px; margin:0 auto; padding:28px 20px 72px; }
    nav { display:flex; align-items:center; justify-content:space-between; gap:16px; flex-wrap:wrap; margin-bottom:48px; }
    .brand { display:flex; align-items:center; gap:12px; text-decoration:none; color:var(--text); font-weight:800; font-size:20px; letter-spacing:-0.02em; }
    .brand img { width:36px; height:36px; }
    .nav-links { display:flex; align-items:center; gap:14px; flex-wrap:wrap; }
    .nav-links a { color:#cbd5e1; text-decoration:none; font-size:14px; font-weight:600; }
    .nav-links a:hover { color:#fff; }
    .btn { display:inline-flex; align-items:center; justify-content:center; gap:8px; padding:12px 20px; border-radius:12px; font-weight:700; font-size:15px; text-decoration:none; transition:transform .12s ease, opacity .12s ease; cursor:pointer; }
    .btn:hover { transform:translateY(-1px); }
    .btn-primary { background:linear-gradient(135deg, #6366f1, #4f46e5); color:#fff; box-shadow:0 10px 26px rgba(99,102,241,0.35); }
    .btn-mint { background:rgba(52,211,153,0.15); color:var(--mint); border:1px solid rgba(52,211,153,0.4); }
    .btn-ghost { background:rgba(148,163,184,0.1); color:#e2e8f0; border:1px solid var(--border); }
    .hero { text-align:center; max-width:780px; margin:0 auto 44px; }
    .pill { display:inline-block; padding:6px 12px; border-radius:999px; background:rgba(129,140,248,0.14); border:1px solid rgba(129,140,248,0.35); color:#c7d2fe; font-size:12.5px; font-weight:700; margin-bottom:18px; }
    h1 { font-size:clamp(32px, 5vw, 52px); line-height:1.1; letter-spacing:-0.03em; margin:0 0 18px; }
    .hero p { font-size:18px; color:var(--muted); margin:0 0 28px; }
    .cta-row { display:flex; align-items:center; justify-content:center; gap:12px; flex-wrap:wrap; }
    .stats { display:grid; grid-template-columns:repeat(auto-fit, minmax(180px, 1fr)); gap:14px; margin:40px 0; }
    .stat { background:var(--card); border:1px solid var(--border); border-radius:16px; padding:18px; text-align:center; }
    .stat .num { font-size:28px; font-weight:800; color:var(--mint); letter-spacing:-0.02em; }
    .stat .lbl { font-size:13px; color:var(--muted); margin-top:4px; }
    .grid { display:grid; grid-template-columns:repeat(auto-fit, minmax(290px, 1fr)); gap:16px; margin:28px 0 44px; }
    .card { background:var(--card); border:1px solid var(--border); border-radius:18px; padding:22px; }
    .card h3 { margin:0 0 8px; font-size:17px; }
    .card p { margin:0; color:#cbd5e1; font-size:14.5px; }
    .split { display:grid; grid-template-columns:repeat(auto-fit, minmax(310px, 1fr)); gap:18px; margin-bottom:44px; }
    .split ul { margin:10px 0 0; padding-left:18px; color:#cbd5e1; font-size:14.5px; }
    .split li { margin-bottom:6px; }
    .badge-tag { display:inline-block; font-size:12px; font-weight:700; padding:4px 10px; border-radius:8px; margin-bottom:10px; }
    .tag-web { background:rgba(129,140,248,0.18); color:#c7d2fe; }
    .tag-android { background:rgba(52,211,153,0.16); color:var(--mint); }
    footer { text-align:center; color:var(--muted); font-size:13px; padding-top:26px; border-top:1px solid var(--border); }
    footer a { color:var(--accent); text-decoration:none; }
  </style>
</head>
<body>
  <div class="wrap">
    <nav>
      <a class="brand" href="/">
        <img src="/favicon.svg" alt="BuildGate Logo" />
        <span>BuildGate Hub</span>
      </a>
      <div class="nav-links">
        <a href="/hub">Web Dev Hub</a>
        <a href="https://groups.google.com/g/mkd-interactive" target="_blank" rel="noopener">Google Group</a>
        <a href="https://play.google.com/apps/testing/com.buildgatehub.app" target="_blank" rel="noopener">Play Opt-In</a>
        <a href="/privacy">Privacy</a>
        <a class="btn btn-primary" style="padding:8px 14px;font-size:13.5px;" href="/hub">Open Dev Hub →</a>
      </div>
    </nav>

    <section class="hero">
      <div class="pill">🚀 Built for Indie Android Developers • 100% Free • Zero Play Console Access</div>
      <h1>Pass Google Play’s 14-Day Closed Test Without Chasing DMs</h1>
      <p>Recruit 12+ real Android testers through a fair Karma economy, verify real 60-second daily sessions on-device, capture 1-tap screenshots &amp; 15s bug clips, and manage everything from your Desktop Dev Hub.</p>
      <div class="cta-row">
        <a class="btn btn-primary" href="/hub">💻 Open Web Dev Hub</a>
        <a class="btn btn-mint" href="https://play.google.com/apps/testing/com.buildgatehub.app" target="_blank" rel="noopener">📲 Join Android Beta</a>
        <a class="btn btn-ghost" href="https://groups.google.com/g/mkd-interactive" target="_blank" rel="noopener">👥 Join Google Group First</a>
      </div>
    </section>

    ${statsBanner}

    <section class="split">
      <div class="card">
        <span class="badge-tag tag-web">💻 Desktop Web Companion (/hub)</span>
        <h3>Built for Your Developer Desk</h3>
        <ul>
          <li><strong>Triage Kanban + Inline Media Lightbox:</strong> Watch 15s MP4 bug clips and zoom screenshots right inside the browser.</li>
          <li><strong>1-Click GitHub Issue Markdown:</strong> Copy bug repro steps, device/OS specs, and media links straight into GitHub or Linear.</li>
          <li><strong>Play Console Production Packet:</strong> Auto-draft all 6 Play Console answers (&le;300 chars) and download <code>.md</code> / <code>.csv</code> reports.</li>
          <li><strong>Synced Play Cohort Clock:</strong> Set 14d–30d targets, count external testers, and share rich campaign links on Reddit &amp; Discord.</li>
        </ul>
      </div>
      <div class="card">
        <span class="badge-tag tag-android">📱 Android App (com.buildgatehub.app)</span>
        <h3>Built for Real On-Device Testing</h3>
        <ul>
          <li><strong>Guided 3-Step Opt-In:</strong> Google Group → Play Web Opt-In → automatic <code>PackageManager</code> install verification.</li>
          <li><strong>Floating QA Overlay Pill:</strong> Pause-safe 60s check-in timer, 1-tap screenshots, 15s screen clips, and in-overlay QA missions.</li>
          <li><strong>Daily Queue Playlist:</strong> Step smoothly from one enrolled app to the next with 1-day streak grace and instant Karma rewards.</li>
          <li><strong>Zero SDK &amp; Zero Play Console Access:</strong> Just paste your public Group &amp; Play Opt-In links—no credentials ever shared.</li>
        </ul>
      </div>
    </section>

    <section class="grid">
      <div class="card">
        <h3>1. Publish in 60 Seconds</h3>
        <p>Paste your Google Group URL, Play Web Opt-In link, and package name. Pick a 14d, 16d (recommended), 21d, or 30d target.</p>
      </div>
      <div class="card">
        <h3>2. Earn Karma by Testing</h3>
        <p>Test fellow indie devs’ apps for 60s/day (+10⚡) and file real bugs (+25⚡) to boost your own app to the top of Discover.</p>
      </div>
      <div class="card">
        <h3>3. Graduate to Production</h3>
        <p>Track all 12+ testers on the synced Safe-to-Uninstall date, nudge pending testers, and export your Play Console answers in 1 click.</p>
      </div>
    </section>

    <footer>
      © 2026 BuildGate Hub (MKD Interactive) &nbsp;•&nbsp; <a href="/hub">Web Dev Hub</a> &nbsp;•&nbsp; <a href="/privacy">Privacy Policy</a> &nbsp;•&nbsp; <a href="https://play.google.com/store/apps/details?id=com.buildgatehub.app" target="_blank" rel="noopener">Google Play</a>
    </footer>
  </div>
</body>
</html>`;

  return new Response(html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "public, max-age=60",
    },
  });
}

interface PublicDevProfilePayload {
  found?: boolean;
  is_private?: boolean;
  profile?: {
    id: string;
    username: string;
    bio?: string;
    avatar_url?: string | null;
    website_url?: string | null;
    github_url?: string | null;
    x_url?: string | null;
    play_developer_url?: string | null;
    karma_points?: number;
    trusted_score?: number;
    member_since?: string;
    apps_published_count?: number;
    apps_graduated_count?: number;
    play_verified_count?: number;
    bugs_triaged_count?: number;
    testers_helped_count?: number;
  };
  showcase_items?: Array<{
    id: string;
    title: string;
    package_name?: string | null;
    play_store_url: string;
    short_description?: string;
    icon_url?: string | null;
    screenshot_urls?: string[];
  }>;
}

async function handleDeveloperProfilePage(env: Env, url: URL, rawHandle: string): Promise<Response> {
  const cleanHandle = decodeURIComponent(rawHandle).trim().replace(/^@/, "");
  const publicOrigin = (env.PUBLIC_ORIGIN || url.origin).replace(/\/$/, "");
  const shareUrl = `${publicOrigin}/dev/${encodeURIComponent(cleanHandle)}`;
  const hubUrl = `${publicOrigin}/hub#/dev/${encodeURIComponent(cleanHandle)}`;
  const deepLinkUrl = `buildgate://dev/${encodeURIComponent(cleanHandle)}`;

  let data: PublicDevProfilePayload | null = null;
  let ownedApps: Array<PublicAppListingRow & { graduated_at?: string | null; production_play_url?: string | null; play_verified_at?: string | null }> = [];

  if (env.SUPABASE_URL && env.SUPABASE_PUBLISHABLE_KEY) {
    try {
      const rpcRes = await fetch(`${env.SUPABASE_URL}/rest/v1/rpc/get_public_developer_profile`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          apikey: env.SUPABASE_PUBLISHABLE_KEY,
          Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
        },
        body: JSON.stringify({ p_handle_or_id: cleanHandle }),
      });
      if (rpcRes.ok) {
        data = (await rpcRes.json()) as PublicDevProfilePayload;
      }
      if (data?.found && data.profile?.id) {
        const appsRes = await fetch(
          `${env.SUPABASE_URL}/rest/v1/app_discovery_feed?owner_id=eq.${encodeURIComponent(data.profile.id)}&order=created_at.desc`,
          {
            headers: {
              apikey: env.SUPABASE_PUBLISHABLE_KEY,
              Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
            },
          }
        );
        if (appsRes.ok) {
          ownedApps = (await appsRes.json()) as typeof ownedApps;
        }
      }
    } catch {
      data = null;
    }
  }

  if (!data?.found || !data.profile) {
    const isPriv = Boolean(data?.is_private);
    const notFoundHtml = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>${isPriv ? "Private Developer Profile" : "Developer Not Found"} — BuildGate Hub</title>
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <style>
    body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Inter","Segoe UI",sans-serif; background:#11131f; color:#f8fafc; display:flex; align-items:center; justify-content:center; min-height:100vh; padding:24px; }
    .card { max-width:500px; width:100%; background:#1a1d2e; border:1.5px solid #334155; border-radius:24px; padding:32px; text-align:center; }
    a.btn { display:inline-block; margin-top:18px; padding:12px 22px; border-radius:16px; background:#5865f2; border-bottom:4px solid #3730a3; color:#fff; text-decoration:none; font-weight:800; }
  </style>
</head>
<body>
  <div class="card">
    <div style="font-size:42px;margin-bottom:8px;">🕵️</div>
    <h2 style="margin:0 0 8px;">${isPriv ? "This Developer Profile Is Private" : `@${escapeHtml(cleanHandle)} Not Found`}</h2>
    <p style="color:#a3aed0;margin:0;">${isPriv ? "The developer has set their BuildGate portfolio to private." : "Check the @handle spelling or browse active indie apps on BuildGate Hub."}</p>
    <a class="btn" href="/hub">Explore BuildGate Hub →</a>
  </div>
</body>
</html>`;
    return new Response(notFoundHtml, {
      status: 404,
      headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "public, max-age=30" },
    });
  }

  const p = data.profile;
  const handle = p.username;
  const bio = (p.bio || "").trim();
  const shipped = Number(p.apps_graduated_count ?? 0);
  const published = Number(p.apps_published_count ?? 0);
  const triaged = Number(p.bugs_triaged_count ?? 0);
  const helped = Number(p.testers_helped_count ?? 0);
  const karma = Number(p.karma_points ?? 50);
  const trust = Number(p.trusted_score ?? 5.0).toFixed(1);
  const showcase = data.showcase_items || [];
  const totalPortfolio = ownedApps.length + showcase.length;

  const ogTitle = `@${handle} — Indie Android Developer Portfolio on BuildGate`;
  const ogDesc = bio
    ? `${bio} • ${shipped} shipped on Google Play, ${totalPortfolio} apps in portfolio, ${trust}★ Trust on BuildGate Hub.`
    : `Check out @${handle}’s Android apps & portfolio on BuildGate Hub (${shipped} shipped on Play, ${helped} indie apps tested, ${trust}★ Trust).`;
  const ogImage = p.avatar_url?.trim() || `${publicOrigin}/favicon.svg`;

  const socialPills = [
    p.play_developer_url ? `<a class="pill-link" href="${escapeHtml(p.play_developer_url)}" target="_blank" rel="noopener">▶️ Google Play Developer ↗</a>` : "",
    p.website_url ? `<a class="pill-link" href="${escapeHtml(p.website_url)}" target="_blank" rel="noopener">🌐 Website ↗</a>` : "",
    p.github_url ? `<a class="pill-link" href="${escapeHtml(p.github_url)}" target="_blank" rel="noopener">🐙 GitHub ↗</a>` : "",
    p.x_url ? `<a class="pill-link" href="${escapeHtml(p.x_url)}" target="_blank" rel="noopener">𝕏 X / Twitter ↗</a>` : "",
  ].filter(Boolean).join("");

  const appCardsHtml = [
    ...ownedApps.map((app) => {
      const isGrad = Boolean(app.graduated_at);
      const isVer = Boolean(app.play_verified_at);
      const href = isGrad
        ? (app.production_play_url || `https://play.google.com/store/apps/details?id=${encodeURIComponent(app.package_name)}`)
        : `${publicOrigin}/app/${encodeURIComponent(app.package_name)}`;
      const badge = isGrad
        ? `<span class="tag tag-mint">${isVer ? "✅ Play-Verified" : "🏆 Live on Play"}</span>`
        : `<span class="tag tag-violet">🧪 Closed Testing</span>`;
      return `<div class="app-card">
        <div class="app-head">
          ${app.icon_url ? `<img class="app-icon" src="${escapeHtml(app.icon_url)}" alt="${escapeHtml(app.title)}" />` : `<div class="app-fallback">${escapeHtml(app.title.slice(0, 1).toUpperCase())}</div>`}
          <div style="flex:1;min-width:0;">
            <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;">
              <h3 style="margin:0;font-size:17px;">${escapeHtml(app.title)}</h3>
              ${badge}
            </div>
            <div style="font-size:12.5px;color:#a3aed0;">${escapeHtml(app.category || "Android")} • <code>${escapeHtml(app.package_name)}</code></div>
          </div>
        </div>
        ${app.short_summary ? `<p style="margin:10px 0 14px;color:#cbd5e1;font-size:14px;">${escapeHtml(app.short_summary)}</p>` : ""}
        <a class="chunky ${isGrad ? "chunky-mint" : "chunky-primary"}" href="${escapeHtml(href)}" ${isGrad ? `target="_blank" rel="noopener"` : ""}>${isGrad ? "▶️ View on Google Play ↗" : "🧪 Join Closed Test →"}</a>
      </div>`;
    }),
    ...showcase.map((s) => {
      const shots = (s.screenshot_urls || []).slice(0, 4).map((u) =>
        `<a href="${escapeHtml(u)}" target="_blank" rel="noopener"><img class="shot" src="${escapeHtml(u)}" alt="${escapeHtml(s.title)} screenshot" /></a>`
      ).join("");
      return `<div class="app-card">
        <div class="app-head">
          ${s.icon_url ? `<img class="app-icon" src="${escapeHtml(s.icon_url)}" alt="${escapeHtml(s.title)}" />` : `<div class="app-fallback">${escapeHtml(s.title.slice(0, 1).toUpperCase())}</div>`}
          <div style="flex:1;min-width:0;">
            <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;">
              <h3 style="margin:0;font-size:17px;">${escapeHtml(s.title)}</h3>
              <span class="tag tag-gold">⭐ Showcase</span>
            </div>
            ${s.package_name ? `<div style="font-size:12.5px;color:#a3aed0;"><code>${escapeHtml(s.package_name)}</code></div>` : ""}
          </div>
        </div>
        ${s.short_description ? `<p style="margin:10px 0 14px;color:#cbd5e1;font-size:14px;">${escapeHtml(s.short_description)}</p>` : ""}
        ${shots ? `<div class="shots">${shots}</div>` : ""}
        <a class="chunky chunky-primary" href="${escapeHtml(s.play_store_url)}" target="_blank" rel="noopener">🚀 Open Project / Store ↗</a>
      </div>`;
    }),
  ].join("");

  const html = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>${escapeHtml(ogTitle)}</title>
  <meta name="description" content="${escapeHtml(ogDesc)}" />
  <meta property="og:title" content="${escapeHtml(ogTitle)}" />
  <meta property="og:description" content="${escapeHtml(ogDesc)}" />
  <meta property="og:image" content="${escapeHtml(ogImage)}" />
  <meta property="og:url" content="${escapeHtml(shareUrl)}" />
  <meta property="og:type" content="profile" />
  <meta name="twitter:card" content="summary" />
  <meta name="twitter:title" content="${escapeHtml(ogTitle)}" />
  <meta name="twitter:description" content="${escapeHtml(ogDesc)}" />
  <meta name="twitter:image" content="${escapeHtml(ogImage)}" />
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <style>
    :root { --bg:#11131f; --card:#1a1d2e; --surface:#252940; --text:#f8fafc; --muted:#a3aed0; --primary:#5865f2; --primary-ledge:#3730a3; --mint:#10b981; --mint-ledge:#059669; --border:#334155; }
    * { box-sizing:border-box; }
    body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Inter","Segoe UI",sans-serif; background:radial-gradient(circle at top center, #251e52 0%, var(--bg) 50%); color:var(--text); min-height:100vh; padding:24px 16px 64px; line-height:1.55; }
    .wrap { max-width:760px; margin:0 auto; }
    .topbar { display:flex; align-items:center; justify-content:space-between; margin-bottom:20px; }
    .brand { display:flex; align-items:center; gap:10px; text-decoration:none; color:#fff; font-weight:800; font-size:17px; }
    .brand img { width:30px; height:30px; }
    .hero-card { background:var(--card); border:1.5px solid var(--border); border-radius:24px; overflow:hidden; margin-bottom:18px; }
    .banner { height:92px; background:linear-gradient(135deg, #5865f2, #a855f7, #ec4899); display:flex; align-items:flex-start; justify-content:flex-end; padding:12px 16px; }
    .member-pill { background:rgba(255,255,255,0.22); color:#fff; font-size:12px; font-weight:700; padding:5px 11px; border-radius:999px; }
    .hero-body { padding:18px 20px 22px; }
    .id-row { display:flex; align-items:center; gap:16px; margin-top:-46px; margin-bottom:14px; }
    .avatar-ring { width:84px; height:84px; border-radius:50%; padding:4px; background:conic-gradient(#6366f1,#ec4899,#f59e0b,#10b981,#6366f1); flex-shrink:0; }
    .avatar-inner { width:100%; height:100%; border-radius:50%; background:linear-gradient(135deg,#5865f2,#ec4899); display:flex; align-items:center; justify-content:center; overflow:hidden; font-weight:800; font-size:26px; color:#fff; border:3px solid var(--card); }
    .avatar-inner img { width:100%; height:100%; object-fit:cover; }
    h1 { margin:28px 0 4px; font-size:24px; font-weight:900; letter-spacing:-0.02em; }
    .pills { display:flex; flex-wrap:wrap; gap:8px; margin:12px 0; }
    .pill-link { display:inline-flex; align-items:center; gap:6px; padding:6px 12px; border-radius:999px; background:var(--surface); color:var(--text); text-decoration:none; font-size:12.5px; font-weight:700; }
    .stats { display:grid; grid-template-columns:repeat(auto-fit, minmax(130px, 1fr)); gap:10px; margin-bottom:22px; }
    .stat { background:var(--card); border:1.5px solid var(--border); border-radius:18px; padding:14px; }
    .stat .val { font-size:20px; font-weight:900; }
    .stat .lbl { font-size:12px; color:var(--muted); font-weight:600; margin-top:3px; }
    .cta-grid { display:grid; grid-template-columns:1fr 1fr; gap:10px; margin-top:14px; }
    @media (max-width:520px) { .cta-grid { grid-template-columns:1fr; } }
    .chunky { display:inline-flex; align-items:center; justify-content:center; gap:8px; width:100%; padding:11px 16px; border-radius:16px; font-weight:800; font-size:14px; text-decoration:none; color:#fff; }
    .chunky-primary { background:var(--primary); border-bottom:4px solid var(--primary-ledge); }
    .chunky-mint { background:var(--mint); border-bottom:4px solid var(--mint-ledge); }
    .chunky-neutral { background:var(--surface); border-bottom:4px solid #0f172a; color:var(--text); }
    .apps-grid { display:grid; grid-template-columns:1fr; gap:14px; }
    .app-card { background:var(--card); border:1.5px solid var(--border); border-radius:24px; padding:18px; }
    .app-head { display:flex; align-items:center; gap:14px; margin-bottom:10px; }
    .app-icon { width:54px; height:54px; border-radius:16px; object-fit:cover; flex-shrink:0; }
    .app-fallback { width:54px; height:54px; border-radius:16px; background:linear-gradient(135deg,#5865f2,#a855f7); display:flex; align-items:center; justify-content:center; font-weight:900; font-size:22px; flex-shrink:0; }
    .tag { font-size:11.5px; font-weight:800; padding:4px 10px; border-radius:999px; }
    .tag-mint { background:rgba(16,185,129,0.18); color:#34d399; }
    .tag-violet { background:rgba(88,101,242,0.22); color:#c7d2fe; }
    .tag-gold { background:rgba(245,158,11,0.2); color:#fbbf24; }
    .shots { display:flex; gap:10px; overflow-x:auto; margin:10px 0 14px; padding-bottom:4px; }
    .shot { width:130px; height:210px; object-fit:cover; border-radius:14px; border:1px solid var(--border); flex-shrink:0; }
    .foot { text-align:center; margin-top:26px; font-size:12.5px; color:var(--muted); }
    .foot a { color:#818cf8; text-decoration:none; }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="topbar">
      <a class="brand" href="/"><img src="/favicon.svg" alt="BuildGate" /><span>BuildGate Hub</span></a>
      <a href="/hub" style="color:#818cf8;text-decoration:none;font-size:13.5px;font-weight:800;">Open Web Dev Hub →</a>
    </div>

    <div class="hero-card">
      <div class="banner">
        <span class="member-pill">🗓️ Since ${escapeHtml((p.member_since || "2026").slice(0, 10))}</span>
      </div>
      <div class="hero-body">
        <div class="id-row">
          <div class="avatar-ring">
            <div class="avatar-inner">
              ${p.avatar_url ? `<img src="${escapeHtml(p.avatar_url)}" alt="@${escapeHtml(handle)}" />` : escapeHtml(handle.slice(0, 2).toUpperCase())}
            </div>
          </div>
          <div>
            <h1>@${escapeHtml(handle)}</h1>
            <div style="display:flex;gap:6px;flex-wrap:wrap;">
              <span class="tag tag-gold">${karma}⚡ Karma</span>
              <span class="tag tag-violet">${trust}★ Trust</span>
              ${shipped > 0 ? `<span class="tag tag-mint">✅ ${shipped} Shipped</span>` : ""}
            </div>
          </div>
        </div>
        ${bio ? `<p style="margin:0 0 12px;color:#e2e8f0;font-size:15px;">${escapeHtml(bio)}</p>` : ""}
        ${socialPills ? `<div class="pills">${socialPills}</div>` : ""}
        <div class="cta-grid">
          <a class="chunky chunky-primary" href="${escapeHtml(deepLinkUrl)}">📲 Open in BuildGate App</a>
          <a class="chunky chunky-neutral" href="${escapeHtml(hubUrl)}">💻 Interactive Profile in Hub →</a>
        </div>
      </div>
    </div>

    <div class="stats">
      <div class="stat"><div class="val" style="color:#34d399;">🚀 ${shipped}</div><div class="lbl">Live on Play</div></div>
      <div class="stat"><div class="val" style="color:#818cf8;">📱 ${published}</div><div class="lbl">BuildGate Apps</div></div>
      <div class="stat"><div class="val" style="color:#fb7185;">🐞 ${triaged}</div><div class="lbl">Bugs Triaged</div></div>
      <div class="stat"><div class="val" style="color:#38bdf8;">🧪 ${helped}</div><div class="lbl">Apps Tested</div></div>
    </div>

    <h2 style="font-size:19px;font-weight:900;margin:0 0 12px;">🎮 App Showcase (${totalPortfolio})</h2>
    <div class="apps-grid">
      ${appCardsHtml || `<div class="app-card" style="text-align:center;color:var(--muted);">No public apps in portfolio yet.</div>`}
    </div>

    <div class="foot">
      Powered by <a href="/">BuildGate Hub</a> • Indie Android Closed Testing &amp; Developer Portfolios • <a href="https://play.google.com/store/apps/details?id=com.buildgatehub.app" target="_blank" rel="noopener">Get BuildGate on Google Play</a>
    </div>
  </div>
</body>
</html>`;

  return new Response(html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "public, max-age=60",
    },
  });
}

async function handleCampaignSharePage(env: Env, url: URL, rawPackageName: string): Promise<Response> {
  const packageName = decodeURIComponent(rawPackageName).trim();
  const publicOrigin = (env.PUBLIC_ORIGIN || url.origin).replace(/\/$/, "");
  const shareUrl = `${publicOrigin}/app/${encodeURIComponent(packageName)}`;
  const hubUrl = `${publicOrigin}/hub#/app/${encodeURIComponent(packageName)}`;
  const deepLinkUrl = `buildgate://app/${encodeURIComponent(packageName)}`;

  const app = await fetchPublicAppByPackage(env, packageName);
  if (!app) {
    const fallbackHtml = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>BuildGate Closed Test — ${escapeHtml(packageName)}</title>
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <style>
    body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Inter","Segoe UI",sans-serif; background:#0b1120; color:#f8fafc; display:flex; align-items:center; justify-content:center; min-height:100vh; padding:24px; }
    .card { max-width:520px; width:100%; background:#17223a; border:1px solid rgba(148,163,184,0.2); border-radius:20px; padding:28px; text-align:center; }
    a.btn { display:inline-block; margin-top:16px; padding:12px 20px; border-radius:12px; background:#6366f1; color:#fff; text-decoration:none; font-weight:700; }
  </style>
</head>
<body>
  <div class="card">
    <h2>Open in BuildGate Hub</h2>
    <p style="color:#94a3b8;">We couldn’t find an active public listing for <code>${escapeHtml(packageName)}</code>, or it may have already graduated.</p>
    <a class="btn" href="${hubUrl}">Open BuildGate Web Dev Hub →</a>
  </div>
</body>
</html>`;
    return new Response(fallbackHtml, {
      status: 200,
      headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "public, max-age=30" },
    });
  }

  const title = app.title || packageName;
  const activeCount = Number(app.active_testers_count ?? 0);
  const externalCount = Number(app.external_testers_count ?? 0);
  const targetTesters = Number(app.target_testers ?? 16);
  const targetDays = Number(app.target_days ?? 16);
  const isFull = activeCount >= targetTesters;
  const slotsOpen = Math.max(0, targetTesters - activeCount);
  const combinedCount = activeCount + externalCount;
  const cohortActive = Boolean(app.cohort_started_at && app.cohort_ends_at);
  const safeUninstallDate = app.cohort_ends_at ? app.cohort_ends_at.slice(0, 10) : null;
  const statusLine = cohortActive
    ? `🛡️ Play Clock Active • Safe Uninstall: ${safeUninstallDate}`
    : `🔥 Warm-Up (${combinedCount}/12 Recruiting) • Earn +10⚡/day right away`;
  const ogDesc = app.short_summary?.trim()
    ? `${app.short_summary.trim()} — ${isFull ? "Roster Full" : `${slotsOpen} of ${targetTesters} tester slots open`} (${targetDays}-day Android closed test on BuildGate Hub).`
    : `Join the ${targetDays}-day Android closed test for ${title} on BuildGate Hub (${isFull ? "Roster Full" : `${slotsOpen}/${targetTesters} slots open`}).`;
  const ogImage = app.icon_url?.trim() || `${publicOrigin}/favicon.svg`;

  const html = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>${escapeHtml(title)} — Android Closed Test on BuildGate Hub</title>
  <meta name="description" content="${escapeHtml(ogDesc)}" />
  <meta property="og:title" content="${escapeHtml(title)} — Android Closed Test (${targetDays}d)" />
  <meta property="og:description" content="${escapeHtml(ogDesc)}" />
  <meta property="og:image" content="${escapeHtml(ogImage)}" />
  <meta property="og:url" content="${escapeHtml(shareUrl)}" />
  <meta property="og:type" content="website" />
  <meta name="twitter:card" content="summary" />
  <meta name="twitter:title" content="${escapeHtml(title)} — Android Closed Test (${targetDays}d)" />
  <meta name="twitter:description" content="${escapeHtml(ogDesc)}" />
  <meta name="twitter:image" content="${escapeHtml(ogImage)}" />
  <link rel="icon" type="image/svg+xml" href="/favicon.svg" />
  <style>
    :root { --bg:#0b1120; --card:#17223a; --text:#f8fafc; --muted:#94a3b8; --accent:#6366f1; --mint:#34d399; --border:rgba(148,163,184,0.2); }
    * { box-sizing:border-box; }
    body { margin:0; font-family:-apple-system,BlinkMacSystemFont,"Inter","Segoe UI",sans-serif; background:radial-gradient(circle at top center, #1e1b4b 0%, var(--bg) 52%); color:var(--text); min-height:100vh; padding:28px 16px 56px; }
    .wrap { max-width:640px; margin:0 auto; }
    .topbar { display:flex; align-items:center; justify-content:space-between; margin-bottom:24px; }
    .brand { display:flex; align-items:center; gap:10px; text-decoration:none; color:#fff; font-weight:800; font-size:17px; }
    .brand img { width:30px; height:30px; }
    .card { background:var(--card); border:1px solid var(--border); border-radius:22px; padding:24px; box-shadow:0 20px 50px rgba(0,0,0,0.35); }
    .head { display:flex; align-items:center; gap:16px; margin-bottom:16px; }
    .icon { width:64px; height:64px; border-radius:16px; object-fit:cover; background:#1e293b; border:1px solid var(--border); flex-shrink:0; }
    .icon-fallback { width:64px; height:64px; border-radius:16px; background:linear-gradient(135deg,#6366f1,#4f46e5); display:flex; align-items:center; justify-content:center; font-size:26px; font-weight:800; color:#fff; flex-shrink:0; }
    h1 { margin:0 0 4px; font-size:24px; line-height:1.2; }
    .meta { font-size:13px; color:var(--muted); }
    .badges { display:flex; flex-wrap:wrap; gap:8px; margin:14px 0 18px; }
    .badge { padding:6px 11px; border-radius:10px; font-size:12.5px; font-weight:700; background:rgba(129,140,248,0.16); color:#c7d2fe; }
    .badge.open { background:rgba(52,211,153,0.16); color:var(--mint); }
    .badge.full { background:rgba(248,113,113,0.16); color:#fca5a5; }
    .summary { color:#cbd5e1; font-size:15px; margin:0 0 18px; }
    .status-box { background:rgba(15,23,42,0.65); border:1px solid var(--border); border-radius:14px; padding:12px 14px; font-size:13.5px; color:#e2e8f0; margin-bottom:20px; }
    .actions { display:flex; flex-direction:column; gap:10px; }
    .btn { display:flex; align-items:center; justify-content:center; gap:8px; width:100%; padding:13px 16px; border-radius:12px; font-weight:700; font-size:15px; text-decoration:none; border:none; cursor:pointer; }
    .btn-primary { background:linear-gradient(135deg,#6366f1,#4f46e5); color:#fff; }
    .btn-mint { background:rgba(52,211,153,0.16); color:var(--mint); border:1px solid rgba(52,211,153,0.4); }
    .btn-outline { background:rgba(148,163,184,0.1); color:#e2e8f0; border:1px solid var(--border); }
    .row { display:grid; grid-template-columns:1fr 1fr; gap:10px; }
    @media (max-width:480px) { .row { grid-template-columns:1fr; } }
    .foot { text-align:center; margin-top:18px; font-size:12.5px; color:var(--muted); }
    .foot a { color:#818cf8; text-decoration:none; }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="topbar">
      <a class="brand" href="/"><img src="/favicon.svg" alt="BuildGate" /><span>BuildGate Hub</span></a>
      <a href="/hub" style="color:#818cf8;text-decoration:none;font-size:13.5px;font-weight:700;">Open Web Dev Hub →</a>
    </div>

    <div class="card">
      <div class="head">
        ${
          app.icon_url
            ? `<img class="icon" src="${escapeHtml(app.icon_url)}" alt="${escapeHtml(title)}" />`
            : `<div class="icon-fallback">${escapeHtml(title.slice(0, 1).toUpperCase())}</div>`
        }
        <div>
          <h1>${escapeHtml(title)}</h1>
          <div class="meta">${escapeHtml(app.category || "Android App")} • <code>${escapeHtml(packageName)}</code> • ${escapeHtml(app.current_build_version || "Beta")}</div>
        </div>
      </div>

      <div class="badges">
        <span class="badge ${isFull ? "full" : "open"}">${isFull ? `✅ Roster Full (${activeCount}/${targetTesters})` : `🟢 ${slotsOpen} of ${targetTesters} Slots Open`}</span>
        <span class="badge">📅 ${targetDays}-Day Target</span>
        <span class="badge">⚡ +10 Karma/Day</span>
      </div>

      ${app.short_summary ? `<p class="summary">${escapeHtml(app.short_summary)}</p>` : ""}

      <div class="status-box">${escapeHtml(statusLine)}</div>

      <div class="actions">
        <a class="btn btn-primary" href="${escapeHtml(deepLinkUrl)}">📲 Open in BuildGate Android App</a>
        <div class="row">
          ${app.google_group_url ? `<a class="btn btn-outline" href="${escapeHtml(app.google_group_url)}" target="_blank" rel="noopener">1. Join Google Group ↗</a>` : ""}
          ${app.play_store_opt_in_url ? `<a class="btn btn-mint" href="${escapeHtml(app.play_store_opt_in_url)}" target="_blank" rel="noopener">2. Play Web Opt-In ↗</a>` : ""}
        </div>
        <a class="btn btn-outline" href="${escapeHtml(hubUrl)}">💻 Inspect &amp; Triage in Web Dev Hub</a>
      </div>
    </div>

    <div class="foot">
      Don’t have the BuildGate Android app yet? <a href="https://play.google.com/apps/testing/com.buildgatehub.app" target="_blank" rel="noopener">Join the BuildGate Beta on Google Play</a> · <a href="/">Learn how BuildGate works</a>
    </div>
  </div>
</body>
</html>`;

  return new Response(html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "public, max-age=60",
    },
  });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders(request) });
    }

    if (url.pathname === "/" && request.method === "GET") {
      return handleLandingPage(env, url);
    }

    if ((url.pathname === "/hub" || url.pathname === "/hub/") && request.method === "GET") {
      // Static Assets serves index.html directly at "/" (fetching "/index.html" triggers a 307 to "/")
      const assetUrl = new URL("/", url.origin);
      return env.ASSETS.fetch(new Request(assetUrl.toString(), request));
    }

    if (url.pathname.startsWith("/app/") && request.method === "GET") {
      const pkg = url.pathname.replace(/^\/app\//, "").replace(/\/+$/, "");
      if (pkg.length > 0 && !pkg.includes("/")) {
        return handleCampaignSharePage(env, url, pkg);
      }
    }

    if (url.pathname.startsWith("/dev/") && request.method === "GET") {
      const handle = url.pathname.replace(/^\/dev\//, "").replace(/\/+$/, "").replace(/^@/, "");
      if (handle.length > 0 && !handle.includes("/")) {
        return handleDeveloperProfilePage(env, url, handle);
      }
    }

    if ((url.pathname === "/privacy" || url.pathname === "/privacy-policy") && request.method === "GET") {
      return handlePrivacyPolicyPage();
    }

    if (url.pathname === "/api/media/upload" && request.method === "POST") {
      return handleMediaUpload(request, env, url);
    }

    if (url.pathname.startsWith("/media/") && (request.method === "GET" || request.method === "HEAD")) {
      return handleMediaServe(request, env, url);
    }

    if (url.pathname === "/api/health") {
      return jsonResponse(request, {
        status: "ok",
        host: url.host,
        r2Bound: Boolean(env.MEDIA_BUCKET),
      });
    }

    // Serve Kotlin/WasmJS Web Companion & .well-known/assetlinks.json from Workers Static Assets
    return env.ASSETS.fetch(request);
  },

  async scheduled(_controller: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    if (!env.SUPABASE_URL || !env.DIGEST_CRON_SECRET) {
      console.warn("Daily digest cron skipped: missing SUPABASE_URL or DIGEST_CRON_SECRET");
      return;
    }
    const url = `${env.SUPABASE_URL.replace(/\/+$/, "")}/functions/v1/send-daily-digests`;
    ctx.waitUntil(
      fetch(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-cron-secret": env.DIGEST_CRON_SECRET,
        },
      })
        .then(async (res) => {
          const text = await res.text();
          console.log(`send-daily-digests HTTP ${res.status}: ${text}`);
        })
        .catch((err) => {
          console.error("send-daily-digests cron error:", err);
        })
    );
  },
} satisfies ExportedHandler<Env>;
