// Supabase Edge Function: check-play-launches
// Triggered once a day by the Cloudflare Worker cron. Looks up every app still in testing on
// Google Play. When one has launched, record_play_check() ends its test and pays its testers.
// Authenticated with the shared DIGEST_CRON_SECRET header, so deploy with --no-verify-jwt.

import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";
import { verifyLiveOnGooglePlay } from "../_shared/googlePlay.ts";

const PARALLEL_LOOKUPS = 5;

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

  const { data: apps, error } = await serviceClient.rpc("apps_for_play_check");
  if (error) {
    console.error("apps_for_play_check failed:", error);
    return jsonResponse({ ok: false, error: error.message }, 500);
  }

  const queue = [...(apps ?? [])] as Array<{ id: number; package_name: string }>;
  const counts: Record<string, number> = {};
  const count = (result: string) => { counts[result] = (counts[result] ?? 0) + 1; };

  async function work() {
    for (let app = queue.shift(); app; app = queue.shift()) {
      const play = await verifyLiveOnGooglePlay(app.package_name);
      // Google Play did not give a clear answer. Leave the app alone until tomorrow.
      if (play.retryable || (play.verified && !play.isStorePage)) {
        count("unclear");
        continue;
      }
      const { data, error: saveError } = await serviceClient.rpc("record_play_check", {
        p_app_id: app.id,
        p_is_live: play.verified,
      });
      if (saveError) console.error(`record_play_check failed for app ${app.id}:`, saveError);
      count(saveError ? "failed" : (data?.result ?? "unknown"));
    }
  }
  await Promise.all(Array.from({ length: PARALLEL_LOOKUPS }, work));

  return jsonResponse({ ok: !counts.failed, checked: apps?.length ?? 0, ...counts });
});
