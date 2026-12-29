import { test } from "node:test";
import assert from "node:assert/strict";
import { renderLanding, summarizeFeed } from "../src/pages/landing.ts";

const rows = [
  { title: "Full", package_name: "a.full", active_testers_count: 16, target_testers: 16 },
  { title: "Live", package_name: "a.live", active_testers_count: 2, graduated_at: "2026-12-01" },
  { title: "<script>x", package_name: "a.b", active_testers_count: 4, target_testers: 12 },
];
test("summary skips full and graduated apps", () => {
  const d = summarizeFeed(rows);
  assert.deepEqual([d.inTesting, d.openSpots, d.onPlay], [2, 8, 1]);
  assert.deepEqual(d.recruiting.map((r) => r.packageName), ["a.b"]);
});
test("renders live data, escaped", () => {
  const h = renderLanding(summarizeFeed(rows), "https://buildgatehub.com");
  assert.ok(h.includes("&lt;script&gt;x") && h.includes('href="/app/a.b"') && h.includes("8 spots open"));
});
test("no data means no counts and no list", () => {
  const h = renderLanding(null, "https://buildgatehub.com");
  assert.doesNotMatch(h, /apps in testing now|Looking for testers right now/);
  assert.ok(h.includes("List your app"));
});
test("keeps sign-in forwarding and previews", () => {
  const h = renderLanding(null, "https://buildgatehub.com");
  assert.ok(h.includes("access_token=") && h.includes("'#/'") && h.includes('property="og:title"'));
});

test("finished tests are never shown as recruiting", () => {
  const d = summarizeFeed([
    { title: "Closed", package_name: "a.closed", active_testers_count: 1, testing_closed_at: "2026-12-20" },
    { title: "Seen on Play", package_name: "a.seen", active_testers_count: 1, live_on_play_at: "2026-12-20" },
  ]);
  assert.deepEqual(d, { inTesting: 0, openSpots: 0, onPlay: 1, recruiting: [] });
});
