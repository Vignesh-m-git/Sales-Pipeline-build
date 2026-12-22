import { deepStrictEqual, ok, strictEqual } from "node:assert";
import { createHandler } from "../auth-api/handler.ts";
import { type LocalBackend, localBackend } from "./local_backend.ts";

const EMAIL = "asha@example.com";
const PASSWORD = "Blue-Kite92-Rain";
const ANSWER = "ACE47";

const SQL_INJECTIONS = [
  "' OR '1'='1",
  "' OR 1=1 --",
  "'; drop table private.rate_limits; --",
  '" OR ""="',
  "asha@example.com' --",
  "1; select pg_sleep(10)",
  "\\'; truncate private.captcha_challenges; --",
];
const LINE_BREAKS = ["\r\nX-Injected: yes", "\nSet-Cookie: a=b", "\rX: y", "\u0000", "\u0085X: y"];

/** A fresh server with its own empty database. */
async function startServer() {
  const backend = await localBackend();
  const handler = createHandler(backend, () => ANSWER);

  async function send(path: string, body: unknown, headers: HeadersInit = {}, address = "203.0.113.7") {
    const response = await handler(
      new Request(`https://project.example/auth-api/${path}`, {
        method: "POST",
        headers: { "Content-Type": "application/json", "cf-connecting-ip": address, ...headers },
        body: typeof body === "string" ? body : JSON.stringify(body),
      }),
    );
    const text = await response.text();
    return { status: response.status, headers: response.headers, body: text ? JSON.parse(text) : null };
  }

  /** Fills in a freshly solved captcha unless the test brings its own. */
  async function submit(path: string, fields: Record<string, unknown>, address?: string) {
    const captcha = await send("captcha", {}, {}, address);
    return send(path, { captchaId: captcha.body.id, captchaAnswer: ANSWER, ...fields }, {}, address);
  }

  return { backend, handler, send, submit };
}

function serverTest(name: string, run: (server: Awaited<ReturnType<typeof startServer>>) => Promise<void>) {
  Deno.test(name, async () => {
    const server = await startServer();
    try {
      await run(server);
    } finally {
      await server.backend.database.close();
    }
  });
}

async function countRows(backend: LocalBackend, table: string): Promise<number> {
  const { rows } = await backend.database.query<{ count: number }>(`select count(*)::int as count from ${table}`);
  return rows[0].count;
}

serverTest("an account can be created, used, refreshed and signed out", async ({ send, submit }) => {
  const created = await submit("signup", { email: " Asha@Example.com ", password: PASSWORD });
  strictEqual(created.status, 201);
  strictEqual(created.body.user.email, EMAIL);

  const signedIn = await submit("login", { email: EMAIL, password: PASSWORD });
  strictEqual(signedIn.status, 200);
  ok(signedIn.body.accessToken && signedIn.body.refreshToken && signedIn.body.expiresAt);

  const refreshed = await send("refresh", { refreshToken: signedIn.body.refreshToken });
  strictEqual(refreshed.status, 200);

  const signedOut = await send("logout", {}, { Authorization: `Bearer ${refreshed.body.accessToken}` });
  strictEqual(signedOut.status, 204);
  const afterwards = await send("refresh", { refreshToken: refreshed.body.refreshToken });
  strictEqual(afterwards.status, 401);
  strictEqual(afterwards.body.error.code, "session_expired");
});

serverTest("the captcha is a PNG and its answer is never sent or stored", async ({ backend, send }) => {
  const captcha = await send("captcha", {});
  strictEqual(captcha.status, 200);
  ok(captcha.body.image.startsWith("iVBORw0KGgo"), "a PNG file signature");
  ok(!JSON.stringify(captcha.body).includes(ANSWER));
  const { rows } = await backend.database.query("select * from private.captcha_challenges");
  strictEqual(rows.length, 1);
  ok(!JSON.stringify(rows).includes(ANSWER));
});

