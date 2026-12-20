// Supabase Edge Function: ai-qa-assistant (BG-011 + Play Production Packet v2)
// Powered by Gemini 3.5 Flash-Lite via Google Generative Language API.
// Supports two authenticated, rate-limited actions:
//   1. "polish_play_packet" — synthesizes real closed-test telemetry into 6 natural,
//      specific Google Play Console Production Access answers (<= 300 chars each).
//   2. "generate_missions"  — generates 3-5 concrete, testable Android QA missions
//      from an app's title, category, summary, and optional release notes.

import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const DAILY_LIMIT_PER_USER = 20;
const DAILY_TRANSLATE_LIMIT_PER_USER = 60;
const GEMINI_MODEL = "gemini-3.5-flash-lite";

async function sha256Hex(text: string): Promise<string> {
  const bytes = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function jsonResponse(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function fit300(raw: unknown): string {
  const clean = String(raw ?? "").replace(/\s+/g, " ").trim();
  if (clean.length <= 300) return clean;
  const sliced = clean.slice(0, 297);
  const lastSpace = sliced.lastIndexOf(" ");
  return (lastSpace > 220 ? sliced.slice(0, lastSpace) : sliced).replace(/[.,;:\s]+$/, "") + "...";
}

async function callGeminiJson(apiKey: string, systemPrompt: string, userPrompt: string): Promise<Record<string, unknown>> {
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${GEMINI_MODEL}:generateContent`;
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 20_000);

  try {
    const res = await fetch(url, {
      method: "POST",
      signal: controller.signal,
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": apiKey,
      },
      body: JSON.stringify({
        systemInstruction: {
          parts: [{ text: systemPrompt }],
        },
        contents: [
          {
            role: "user",
            parts: [{ text: userPrompt }],
          },
        ],
        generationConfig: {
          temperature: 0.4,
          responseMimeType: "application/json",
        },
      }),
    });

    const data = await res.json();
    if (!res.ok) {
      const msg = data?.error?.message ?? `Gemini API error (HTTP ${res.status})`;
      throw new Error(msg);
    }

    const text = data?.candidates?.[0]?.content?.parts?.[0]?.text;
    if (typeof text !== "string" || !text.trim()) {
      throw new Error("Empty response from Gemini");
    }
    return JSON.parse(text);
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
    return jsonResponse({ ok: false, error: "Please sign in to use AI features." }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const supabaseServiceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const geminiApiKey = Deno.env.get("GEMINI_API_KEY") ?? "";

  if (!supabaseUrl || !supabaseAnonKey || !supabaseServiceKey) {
    return jsonResponse({ ok: false, error: "Server configuration missing" }, 500);
  }
  if (!geminiApiKey) {
    return jsonResponse({ ok: false, error: "AI assistant is being configured — standard drafts still work!" }, 503);
  }

  let body: Record<string, unknown>;
  try {
    body = await req.json();
  } catch {
    return jsonResponse({ ok: false, error: "Invalid JSON payload" }, 400);
  }

  const action = String(body.action ?? "").trim();
  if (action !== "polish_play_packet" && action !== "generate_missions" && action !== "translate") {
    return jsonResponse({ ok: false, error: "Unsupported AI action" }, 400);
  }

  // 1. Authenticate caller
  const userClient = createClient(supabaseUrl, supabaseAnonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false },
  });
  const { data: userData, error: userErr } = await userClient.auth.getUser();
  if (userErr || !userData?.user?.id) {
    return jsonResponse({ ok: false, error: "Invalid or expired session" }, 401);
  }
  const userId = userData.user.id;

  // 2. Enforce daily per-user rate limit (translations have a higher separate cap, and cache hits are free!)
  const serviceClient = createClient(supabaseUrl, supabaseServiceKey, {
    auth: { persistSession: false },
  });
  const sinceIso = new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString();

  // Fast path: cached translation lookup (does not consume daily quota)
  if (action === "translate") {
    const rawText = String(body.text ?? "").trim().slice(0, 2000);
    const targetLang = String(body.target_lang ?? "en").trim().toLowerCase().slice(0, 10) || "en";
    if (!rawText) {
      return jsonResponse({ ok: false, error: "Text is required for translation." }, 400);
    }
    const sourceHash = await sha256Hex(rawText);
    const { data: cachedRow } = await serviceClient
      .from("translation_cache")
      .select("translated_text")
      .eq("source_hash", sourceHash)
      .eq("target_lang", targetLang)
      .maybeSingle();

    if (cachedRow?.translated_text) {
      return jsonResponse({
        ok: true,
        translated_text: cachedRow.translated_text,
        target_lang: targetLang,
        cached: true,
      });
    }

    const { count: usedTranslate } = await serviceClient
      .from("ai_usage_logs")
      .select("id", { count: "exact", head: true })
      .eq("user_id", userId)
      .eq("action", "translate")
      .gte("created_at", sinceIso);

    if ((usedTranslate ?? 0) >= DAILY_TRANSLATE_LIMIT_PER_USER) {
      return jsonResponse(
        { ok: false, error: `Daily translation limit reached (${DAILY_TRANSLATE_LIMIT_PER_USER}/day).` },
        429,
      );
    }

    try {
      const systemPrompt = [
        `You are a precise software-QA translator. Translate the user's text naturally into ISO language "${targetLang}".`,
        "Return a JSON object: { \"translated_text\": string }.",
        "Rules:",
        "- Preserve code snippets, package names (e.g. com.example.app), URLs, version numbers, and technical Android terms accurately.",
        "- If the text is already in the target language, return it cleanly as-is.",
        "- Do not add commentary or extra formatting.",
      ].join("\n");
      const parsed = await callGeminiJson(geminiApiKey, systemPrompt, rawText);
      const translated = String(parsed.translated_text ?? "").trim();
      if (!translated) {
        return jsonResponse({ ok: false, error: "Translation returned empty text." }, 502);
      }

      await serviceClient.from("translation_cache").upsert(
        {
          source_hash: sourceHash,
          target_lang: targetLang,
          translated_text: translated,
        },
        { onConflict: "source_hash,target_lang" },
      );

      const appIdNum = Number(body.app_id);
      await serviceClient.from("ai_usage_logs").insert({
        user_id: userId,
        app_id: Number.isFinite(appIdNum) && appIdNum > 0 ? appIdNum : null,
        action: "translate",
      });

      return jsonResponse({
        ok: true,
        translated_text: translated,
        target_lang: targetLang,
        cached: false,
      });
    } catch (err) {
      console.error("translate error:", err);
      const msg = err instanceof Error ? err.message : "Translation failed";
      return jsonResponse({ ok: false, error: msg }, 502);
    }
  }

  const { count: usedToday } = await serviceClient
    .from("ai_usage_logs")
    .select("id", { count: "exact", head: true })
    .eq("user_id", userId)
    .in("action", ["polish_play_packet", "generate_missions"])
    .gte("created_at", sinceIso);

  const usedCount = usedToday ?? 0;
  if (usedCount >= DAILY_LIMIT_PER_USER) {
    return jsonResponse(
      {
        ok: false,
        error: `Daily AI limit reached (${DAILY_LIMIT_PER_USER}/day). Your quota resets in 24 hours.`,
      },
      429,
    );
  }

  const appIdNum = Number(body.app_id);
  const safeAppId = Number.isFinite(appIdNum) && appIdNum > 0 ? appIdNum : null;

  try {
    if (action === "polish_play_packet") {
      const systemPrompt = [
        "You are an expert Android developer advisor writing Google Play Console Production Access questionnaire answers.",
        "Return a JSON object with exact keys: q1, q2, q3, q4, q5, q6.",
        "Rules:",
        "- Every answer MUST be plain text, concise, natural, human-sounding, and strictly 285 characters or fewer (hard max 300).",
        "- NEVER invent metrics, device models, or bug fixes not present in the input.",
        "- NEVER use awkward '(s)' pluralization like 'tester(s)' or 'bug(s)' — use proper English singular/plural.",
        "- NEVER mention zero counts awkwardly (e.g., don't say '0 UX friction notes, 0 feature ideas').",
        "- Write specifically about this app using its title, category, summary, real missions, real fixes, and device coverage.",
        "Questions:",
        "q1: How did you recruit testers for your closed test?",
        "q2: Describe the engagement you received from testers during your closed test.",
        "q3: Provide a summary of the feedback that you received from testers.",
        "q4: Who is the intended audience of your app?",
        "q5: What changes did you make to your app based on what you learned during your closed test?",
        "q6: How did you decide that your app is ready for production?",
      ].join("\n");

      const userPrompt = `Campaign data JSON:\n${JSON.stringify(body.context ?? {}, null, 2)}`;
      const parsed = await callGeminiJson(geminiApiKey, systemPrompt, userPrompt);

      await serviceClient.from("ai_usage_logs").insert({
        user_id: userId,
        app_id: safeAppId,
        action,
      });

      return jsonResponse({
        ok: true,
        remaining_today: Math.max(0, DAILY_LIMIT_PER_USER - usedCount - 1),
        answers: {
          q1: fit300(parsed.q1),
          q2: fit300(parsed.q2),
          q3: fit300(parsed.q3),
          q4: fit300(parsed.q4),
          q5: fit300(parsed.q5),
          q6: fit300(parsed.q6),
        },
      });
    } else {
      // action === "generate_missions"
      const desiredCount = Math.min(5, Math.max(1, Number(body.count ?? 4) || 4));
      const systemPrompt = [
        "You are a senior Android QA engineer creating focused, actionable closed-testing missions for indie Android testers.",
        "Return a JSON object: { \"missions\": [ { \"title\": string, \"instructions\": string, \"is_required\": boolean } ] }.",
        `Generate exactly ${desiredCount} distinct, concrete QA missions.`,
        "Rules:",
        "- Each title: <= 65 chars, clear action verb (e.g., 'Test cold-start onboarding & permissions').",
        "- Each instructions: 1-2 short, concrete sentences telling the tester what to tap/try and what to verify (<= 220 chars).",
        "- Mark the 1-2 most critical core-flow missions as is_required: true, and the rest as is_required: false.",
        "- Do NOT duplicate any existing_mission_titles provided.",
        "- Tailor missions to the app's actual category, summary, and release_notes.",
      ].join("\n");

      const userPrompt = `App context JSON:\n${JSON.stringify({
        app_title: body.app_title ?? "",
        category: body.category ?? "Android",
        short_summary: body.short_summary ?? "",
        build_version: body.build_version ?? "v1.0.0",
        release_notes: body.release_notes ?? "",
        existing_mission_titles: Array.isArray(body.existing_mission_titles) ? body.existing_mission_titles : [],
      }, null, 2)}`;

      const parsed = await callGeminiJson(geminiApiKey, systemPrompt, userPrompt);
      const rawMissions = Array.isArray(parsed.missions) ? parsed.missions : [];
      const missions = rawMissions
        .map((m: Record<string, unknown>) => ({
          title: String(m?.title ?? "").replace(/\s+/g, " ").trim().slice(0, 80),
          instructions: String(m?.instructions ?? "").replace(/\s+/g, " ").trim().slice(0, 260),
          is_required: Boolean(m?.is_required),
        }))
        .filter((m: { title: string; instructions: string }) => m.title.length >= 4 && m.instructions.length >= 8)
        .slice(0, desiredCount);

      if (missions.length === 0) {
        return jsonResponse({ ok: false, error: "AI returned no usable missions. Try adding a bit more detail." }, 502);
      }

      await serviceClient.from("ai_usage_logs").insert({
        user_id: userId,
        app_id: safeAppId,
        action,
      });

      return jsonResponse({
        ok: true,
        remaining_today: Math.max(0, DAILY_LIMIT_PER_USER - usedCount - 1),
        missions,
      });
    }
  } catch (err) {
    console.error("ai-qa-assistant error:", err);
    const msg = err instanceof Error ? err.message : "AI generation failed";
    return jsonResponse({ ok: false, error: msg }, 502);
  }
});
