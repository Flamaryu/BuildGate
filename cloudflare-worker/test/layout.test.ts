import { test } from "node:test";
import assert from "node:assert/strict";
import { renderPage, htmlResponse } from "../src/pages/layout.ts";

test("escapes title and description", () => {
  const h = renderPage({ title: `<b>"x"`, description: `"><script>`, body: "" });
  assert.ok(h.includes("<title>&lt;b&gt;&quot;x&quot;</title>"));
  assert.ok(!h.includes("<script>"));
});
test("uses only our own fonts and none of the old look", () => {
  const h = renderPage({ title: "t", body: "" });
  assert.ok(h.includes("barlow_regular.ttf"));
  assert.doesNotMatch(h, /googleapis|6366f1|0b1120|gradient/);
});
test("header and footer link home, hub and privacy", () => {
  const h = renderPage({ title: "t", body: "" });
  for (const l of ['href="/"', 'href="/hub"', 'href="/privacy"']) assert.ok(h.includes(l));
});
test("htmlResponse sets type and cache", () => {
  const r = htmlResponse("x", 60);
  assert.equal(r.headers.get("Cache-Control"), "public, max-age=60");
  assert.match(r.headers.get("Content-Type")!, /text\/html/);
});
