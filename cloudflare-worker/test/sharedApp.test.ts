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
