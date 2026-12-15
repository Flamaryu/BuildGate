// Supabase Edge Function: verify-deeplink-heartbeat (v2)
// Supports:
//  1. Legacy Day-1 nonce confirmation: { nonce, package_name }
//  2. Home-screen BuildGate tester auto-credit: { package_name, bg_tester_token, active_seconds, install_id?, version_code? }
//  3. Anonymous External tester telemetry: { package_name, install_id, active_seconds, version_code? }

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

interface HeartbeatPayload {
  nonce?: string;
  package_name?: string;
  bg_tester_token?: string;
  install_id?: string;
  active_seconds?: number;
  version_code?: number;
  build_version?: string;
  // Optional non-PII hardware coverage fields (stored only when app_listings.collect_device_specs = true)
  os_version?: string;
  device_model?: string;
  device_type?: string;
  screen_resolution?: string;
  screen_dpi?: number;
  app_version_name?: string;
}

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

async function sha256Hex(input: string): Promise<string> {
  const bytes = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), {
      status: 405,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }

  let body: HeartbeatPayload;
  try {
    body = await req.json();
  } catch {
    return new Response(JSON.stringify({ error: "Invalid JSON payload" }), {
      status: 400,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceRoleKey) {
    return new Response(JSON.stringify({ error: "Server configuration missing" }), {
      status: 503,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }

  const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey);
  const packageName = body.package_name?.trim();
  const nonce = body.nonce?.trim();
  const testerToken = body.bg_tester_token?.trim();
  const rawInstallId = body.install_id?.trim();

  if (!packageName) {
    return new Response(JSON.stringify({ error: "package_name is required" }), {
      status: 400,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }

  // Mode 1: Existing Day-1 nonce confirmation (backward compatible)
  if (nonce && !testerToken && !rawInstallId) {
    const { data, error } = await supabaseAdmin.rpc("confirm_deeplink_nonce_service", {
      p_session_nonce: nonce,
      p_package_name: packageName,
    });
    if (error) {
      return new Response(JSON.stringify({ verified: false, error: error.message }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }
    return new Response(
      JSON.stringify({
        verified: true,
        result: data,
        callback_deeplink: `buildgate://verify-callback?nonce=${encodeURIComponent(nonce)}&proof=server_verified`,
      }),
      { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } }
    );
  }

  // Mode 2 & 3: BuildGate Home-Screen Auto-Credit OR Anonymous External Telemetry
  const anonHash = rawInstallId
    ? await sha256Hex(`${packageName}:${rawInstallId}`)
    : null;
  const activeSeconds = Math.max(0, Math.min(86400, Math.floor(Number(body.active_seconds ?? 0))));
  const versionCode =
    body.version_code !== undefined && Number.isFinite(Number(body.version_code))
      ? Math.floor(Number(body.version_code))
      : null;
  const screenDpi =
    body.screen_dpi !== undefined && Number.isFinite(Number(body.screen_dpi))
      ? Math.floor(Number(body.screen_dpi))
      : null;

  const { data, error } = await supabaseAdmin.rpc("record_deeplink_heartbeat_service", {
    p_package_name: packageName,
    p_tester_token: testerToken || null,
    p_anon_install_hash: anonHash,
    p_active_seconds: activeSeconds,
    p_version_code: versionCode,
    p_os_version: body.os_version?.trim() || null,
    p_device_model: body.device_model?.trim() || null,
    p_device_type: body.device_type?.trim() || null,
    p_screen_resolution: body.screen_resolution?.trim() || null,
    p_screen_dpi: screenDpi,
    p_app_version_name: (body.app_version_name ?? body.build_version)?.trim() || null,
  });

  if (error) {
    return new Response(JSON.stringify({ ok: false, error: error.message }), {
      status: 400,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }

  return new Response(JSON.stringify({ ok: true, ...data }), {
    status: 200,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
});
