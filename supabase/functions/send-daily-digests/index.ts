// Supabase Edge Function: send-daily-digests (BG-034)
// Triggered every hour by Cloudflare Worker Cron ("0 * * * *").
// Authenticated via shared DIGEST_CRON_SECRET header; invokes
// dispatch_hourly_daily_digests() to send once-a-day local-timezone digests:
//   - 11:00 AM local: New Apps Looking for Testers (last 24h)
//   - 6:00 PM local:  New Community Apps Live on Google Play (last 24h)

import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

function timingSafeEquals(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") {
    return jsonResponse({ ok: false, error: "Method not allowed" }, 405);
  }

  const expectedSecret = Deno.env.get("DIGEST_CRON_SECRET") ?? "";
  const providedSecret = req.headers.get("x-cron-secret") ?? "";
  if (!expectedSecret || !providedSecret || !timingSafeEquals(expectedSecret, providedSecret)) {
    return jsonResponse({ ok: false, error: "Unauthorized" }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const supabaseServiceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!supabaseUrl || !supabaseServiceKey) {
    return jsonResponse({ ok: false, error: "Missing Supabase env" }, 500);
  }

  const serviceClient = createClient(supabaseUrl, supabaseServiceKey, {
    auth: { persistSession: false },
  });

  const { data, error } = await serviceClient.rpc("dispatch_hourly_daily_digests");
  if (error) {
    console.error("dispatch_hourly_daily_digests failed:", error);
    return jsonResponse({ ok: false, error: error.message }, 500);
  }

  return jsonResponse({
    ok: true,
    ...(typeof data === "object" && data !== null ? data : {}),
  });
});
