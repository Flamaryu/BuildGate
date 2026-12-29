/** The ways a test can end. The same rules as `isLive` and `isTestOver` in the app's `AppListing`. */
export interface TestEnd {
  /** Its developer marked it live. */
  graduated_at?: string | null;
  /** The daily check found it on Google Play. */
  live_on_play_at?: string | null;
  /** Its developer closed testing. */
  testing_closed_at?: string | null;
}

export function isLive(app: TestEnd): boolean {
  return Boolean(app.graduated_at || app.live_on_play_at);
}

export function isTestOver(app: TestEnd): boolean {
  return isLive(app) || Boolean(app.testing_closed_at);
}
