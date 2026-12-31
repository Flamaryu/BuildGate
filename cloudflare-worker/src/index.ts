import { handleDeveloperProfilePage } from "./developerProfile.ts";
import { renderLanding, summarizeFeed, type FeedRow, type LandingData } from "./pages/landing.ts";
import { htmlResponse } from "./pages/layout.ts";
import { renderPrivacy } from "./pages/privacy.ts";
import { renderAppFallback, renderSharedApp, safeDecode, type PublicAppListingRow } from "./pages/sharedApp.ts";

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

/** Null when the feed can't be read, so the page never shows zeros that aren't true. */
async function fetchLandingData(env: Env): Promise<LandingData | null> {
  if (!env.SUPABASE_URL || !env.SUPABASE_PUBLISHABLE_KEY) return null;
  try {
    const res = await fetch(
      `${env.SUPABASE_URL}/rest/v1/app_discovery_feed?select=title,package_name,category,icon_url,active_testers_count,target_testers,graduated_at,live_on_play_at,testing_closed_at&order=discovery_score.desc`,
      {
        headers: {
          apikey: env.SUPABASE_PUBLISHABLE_KEY,
          Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
        },
        cf: { cacheTtl: 60, cacheEverything: true } as RequestInitCfProperties,
      }
    );
    return res.ok ? summarizeFeed((await res.json()) as FeedRow[]) : null;
  } catch {
    return null;
  }
}

async function fetchPublicAppByPackage(env: Env, packageName: string): Promise<PublicAppListingRow | null> {
  if (!env.SUPABASE_URL || !env.SUPABASE_PUBLISHABLE_KEY) return null;
  try {
    const encodedPkg = encodeURIComponent(packageName);
    const res = await fetch(
      `${env.SUPABASE_URL}/rest/v1/app_discovery_feed?package_name=eq.${encodedPkg}&select=id,title,package_name,category,short_summary,icon_url,google_group_url,play_store_opt_in_url,current_build_version,target_testers,target_days,active_testers_count,external_testers_count,cohort_started_at,cohort_ends_at,graduated_at,live_on_play_at,testing_closed_at,production_play_url&limit=1`,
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

function publicOrigin(env: Env, url: URL): string {
  return (env.PUBLIC_ORIGIN || url.origin).replace(/\/$/, "");
}

async function handleLandingPage(env: Env, url: URL): Promise<Response> {
  // Preserve OAuth PKCE callbacks (?code=...) seamlessly by forwarding to /hub
  if (url.searchParams.has("code") || url.searchParams.has("error") || url.searchParams.has("error_description")) {
    return Response.redirect(`${url.origin}/hub${url.search}`, 302);
  }
  return htmlResponse(renderLanding(await fetchLandingData(env), publicOrigin(env, url)), 60);
}

async function handleSharedAppPage(env: Env, url: URL, rawPackageName: string, zone?: string): Promise<Response> {
  const packageName = safeDecode(rawPackageName).trim();
  const origin = publicOrigin(env, url);
  const app = await fetchPublicAppByPackage(env, packageName);
  return app
    ? htmlResponse(renderSharedApp(app, packageName, origin, zone), 60)
    : htmlResponse(renderAppFallback(packageName, origin), 30);
}

/** Once a day. Must match the entry in wrangler.jsonc; every other cron sends the digests. */
const PLAY_CHECK_CRON = "15 9 * * *";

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
        return handleSharedAppPage(env, url, pkg, request.cf?.timezone as string | undefined);
      }
    }

    if (url.pathname.startsWith("/dev/") && request.method === "GET") {
      const handle = url.pathname.replace(/^\/dev\//, "").replace(/\/+$/, "").replace(/^@/, "");
      if (handle.length > 0 && !handle.includes("/")) {
        return handleDeveloperProfilePage(env, url, handle);
      }
    }

    if ((url.pathname === "/privacy" || url.pathname === "/privacy-policy") && request.method === "GET") {
      return htmlResponse(renderPrivacy(), 300);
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

  async scheduled(controller: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    const job = controller.cron === PLAY_CHECK_CRON ? "check-play-launches" : "send-daily-digests";
    if (!env.SUPABASE_URL || !env.DIGEST_CRON_SECRET) {
      console.warn(`${job} skipped: missing SUPABASE_URL or DIGEST_CRON_SECRET`);
      return;
    }
    ctx.waitUntil(
      fetch(`${env.SUPABASE_URL.replace(/\/+$/, "")}/functions/v1/${job}`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-cron-secret": env.DIGEST_CRON_SECRET,
        },
      })
        .then(async (res) => console.log(`${job} HTTP ${res.status}: ${await res.text()}`))
        .catch((err) => console.error(`${job} cron error:`, err))
    );
  },
} satisfies ExportedHandler<Env>;
