// The app's only door to sign-in. Every request is checked here, on the server,
// before Supabase Auth sees it. The app holds no Supabase key, so it cannot go
// around this function.

import { CAPTCHA_LENGTH, drawCaptcha, newCaptchaAnswer } from "./captcha.ts";
import { type Backend, type GuardResult, type Session, UpstreamBusyError } from "./supabase.ts";
import { brokenPasswordRules, hasControlCharacters, normaliseEmail, passwordFitsBcrypt } from "./validation.ts";

const MAX_BODY_BYTES = 4096;
const CAPTCHA_LIFETIME_SECONDS = 5 * 60;

const WINDOW_SECONDS = 15 * 60;
const MAX_PER_WINDOW = {
  captchasPerAddress: 100,
  signInsPerAddress: 60,
  signUpsPerAddress: 20,
  refreshesPerAddress: 120,
  /** Wrong passwords before an account is paused. A successful sign-in resets the count. */
  signInsPerAccount: 5,
};

const UUID = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
const CAPTCHA_ANSWER = new RegExp(`^[A-Za-z0-9]{${CAPTCHA_LENGTH}}$`);
const REFRESH_TOKEN = /^[A-Za-z0-9_-]{1,512}$/;
const BEARER_TOKEN = /^Bearer ([A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)$/;

// Fixed values only. Nothing a caller sends is ever copied into a response
// header, so there is nothing to inject into.
const RESPONSE_HEADERS = {
  "Content-Type": "application/json; charset=utf-8",
  "Cache-Control": "no-store",
  "Content-Security-Policy": "default-src 'none'; frame-ancestors 'none'",
  "Referrer-Policy": "no-referrer",
  "X-Content-Type-Options": "nosniff",
};

type Fields = Record<string, string | string[]>;

/** A refusal the caller should see. Anything else that goes wrong becomes a plain server_error. */
class Refusal extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly details: { fields?: Fields; retryAfterSeconds?: number } = {},
  ) {
    super(message);
  }
}

export function createHandler(
  backend: Backend,
  newAnswer: () => string = newCaptchaAnswer,
): (request: Request) => Promise<Response> {
  const routes: Record<string, (request: Request) => Promise<Response>> = {
    async captcha(request) {
      const answer = newAnswer();
      const result = await backend.rpc("auth_captcha_create", {
        p_answer: answer,
        p_ttl_seconds: CAPTCHA_LIFETIME_SECONDS,
        p_ip_bucket: await bucket("captcha:address", addressOf(request)),
        p_ip_max: MAX_PER_WINDOW.captchasPerAddress,
        p_window_seconds: WINDOW_SECONDS,
      }) as GuardResult & { id: string };
      stopUnlessOk(result);
      return reply(200, {
        id: result.id,
        image: toBase64(await drawCaptcha(answer)),
        expiresInSeconds: CAPTCHA_LIFETIME_SECONDS,
      });
    },

    async signup(request) {
      const body = await readJson(request);
      const fields: Fields = {};
      const email = checkEmail(body, fields);
      const captcha = checkCaptcha(body, fields);
      const password = checkText(body.password);
      if (password === null) {
        fields.password = "required";
      } else {
        const broken = brokenPasswordRules(password, email ?? "");
        if (broken.length > 0) fields.password = broken;
      }
      if (!email || !password || !captcha || Object.keys(fields).length > 0) throw invalid(fields);

      stopUnlessOk(
        await backend.rpc("auth_guard_check", {
          p_ip_bucket: await bucket("signup:address", addressOf(request)),
          p_ip_max: MAX_PER_WINDOW.signUpsPerAddress,
          p_captcha_id: captcha.id,
          p_captcha_answer: captcha.answer,
          p_account_bucket: null,
          p_account_max: 0,
          p_window_seconds: WINDOW_SECONDS,
        }) as GuardResult,
      );
      const outcome = await backend.createUser(email, password);
      if (outcome === "weak_password") throw invalid({ password: ["guessable"] });
      if (outcome === "email_taken") {
        throw new Refusal(409, "email_taken", "An account with this email already exists.");
      }
      const session = await backend.signIn(email, password);
      if (!session || session === "unconfirmed") throw new Error("A new account could not sign in");
      return reply(201, session);
    },

    async login(request) {
      const body = await readJson(request);
      const fields: Fields = {};
      const email = checkEmail(body, fields);
      const captcha = checkCaptcha(body, fields);
      const password = checkText(body.password);
      if (password === null) fields.password = "required";
      if (!email || !password || !captcha) throw invalid(fields);

      const accountBucket = await bucket("login:account", email);
      stopUnlessOk(
        await backend.rpc("auth_guard_check", {
          p_ip_bucket: await bucket("login:address", addressOf(request)),
          p_ip_max: MAX_PER_WINDOW.signInsPerAddress,
          p_captcha_id: captcha.id,
          p_captcha_answer: captcha.answer,
          p_account_bucket: accountBucket,
          p_account_max: MAX_PER_WINDOW.signInsPerAccount,
          p_window_seconds: WINDOW_SECONDS,
        }) as GuardResult,
      );
      // The same answer for an unknown email and a wrong password, so the reply
      // doesn't reveal who has an account.
      const session = passwordFitsBcrypt(password) ? await backend.signIn(email, password) : null;
      if (!session) throw new Refusal(401, "invalid_credentials", "The email or password is incorrect.");
      if (session === "unconfirmed") {
        throw new Refusal(403, "email_not_confirmed", "This email address hasn't been confirmed yet.");
      }
      await backend.rpc("auth_rate_limit_clear", { p_bucket: accountBucket });
      return reply(200, session);
    },

    async refresh(request) {
      const { refreshToken } = await readJson(request);
      if (typeof refreshToken !== "string" || !REFRESH_TOKEN.test(refreshToken)) throw sessionExpired();
      const retryAfter = await backend.rpc("auth_rate_limit_hit", {
        p_bucket: await bucket("refresh:address", addressOf(request)),
        p_max_hits: MAX_PER_WINDOW.refreshesPerAddress,
        p_window_seconds: WINDOW_SECONDS,
      }) as number;
      if (retryAfter > 0) throw rateLimited(retryAfter);
      const session: Session | null = await backend.refresh(refreshToken);
      if (!session) throw sessionExpired();
      return reply(200, session);
    },

    async logout(request) {
      // Only a well-formed token is passed on, so this header can't smuggle anything upstream.
      const token = BEARER_TOKEN.exec(request.headers.get("authorization") ?? "")?.[1];
      if (!token || !await backend.signOut(token)) throw sessionExpired();
      return new Response(null, { status: 204, headers: RESPONSE_HEADERS });
    },
  };

  return async (request) => {
    try {
      const name = new URL(request.url).pathname.split("/").at(-1) ?? "";
      if (!Object.hasOwn(routes, name)) throw new Refusal(404, "not_found", "There is nothing at this address.");
      if (request.method !== "POST") throw new Refusal(405, "method_not_allowed", "Use POST.");
      return await routes[name](request);
    } catch (error) {
      if (error instanceof Refusal) {
        return reply(error.status, { error: { code: error.code, message: error.message, ...error.details } });
      }
      if (error instanceof UpstreamBusyError) {
        return reply(503, { error: { code: "busy", message: "The service is busy. Try again in a minute." } });
      }
      // The log gets the reason; the caller doesn't. Neither includes passwords or tokens.
      console.error(error);
      return reply(500, { error: { code: "server_error", message: "Something went wrong. Try again." } });
    }
  };
}

