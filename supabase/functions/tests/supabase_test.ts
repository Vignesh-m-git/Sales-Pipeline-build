import { ok, rejects, strictEqual } from "node:assert";
import { supabaseBackend, UpstreamBusyError } from "../auth-api/supabase.ts";

/** Runs `test` against a stand-in for Supabase that gives one fixed reply and records the request. */
function withReply(status: number, body: unknown, test: (requests: Request[]) => Promise<void>) {
  return async () => {
    const realFetch = globalThis.fetch;
    const requests: Request[] = [];
    globalThis.fetch = (input, init) => {
      requests.push(new Request(input, init));
      return Promise.resolve(new Response(body === null ? null : JSON.stringify(body), { status }));
    };
    try {
      await test(requests);
    } finally {
      globalThis.fetch = realFetch;
    }
  };
}

const backend = supabaseBackend("https://project.example", "public-key", "secret-key");

for (
  const { code, result } of [
    { code: "invalid_credentials", result: null },
    { code: "user_banned", result: null },
    { code: "email_not_confirmed", result: "unconfirmed" },
  ]
) {
  Deno.test(
    `sign-in: Supabase's ${code} becomes ${result}`,
    withReply(400, { error_code: code }, async () => {
      strictEqual(await backend.signIn("asha@example.com", "x"), result);
    }),
  );
}

for (
  const { code, result } of [
    { code: "email_exists", result: "email_taken" },
    { code: "weak_password", result: "weak_password" },
  ]
) {
  Deno.test(
    `sign-up: Supabase's ${code} becomes ${result}`,
    withReply(422, { error_code: code }, async () => {
      strictEqual(await backend.createUser("asha@example.com", "x"), result);
    }),
  );
}

Deno.test(
  "sign-out: an expired token is reported",
  withReply(403, { error_code: "bad_jwt" }, async () => strictEqual(await backend.signOut("a.b.c"), false)),
);

Deno.test(
  "sign-out: a session that had already ended counts as done",
  withReply(403, { error_code: "session_not_found" }, async () => strictEqual(await backend.signOut("a.b.c"), true)),
);

Deno.test(
  "Supabase's own rate limit is told apart from other failures",
  withReply(429, {}, async () => {
    await rejects(backend.signIn("asha@example.com", "x"), UpstreamBusyError);
  }),
);

Deno.test(
  "the secret key is used for the database and new accounts only",
  withReply(500, {}, async (requests) => {
    await rejects(backend.rpc("auth_rate_limit_clear", {}));
    await rejects(backend.createUser("asha@example.com", "x"));
    await rejects(backend.signIn("asha@example.com", "x"));
    await rejects(backend.refresh("x"));
    await rejects(backend.signOut("a.b.c"));
    const keys = requests.map((request) => request.headers.get("apikey"));
    strictEqual(keys.join(), "secret-key,secret-key,public-key,public-key,public-key");
    ok(requests.every((request) => request.url.startsWith("https://project.example/")));
  }),
);
