import type { Env } from "./index.ts";

/**
 * `/dev/<handle>`: the shared link to a profile.
 *
 * This draws no layout of its own. It serves the web app, which opens the same profile page
 * people see inside BuildGate, and only adds the title, description and picture that chat apps
 * and search engines read. Change how a profile looks in the app's `pages/profile/sections`.
 */
interface ProfileLookup {
  found?: boolean;
  is_private?: boolean;
  profile?: {
    username: string;
    bio?: string | null;
    avatar_url?: string | null;
  };
}

/** Null when the lookup itself failed, so an outage is not reported as a missing developer. */
async function lookupProfile(env: Env, handle: string): Promise<ProfileLookup | null> {
  if (!env.SUPABASE_URL || !env.SUPABASE_PUBLISHABLE_KEY) return null;
  try {
    const res = await fetch(`${env.SUPABASE_URL}/rest/v1/rpc/get_public_developer_profile`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        apikey: env.SUPABASE_PUBLISHABLE_KEY,
        Authorization: `Bearer ${env.SUPABASE_PUBLISHABLE_KEY}`,
      },
      body: JSON.stringify({ p_handle_or_id: handle }),
    });
    return res.ok ? ((await res.json()) as ProfileLookup) : null;
  } catch {
    return null;
  }
}

function decodeHandle(raw: string): string {
  try {
    return decodeURIComponent(raw).trim().replace(/^@/, "");
  } catch {
    return raw;
  }
}

function escapeAttribute(raw: string): string {
  return raw.replace(/&/g, "&amp;").replace(/"/g, "&quot;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

export async function handleDeveloperProfilePage(env: Env, url: URL, rawHandle: string): Promise<Response> {
  const requested = decodeHandle(rawHandle);
  const lookup = await lookupProfile(env, requested);
  const profile = lookup?.found ? lookup.profile : undefined;
  const missing = lookup !== null && !profile;

  const handle = profile?.username ?? requested;
  const origin = (env.PUBLIC_ORIGIN || url.origin).replace(/\/$/, "");
  const path = `/dev/${encodeURIComponent(handle)}`;
  const title = !missing
    ? `${handle} on BuildGate`
    : lookup?.is_private
      ? "Private profile on BuildGate"
      : "Profile not found on BuildGate";
  const description = missing
    ? "Android closed testing and developer profiles."
    : profile?.bio?.trim() || `See the apps ${handle} builds and tests on BuildGate.`;
  const image = profile?.avatar_url?.trim() || `${origin}/favicon.svg`;

  const meta: Array<[attribute: string, name: string, content: string]> = [
    ["name", "description", description],
    ["property", "og:type", "profile"],
    ["property", "og:site_name", "BuildGate"],
    ["property", "og:title", title],
    ["property", "og:description", description],
    ["property", "og:url", origin + path],
    ["property", "og:image", image],
    ["name", "twitter:card", "summary"],
    ["name", "twitter:title", title],
    ["name", "twitter:description", description],
    ["name", "twitter:image", image],
  ];
  if (missing) meta.push(["name", "robots", "noindex"]);

  // The app picks its first page from the hash, so set it before the app's script runs.
  const route = JSON.stringify(`/hub#${path}`).replace(/</g, "\\u003c");
  const head = [
    ...meta.map(([attribute, name, content]) => `<meta ${attribute}="${name}" content="${escapeAttribute(content)}">`),
    `<link rel="canonical" href="${escapeAttribute(origin + path)}">`,
    `<script>history.replaceState(null, "", ${route});</script>`,
  ].join("\n");

  // A plain request: passing on the visitor's cache headers could return an empty 304.
  const shell = await env.ASSETS.fetch(new Request(new URL("/", url.origin).toString()));
  if (!shell.ok) return shell;

  const page = new HTMLRewriter()
    .on("title", { element: (el) => void el.setInnerContent(title) })
    .on("head", { element: (el) => void el.append(head, { html: true }) })
    .transform(shell);

  return new Response(page.body, {
    status: missing ? 404 : 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": `public, max-age=${missing || !lookup ? 30 : 60}`,
    },
  });
}
