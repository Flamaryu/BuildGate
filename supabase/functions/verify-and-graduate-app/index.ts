// Supabase Edge Function: verify-and-graduate-app (BG-033)
// Server-side verifies that an app's exact package_name is publicly live on Google Play
// (HTTP 200 and not Early Access / Closed Testing 404) before marking it graduated,
// awarding pro-rated Karma bonuses to mid-clock testers, and notifying testers + community.

import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";
import { verifyLiveOnGooglePlay } from "../_shared/googlePlay.ts";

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
