// Supabase Edge Function: verify-and-graduate-app (BG-033)
// Server-side verifies that an app's exact package_name is publicly live on Google Play
// (HTTP 200 and not Early Access / Closed Testing 404) before marking it graduated,
// awarding pro-rated Karma bonuses to mid-clock testers, and notifying testers + community.

import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

interface GraduateRequest {
  app_id?: number | string;
  production_play_url?: string | null;
  graduation_note?: string | null;
}

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function validatePlayUrlMatchesPackage(rawUrl: string | null | undefined, packageName: string): { valid: boolean; canonicalUrl: string; error?: string } {
  const canonical = `https://play.google.com/store/apps/details?id=${packageName}`;
  const trimmed = (rawUrl ?? "").trim();
  if (!trimmed) {
    return { valid: true, canonicalUrl: canonical };
  }
  try {
    const parsed = new URL(trimmed);
    const hostOk = parsed.hostname === "play.google.com" || parsed.hostname === "www.play.google.com";
    const pathOk = parsed.pathname.startsWith("/store/apps/details");
    const idParam = parsed.searchParams.get("id")?.trim();
    if (!hostOk || !pathOk || idParam !== packageName) {
      return {
        valid: false,
        canonicalUrl: canonical,
        error: `Public Google Play URL must point to play.google.com/store/apps/details?id=${packageName}`,
      };
    }
    return { valid: true, canonicalUrl: canonical };
  } catch {
    return {
      valid: false,
      canonicalUrl: canonical,
      error: `Invalid Google Play URL. Expected ${canonical}`,
    };
  }
}

async function verifyLiveOnGooglePlay(packageName: string): Promise<{
  verified: boolean;
  httpStatus: number;
  playTitle?: string;
  error?: string;
  retryable?: boolean;
}> {
  const url = `https://play.google.com/store/apps/details?id=${encodeURIComponent(packageName)}&hl=en&gl=US`;
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);

  try {
    const res = await fetch(url, {
      method: "GET",
      redirect: "follow",
      signal: controller.signal,
      headers: {
        "User-Agent": "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.9",
      },
    });

    if (res.status === 404) {
      return {
        verified: false,
        httpStatus: 404,
        error: `Google Play returned 404 for ${packageName}. Your app still appears to be in Closed Testing or not yet publicly published. Wait until your Production release is live on Google Play, then try again.`,
      };
    }

    if (!res.ok) {
      return {
        verified: false,
        httpStatus: res.status,
        retryable: true,
        error: `Could not reach Google Play right now (HTTP ${res.status}). Please try again in a minute.`,
      };
    }

    const html = await res.text();

    // Detect Early Access / Open Testing track (not full Production release)
    const earlyAccessMarkers = [
      ">Early access<",
      "\"Early access\"",
      "This app is in development",
      "Unreleased",
    ];
    const isEarlyAccess = earlyAccessMarkers.some((m) => html.includes(m));
    if (isEarlyAccess) {
      return {
        verified: false,
        httpStatus: 200,
        error: `Google Play currently lists ${packageName} as Early Access / Open Testing rather than a full Production release. Once your Production track is live, try again.`,
      };
    }

    // Confirm real Play Store app listing content
    const hasListingMarkers =
      html.includes(`id=${packageName}`) ||
      html.includes("itemprop=\"name\"") ||
      html.includes("Install");

    if (!hasListingMarkers) {
      return {
        verified: false,
        httpStatus: 200,
        retryable: true,
        error: `Google Play did not return a standard public store listing for ${packageName}. Please confirm your app is live in Production and try again.`,
      };
    }

    const ogTitleMatch = html.match(/<meta\s+property="og:title"\s+content="([^"]+)"/i)
      ?? html.match(/<title>([^<]+)<\/title>/i);
    const playTitle = ogTitleMatch?.[1]
      ?.replace(/\s*-\s*Apps on Google Play\s*$/i, "")
      ?.trim()
      ?.slice(0, 120);

    return {
      verified: true,
      httpStatus: 200,
      playTitle: playTitle || undefined,
    };
  } catch (err) {
    const isAbort = err instanceof Error && err.name === "AbortError";
    return {
      verified: false,
      httpStatus: 0,
      retryable: true,
      error: isAbort
        ? "Timed out contacting Google Play Store to verify your listing. Please try again."
        : "Network error contacting Google Play Store. Please try again in a minute.",
    };
  } finally {
    clearTimeout(timeout);
  }
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  if (req.method !== "POST") {
    return jsonResponse({ ok: false, error: "Method not allowed" }, 405);
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ ok: false, error: "Authentication required" }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const supabaseServiceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";

  if (!supabaseUrl || !supabaseAnonKey || !supabaseServiceKey) {
    return jsonResponse({ ok: false, error: "Server configuration missing" }, 500);
  }

  let body: GraduateRequest;
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ ok: false, error: "Invalid JSON payload" }, 400);
  }

  const appIdNum = Number(body.app_id);
  if (!Number.isFinite(appIdNum) || appIdNum <= 0) {
    return jsonResponse({ ok: false, error: "Valid app_id is required" }, 400);
  }

  // 1. Verify caller identity via user JWT
  const userClient = createClient(supabaseUrl, supabaseAnonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false },
  });
  const { data: userData, error: userErr } = await userClient.auth.getUser();
  if (userErr || !userData?.user?.id) {
    return jsonResponse({ ok: false, error: "Invalid or expired session" }, 401);
  }
  const callerId = userData.user.id;

  // 2. Load app listing and verify ownership
  const serviceClient = createClient(supabaseUrl, supabaseServiceKey, {
    auth: { persistSession: false },
  });
  const { data: appRow, error: appErr } = await serviceClient
    .from("app_listings")
    .select("id, owner_id, package_name, title, graduated_at")
    .eq("id", appIdNum)
    .maybeSingle();

  if (appErr || !appRow) {
    return jsonResponse({ ok: false, error: "App listing not found" }, 404);
  }
  if (appRow.owner_id !== callerId) {
    return jsonResponse({ ok: false, error: "Only the app owner can graduate this app to Production" }, 403);
  }

  // 3. Validate Play URL matches exact package_name
  const urlCheck = validatePlayUrlMatchesPackage(body.production_play_url, appRow.package_name);
  if (!urlCheck.valid) {
    return jsonResponse({ ok: false, error: urlCheck.error }, 422);
  }

  // 4. Verify app is truly live in Production on Google Play
  const playCheck = await verifyLiveOnGooglePlay(appRow.package_name);
  if (!playCheck.verified) {
    return jsonResponse(
      {
        ok: false,
        verified: false,
        play_http_status: playCheck.httpStatus,
        error: playCheck.error ?? "Could not verify app on Google Play Store.",
      },
      playCheck.retryable ? 502 : 422,
    );
  }

  // 5. Commit verified graduation, pro-rated tester bonuses & community launch notifications
  const { data: rpcData, error: rpcErr } = await serviceClient.rpc("mark_app_graduated_verified", {
    p_app_id: appIdNum,
    p_owner_id: callerId,
    p_production_play_url: urlCheck.canonicalUrl,
    p_graduation_note: body.graduation_note ?? null,
    p_verified_play_title: playCheck.playTitle ?? null,
  });

  if (rpcErr) {
    console.error("mark_app_graduated_verified error:", rpcErr);
    return jsonResponse({ ok: false, error: rpcErr.message || "Graduation RPC failed" }, 500);
  }

  return jsonResponse({
    ok: true,
    verified: true,
    ...(typeof rpcData === "object" && rpcData !== null ? rpcData : {}),
  });
});
