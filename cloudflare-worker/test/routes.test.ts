import { afterEach, test } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.ts";

const realFetch = globalThis.fetch;
afterEach(() => { globalThis.fetch = realFetch; });

const env = { SUPABASE_URL: "https://db.test", SUPABASE_PUBLISHABLE_KEY: "k", PUBLIC_ORIGIN: "https://buildgatehub.com" } as any;
const get = (path: string) => worker.fetch(new Request(`https://buildgatehub.com${path}`), env);
const databaseAnswers = (status: number, body: unknown) => {
  globalThis.fetch = async () => new Response(JSON.stringify(body), { status });
};

test("landing works without counts when the database is down", async () => {
  databaseAnswers(500, {});
  const res = await get("/");
  assert.equal(res.status, 200);
  assert.doesNotMatch(await res.text(), /in testing now/);
});
test("sign-in returns go to the hub with their code", async () => {
  const res = await get("/?code=abc");
  assert.equal(res.status, 302);
  assert.equal(res.headers.get("Location"), "https://buildgatehub.com/hub?code=abc");
});
test("a broken app link shows the fallback page", async () => {
  databaseAnswers(200, []);
  const res = await get("/app/%E0%A4%A");
  assert.equal(res.status, 200);
  assert.match(await res.text(), /Open in BuildGate/);
});
test("both privacy addresses work", async () => {
  for (const path of ["/privacy", "/privacy-policy"]) assert.match(await (await get(path)).text(), /id="account-deletion"/);
});
