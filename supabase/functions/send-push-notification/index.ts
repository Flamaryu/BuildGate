// Supabase Edge Function: send-push-notification (FCM HTTP v1)
// Trigger via Supabase Database Webhook on `public.notifications` INSERT.
// Required Supabase Secrets:
//   - FIREBASE_SERVICE_ACCOUNT_JSON (raw JSON string of Firebase Admin service account)
//   - SUPABASE_URL (auto-provided)
//   - SUPABASE_SERVICE_ROLE_KEY (auto-provided)

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

interface NotificationRecord {
  id: number;
  user_id: string;
  type: string;
  title: string;
  body: string;
  target_app_id?: number | null;
}

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

function base64UrlEncode(input: Uint8Array | string): string {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input) : input;
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const cleaned = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const raw = atob(cleaned);
  const buf = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) buf[i] = raw.charCodeAt(i);
  return buf.buffer;
}

async function getGoogleAccessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = base64UrlEncode(
    JSON.stringify({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600,
    })
  );
  const signingInput = `${header}.${claim}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(signingInput)
  );
  const jwt = `${signingInput}.${base64UrlEncode(new Uint8Array(signature))}`;

  const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });
  if (!tokenRes.ok) {
    throw new Error(`OAuth token error: ${tokenRes.status} ${await tokenRes.text()}`);
  }
  const data = (await tokenRes.json()) as { access_token: string };
  return data.access_token;
}

Deno.serve(async (req) => {
  try {
    const rawSa = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");

    if (!rawSa || !supabaseUrl || !serviceRoleKey) {
      return new Response(
        JSON.stringify({ ok: false, error: "Missing FIREBASE_SERVICE_ACCOUNT_JSON or Supabase env vars" }),
        { status: 503, headers: { "Content-Type": "application/json" } }
      );
    }

    const payload = (await req.json()) as { record?: NotificationRecord };
    const record = payload.record;
    if (!record?.user_id || !record?.title) {
      return new Response(JSON.stringify({ ok: true, skipped: "No notification record" }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }

    const supabase = createClient(supabaseUrl, serviceRoleKey);
    const { data: tokens, error } = await supabase
      .from("device_push_tokens")
      .select("fcm_token")
      .eq("user_id", record.user_id);

    if (error || !tokens || tokens.length === 0) {
      return new Response(JSON.stringify({ ok: true, sent: 0 }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }

    const sa = JSON.parse(rawSa) as ServiceAccount;
    const accessToken = await getGoogleAccessToken(sa);
    const fcmUrl = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;

    let sent = 0;
    for (const row of tokens) {
      const fcmRes = await fetch(fcmUrl, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          message: {
            token: row.fcm_token,
            notification: {
              title: record.title,
              body: record.body,
            },
            data: {
              type: record.type || "SYSTEM",
              target_app_id: record.target_app_id ? String(record.target_app_id) : "",
            },
            android: {
              priority: "HIGH",
              notification: {
                channel_id: "buildgate_push_alerts",
              },
            },
          },
        }),
      });
      if (fcmRes.ok) {
        sent++;
      } else if (fcmRes.status === 404 || fcmRes.status === 400) {
        // Prune unregistered / expired FCM token
        await supabase.from("device_push_tokens").delete().eq("fcm_token", row.fcm_token);
      }
    }

    return new Response(JSON.stringify({ ok: true, sent }), {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ ok: false, error: String(err) }), {
      status: 500,
      headers: { "Content-Type": "application/json" },
    });
  }
});
