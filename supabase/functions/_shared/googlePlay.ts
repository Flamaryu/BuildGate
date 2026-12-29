// Asks Google Play whether an app is publicly released. Used when a developer marks an app
// live and by the daily check, so both always agree.

export async function verifyLiveOnGooglePlay(packageName: string): Promise<{
  verified: boolean;
  httpStatus: number;
  playTitle?: string;
  /** The page is titled as a store listing, so it is not a consent or error page. */
  isStorePage?: boolean;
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
      ">Pre-register<",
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
      isStorePage: /Apps on Google Play/i.test(ogTitleMatch?.[1] ?? ""),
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
