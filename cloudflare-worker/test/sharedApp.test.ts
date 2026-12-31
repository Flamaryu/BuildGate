import { test } from "node:test";
import assert from "node:assert/strict";
import { renderSharedApp, renderAppFallback, safeDecode } from "../src/pages/sharedApp.ts";

const app = { id: 1, title: `A "quoted" <b>`, package_name: "a.b", google_group_url: "https://g.co/x", play_store_opt_in_url: "https://p.co/y", target_testers: 16, active_testers_count: 4, target_days: 16 };
test("keeps every action and preview, escaped", () => {
  const h = renderSharedApp(app, "a.b", "https://buildgatehub.com");
  for (const s of ["buildgate://app/a.b", "https://g.co/x", "https://p.co/y", "/hub#/app/a.b", 'property="og:image"', 'name="twitter:card"', "12 of 16"]) assert.ok(h.includes(s), s);
  assert.ok(!h.includes("<b>"));
});
test("full test says so", () => {
  assert.ok(renderSharedApp({ ...app, active_testers_count: 16 }, "a.b", "https://buildgatehub.com").includes("This test is full"));
});
test("malformed address does not throw", () => assert.equal(safeDecode("%E0%A4%A"), "%E0%A4%A"));
test("fallback escapes the package name", () => assert.ok(!renderAppFallback("<img>", "https://buildgatehub.com").includes("<img>")));

test("a live app sends people to Google Play instead of a finished test", () => {
  for (const live of [{ graduated_at: "2026-12-13" }, { live_on_play_at: "2026-12-13" }]) {
    const h = renderSharedApp({ ...app, ...live, cohort_started_at: "2026-11-01", cohort_ends_at: "2026-11-17" }, "a.b", "https://buildgatehub.com");
    assert.ok(h.includes("Now on Google Play") && h.includes("https://play.google.com/store/apps/details?id=a.b"));
    assert.doesNotMatch(h, /spots open|The test is running|https:\/\/g\.co\/x/);
  }
});
test("a closed test can no longer be joined", () => {
  const h = renderSharedApp({ ...app, testing_closed_at: "2026-12-13" }, "a.b", "https://buildgatehub.com");
  assert.ok(h.includes("Testing has finished"));
  assert.doesNotMatch(h, /spots open|https:\/\/g\.co\/x|Still gathering/);
});
test("a passed end date is not described as still running", () => {
  const h = renderSharedApp({ ...app, cohort_started_at: "2020-01-01", cohort_ends_at: "2020-01-15" }, "a.b", "https://buildgatehub.com");
  assert.doesNotMatch(h, /The test is running/);
});
test("the safe day is the first full day after the end, where the visitor is", () => {
  const running = { ...app, cohort_started_at: "2098-12-03T19:19:41Z", cohort_ends_at: "2098-12-17T19:19:41Z" };
  const until = (zone?: string) => renderSharedApp(running, "a.b", "https://buildgatehub.com", zone).match(/installed until ([^.]+)\./)?.[1];
  assert.equal(until("America/New_York"), "December 18, 2098");
  assert.equal(until("Asia/Tokyo"), "December 19, 2098");
  assert.equal(until(), "December 18, 2098");
  assert.equal(until("Not/AZone"), "December 18, 2098");
});