serverTest("a captcha works once, whether the answer was right or wrong", async ({ send, submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  const login = (captchaId: string, captchaAnswer: string) =>
    send("login", { email: EMAIL, password: PASSWORD, captchaId, captchaAnswer });

  const wrong = (await send("captcha", {})).body.id;
  strictEqual((await login(wrong, "XXXXX")).body.error.code, "captcha_failed");
  strictEqual((await login(wrong, ANSWER)).body.error.code, "captcha_failed");

  const right = (await send("captcha", {})).body.id;
  strictEqual((await login(right, ANSWER.toLowerCase())).status, 200, "capital letters don't matter");
  strictEqual((await login(right, ANSWER)).body.error.code, "captcha_failed");
});

serverTest("a captcha can't be skipped, made up or used after it expires", async ({ backend, send, submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  const credentials = { email: EMAIL, password: PASSWORD };

  strictEqual((await send("login", credentials)).body.error.fields.captcha, "required");
  strictEqual((await submit("login", { ...credentials, captchaAnswer: "" })).body.error.fields.captcha, "required");
  strictEqual((await submit("login", { ...credentials, captchaId: null })).body.error.fields.captcha, "required");
  strictEqual(
    (await submit("login", { ...credentials, captchaId: crypto.randomUUID() })).body.error.code,
    "captcha_failed",
  );

  const { id } = (await send("captcha", {})).body;
  await backend.database.exec("update private.captcha_challenges set expires_at = now() - interval '1 second'");
  const late = await send("login", { ...credentials, captchaId: id, captchaAnswer: ANSWER });
  strictEqual(late.body.error.code, "captcha_failed");
});

serverTest("a weak password is refused by the server and no account is made", async ({ backend, submit }) => {
  const weak = await submit("signup", { email: EMAIL, password: "password123" });
  strictEqual(weak.status, 400);
  deepStrictEqual(weak.body.error.fields.password, ["length", "letters", "symbol", "guessable"]);
  strictEqual(backend.accounts.size, 0);
});

serverTest("an email can be registered only once", async ({ submit }) => {
  strictEqual((await submit("signup", { email: EMAIL, password: PASSWORD })).status, 201);
  const again = await submit("signup", { email: EMAIL.toUpperCase(), password: PASSWORD });
  strictEqual(again.status, 409);
  strictEqual(again.body.error.code, "email_taken");
});

serverTest("a wrong password and an unknown email get the same answer", async ({ submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  const wrongPassword = await submit("login", { email: EMAIL, password: "Not-The-One-77" });
  const unknownEmail = await submit("login", { email: "nobody@example.com", password: PASSWORD });
  strictEqual(wrongPassword.status, 401);
  strictEqual(unknownEmail.status, 401);
  deepStrictEqual(wrongPassword.body, unknownEmail.body);
});

serverTest("five wrong passwords pause that account only", async ({ backend, submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  await submit("signup", { email: "ravi@example.com", password: PASSWORD });
  for (let attempt = 1; attempt <= 5; attempt++) {
    const wrong = await submit("login", { email: EMAIL, password: "Not-The-One-77" });
    strictEqual(wrong.status, 401, `attempt ${attempt}`);
  }
  const paused = await submit("login", { email: EMAIL, password: PASSWORD });
  strictEqual(paused.status, 429, "even the right password has to wait");
  ok(paused.body.error.retryAfterSeconds > 0 && paused.body.error.retryAfterSeconds <= 900);
  strictEqual((await submit("login", { email: EMAIL, password: PASSWORD }, "198.51.100.9")).status, 429);
  strictEqual((await submit("login", { email: "ravi@example.com", password: PASSWORD })).status, 200);

  await backend.database.exec("update private.rate_limits set resets_at = now() - interval '1 second'");
  strictEqual((await submit("login", { email: EMAIL, password: PASSWORD })).status, 200, "the pause ends");
});

serverTest("a successful sign-in resets the wrong-password count", async ({ submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  for (let round = 0; round < 3; round++) {
    for (let i = 0; i < 4; i++) await submit("login", { email: EMAIL, password: "Not-The-One-77" });
    strictEqual((await submit("login", { email: EMAIL, password: PASSWORD })).status, 200, `round ${round}`);
  }
});

serverTest("wrong captchas alone can't pause someone's account", async ({ submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  for (let i = 0; i < 10; i++) {
    await submit("login", { email: EMAIL, password: "guess", captchaAnswer: "XXXXX" });
  }
  strictEqual((await submit("login", { email: EMAIL, password: PASSWORD })).status, 200);
});

serverTest("one network address can't try endlessly", async ({ send, submit }) => {
  const login = { email: EMAIL, password: PASSWORD, captchaId: crypto.randomUUID(), captchaAnswer: "XXXXX" };
  for (let i = 0; i < 60; i++) strictEqual((await send("login", login)).status, 400);
  strictEqual((await send("login", login)).status, 429);
  // Pretending to be elsewhere doesn't help, because only the gateway's own header counts.
  strictEqual((await send("login", login, { "X-Forwarded-For": "192.0.2.55" })).status, 429);
  strictEqual((await submit("login", login, "198.51.100.9")).status, 400, "other addresses are unaffected");
});

serverTest("IPv6 addresses in one block share a limit, however they are written", async ({ backend, send }) => {
  const oneBlock = ["2001:db8::1", "2001:db8::a:b:c:d", "2001:db8:0:0:1:2:3:4", "2001:db8:0:0:ffff::"];
  for (const address of oneBlock) await send("captcha", {}, {}, address);
  strictEqual(await countRows(backend, "private.rate_limits"), 1);
  const otherBlocks = ["2001:db8:0:1::1", "2409:4072:6e8a:b1f0:1c2d::9", "::1", "64:ff9b::c000:201"];
  for (const address of otherBlocks) await send("captcha", {}, {}, address);
  strictEqual(await countRows(backend, "private.rate_limits"), 5);
});

serverTest("SQL injection text is treated as plain text in every field", async ({ backend, send, submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  for (const attack of SQL_INJECTIONS) {
    for (const path of ["login", "signup"]) {
      strictEqual((await submit(path, { email: attack, password: PASSWORD })).status, 400, attack);
      strictEqual((await submit(path, { email: EMAIL, password: PASSWORD, captchaId: attack })).status, 400, attack);
      strictEqual(
        (await submit(path, { email: EMAIL, password: PASSWORD, captchaAnswer: attack })).status,
        400,
        attack,
      );
    }
    strictEqual((await submit("login", { email: EMAIL, password: attack })).status, 401, attack);
    strictEqual((await send("refresh", { refreshToken: attack })).status, 401, attack);
    strictEqual((await submit("login", { email: EMAIL, password: PASSWORD })).status, 200, "sign-in still works");
  }
  // Straight at the database functions, past every check above.
  for (const attack of SQL_INJECTIONS) {
    strictEqual(await backend.rpc("auth_rate_limit_hit", { p_bucket: attack, p_max_hits: 1, p_window_seconds: 60 }), 0);
    const guard = await backend.rpc("auth_guard_check", {
      p_ip_bucket: attack,
      p_ip_max: 100,
      p_captcha_id: crypto.randomUUID(),
      p_captcha_answer: attack,
      p_account_bucket: attack,
      p_account_max: 5,
      p_window_seconds: 60,
    });
    deepStrictEqual(guard, { outcome: "captcha_failed" });
  }
  strictEqual(backend.accounts.size, 1);
  ok(await countRows(backend, "private.rate_limits") >= SQL_INJECTIONS.length, "the table is still there");
});

serverTest("line breaks can't inject headers through any field", async ({ handler, send, submit }) => {
  await submit("signup", { email: EMAIL, password: PASSWORD });
  const normal = [...(await send("refresh", { refreshToken: "x" })).headers.keys()];
  for (const injection of LINE_BREAKS) {
    const replies = [
      await submit("login", { email: EMAIL + injection, password: PASSWORD }),
      await submit("login", { email: injection + EMAIL, password: PASSWORD }),
      await submit("login", { email: EMAIL, password: PASSWORD + injection }),
      await submit("login", { email: EMAIL, password: PASSWORD, captchaAnswer: ANSWER + injection + "x" }),
      await submit("signup", { email: "new@example.com" + injection, password: PASSWORD }),
      await submit("signup", { email: "new@example.com", password: PASSWORD + injection }),
      await send("refresh", { refreshToken: "token" + injection }),
    ];
    for (const { status, headers } of replies) {
      ok(status === 400 || status === 401, `${JSON.stringify(injection)} gave ${status}`);
      deepStrictEqual([...headers.keys()], normal, "no header was added");
    }
  }
  const viaAddress = await handler(new Request("https://project.example/auth-api/x%0d%0aX-Injected:%20yes"));
  strictEqual(viaAddress.status, 404);
  deepStrictEqual([...viaAddress.headers.keys()], normal);
  await viaAddress.body?.cancel();
});

serverTest("signing out with an expired token says so instead of pretending", async ({ send }) => {
  const reply = await send("logout", {}, { Authorization: "Bearer expired.token.here" });
  strictEqual(reply.status, 401);
  strictEqual(reply.body.error.code, "session_expired");
});

serverTest("a malformed sign-out token is never passed on", async ({ backend, send }) => {
  let passedOn = 0;
  backend.signOut = () => Promise.resolve(++passedOn > 0);
  for (const value of ["", "Bearer", "Bearer a.b", "Basic a.b.c", "Bearer a.b.c d", "Bearer a.b.c, Bearer d.e.f"]) {
    strictEqual((await send("logout", {}, { Authorization: value })).status, 401, value);
  }
  strictEqual(passedOn, 0);
});

serverTest("public keys can't call the database functions or read the tables", async ({ backend }) => {
  for (const role of ["anon", "authenticated"]) {
    for (
      const query of [
        "select public.auth_rate_limit_hit('x', 1, 1)",
        "select public.auth_rate_limit_clear('x')",
        "select public.auth_captcha_create('ACE47', 300, 'x', 1, 1)",
        "select public.auth_guard_check('x', 1, gen_random_uuid(), 'x', null, 0, 1)",
        "select * from private.captcha_challenges",
        "select * from private.rate_limits",
      ]
    ) {
      const problem = await backend.database.transaction(async (transaction) => {
        await transaction.exec(`set local role ${role}`);
        await transaction.query(query);
      }).then(() => "allowed", (error) => error.message);
      ok(problem.includes("permission denied"), `${role}: ${query}: ${problem}`);
    }
  }
});

serverTest("malformed requests are refused", async ({ handler, send }) => {
  strictEqual((await send("login", "{not json")).status, 400);
  strictEqual((await send("login", "[]")).status, 400);
  strictEqual((await send("login", "null")).status, 400);
  strictEqual((await send("login", { email: { $ne: null }, password: ["x"] })).status, 400);
  strictEqual((await send("login", { email: EMAIL, password: "x".repeat(5000) })).status, 413);
  strictEqual((await send("login", "{}", { "Content-Type": "text/plain" })).status, 415);
  strictEqual((await send("nothing-here", {})).status, 404);
  strictEqual((await send("constructor", {})).status, 404);
  strictEqual((await handler(new Request("https://project.example/auth-api/login"))).status, 405);
});

serverTest("an internal failure tells the caller nothing about its cause", async ({ backend, submit }) => {
  const realLog = console.error;
  console.error = () => {};
  try {
    backend.signIn = () => Promise.reject(new Error("secret detail from the database"));
    const failed = await submit("login", { email: EMAIL, password: PASSWORD });
    strictEqual(failed.status, 500);
    strictEqual(failed.body.error.code, "server_error");
    ok(!JSON.stringify(failed.body).includes("secret detail"));
  } finally {
    console.error = realLog;
  }
});