function reply(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: RESPONSE_HEADERS });
}

function invalid(fields: Fields): Refusal {
  return new Refusal(400, "validation_failed", "Check the highlighted fields.", { fields });
}

function sessionExpired(): Refusal {
  return new Refusal(401, "session_expired", "Your session has ended. Sign in again.");
}

function rateLimited(retryAfterSeconds: number): Refusal {
  return new Refusal(429, "rate_limited", "Too many attempts. Try again later.", { retryAfterSeconds });
}

function stopUnlessOk(result: GuardResult): void {
  if (result.outcome === "ok") return;
  if (result.outcome === "rate_limited") throw rateLimited(result.retry_after ?? WINDOW_SECONDS);
  throw new Refusal(400, "captcha_failed", "The characters didn't match the picture, or it expired.");
}

function checkText(value: unknown): string | null {
  return typeof value === "string" && value.length > 0 && !hasControlCharacters(value) ? value : null;
}

function checkEmail(body: Record<string, unknown>, fields: Fields): string | null {
  const email = typeof body.email === "string" ? normaliseEmail(body.email) : null;
  if (!email) fields.email = "invalid";
  return email;
}

function checkCaptcha(body: Record<string, unknown>, fields: Fields): { id: string; answer: string } | null {
  const { captchaId: id, captchaAnswer } = body;
  const answer = typeof captchaAnswer === "string" ? captchaAnswer.trim() : "";
  if (typeof id === "string" && UUID.test(id) && CAPTCHA_ANSWER.test(answer)) return { id, answer };
  fields.captcha = "required";
  return null;
}

async function readJson(request: Request): Promise<Record<string, unknown>> {
  const type = request.headers.get("content-type")?.split(";")[0].trim().toLowerCase();
  if (type !== "application/json") {
    throw new Refusal(415, "unsupported_media_type", "Send the request as application/json.");
  }
  const chunks: Uint8Array<ArrayBuffer>[] = [];
  let size = 0;
  for await (const chunk of request.body ?? []) {
    size += chunk.length;
    if (size > MAX_BODY_BYTES) throw new Refusal(413, "too_large", "The request is too large.");
    chunks.push(chunk);
  }
  let body: unknown;
  try {
    body = JSON.parse(await new Blob(chunks).text());
  } catch {
    body = null;
  }
  if (typeof body !== "object" || body === null || Array.isArray(body)) {
    throw new Refusal(400, "invalid_json", "The request isn't valid JSON.");
  }
  return body as Record<string, unknown>;
}

/**
 * The caller's network address. Supabase's gateway sets cf-connecting-ip itself
 * and refuses requests that try to supply one, unlike x-forwarded-for.
 */
function addressOf(request: Request): string {
  const address = request.headers.get("cf-connecting-ip") ?? "unknown";
  return address.includes(":") ? ipv6Block(address) : address;
}

/**
 * One phone or home holds a whole block of IPv6 addresses, which all share the
 * first four of their eight groups. Counting the block stops someone from
 * switching between their own addresses to get around the limits.
 */
function ipv6Block(address: string): string {
  const [start, end] = address.split("::").map((part) => part.split(":").filter(Boolean));
  const zeros = end ? Array(8 - start.length - end.length).fill("0") : [];
  return [...start, ...zeros, ...(end ?? [])].slice(0, 4).join(":");
}

/** Names an attempt counter. Hashed, so the table holds no readable emails or addresses. */
async function bucket(kind: string, value: string): Promise<string> {
  const hash = new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value)));
  return `${kind}:${Array.from(hash, (byte) => byte.toString(16).padStart(2, "0")).join("")}`;
}

function toBase64(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}
