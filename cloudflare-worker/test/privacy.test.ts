import { test } from "node:test";
import assert from "node:assert/strict";
import { renderPrivacy } from "../src/pages/privacy.ts";

test("keeps the deletion link and every section", () => {
  const h = renderPrivacy();
  assert.ok(h.includes('id="account-deletion"'));
  for (const s of ["Who We Are", "Information We Collect", "Android Sensitive Permissions", "Data Deletion", "Security &amp; Infrastructure", "Contact Us"]) assert.ok(h.includes(s));
});
test("covers crash reports, push token and session capture", () => {
  const h = renderPrivacy();
  for (const s of ["Firebase Crashlytics", "Firebase Cloud Messaging", "until the session ends"]) assert.ok(h.includes(s));
});

test("deletion steps use the names shown in the app", () => {
  const h = renderPrivacy();
  assert.doesNotMatch(h, /Danger Zone|Continue to Final Confirmation|Permanently Delete Account/);
  assert.ok(h.includes("<strong>Delete account</strong>"));
});
test("says which text goes to Google Gemini", () => assert.ok(renderPrivacy().includes("Google Gemini")));
