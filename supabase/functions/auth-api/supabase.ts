// Everything the auth-api function asks of Supabase: the database functions from
// the auth_guard migration, and Supabase Auth.
//
// No SQL is built here. Values travel as JSON and Supabase binds them as typed
// parameters, so text such as ' OR 1=1 -- can only ever be compared, never run.

export interface Session {
  accessToken: string;
  refreshToken: string;
  /** Seconds since 1970, when the access token stops working. */
  expiresAt: number;
  user: { id: string; email: string };
}

export interface GuardResult {
  outcome: "ok" | "captcha_failed" | "rate_limited";
  /** Seconds to wait, set when the outcome is rate_limited. */
  retry_after?: number;
}

/** What the request handler needs from Supabase. Tests supply a local version. */
export interface Backend {
  /** Calls a database function with named arguments. */
  rpc(name: string, args: Record<string, unknown>): Promise<unknown>;
  /** Creates a ready-to-use account. */
  createUser(email: string, password: string): Promise<"created" | "email_taken" | "weak_password">;
  /** Returns null when the email or password is wrong, or the account is banned. */
  signIn(email: string, password: string): Promise<Session | "unconfirmed" | null>;
  /** Returns null when the session has ended. */
  refresh(refreshToken: string): Promise<Session | null>;
  /** Ends the session on the server. Returns false when the token has expired and can't do that. */
  signOut(accessToken: string): Promise<boolean>;
}

/** Supabase Auth itself refused because too many requests arrived at once. */
export class UpstreamBusyError extends Error {}

export function supabaseBackend(url: string, publishableKey: string, secretKey: string): Backend {
  async function post(path: string, apiKey: string, body?: unknown, accessToken?: string): Promise<Response> {
    const headers: Record<string, string> = { apikey: apiKey, "Content-Type": "application/json" };
    if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
    const response = await fetch(url + path, {
      method: "POST",
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (response.status === 429) throw new UpstreamBusyError(`${path} returned 429`);
    return response;
  }

  async function errorCode(response: Response): Promise<string | undefined> {
    return (await response.json().catch(() => ({}))).error_code;
  }

  async function readSession(response: Response): Promise<Session> {
    const data = await response.json();
    return {
      accessToken: data.access_token,
      refreshToken: data.refresh_token,
      expiresAt: data.expires_at,
      user: { id: data.user.id, email: data.user.email },
    };
  }

  return {
    async rpc(name, args) {
      const response = await post(`/rest/v1/rpc/${name}`, secretKey, args);
      if (!response.ok) throw new Error(`Database function ${name} returned ${response.status}`);
      return response.status === 204 ? null : await response.json();
    },

    async createUser(email, password) {
      const response = await post("/auth/v1/admin/users", secretKey, { email, password, email_confirm: true });
      if (response.ok) return "created";
      const code = await errorCode(response);
      if (code === "email_exists" || code === "user_already_exists") return "email_taken";
      // Sent when Supabase's own leaked-password check is switched on and finds a match.
      if (code === "weak_password") return "weak_password";
      throw new Error(`Creating a user returned ${response.status} ${code}`);
    },

    async signIn(email, password) {
      const response = await post("/auth/v1/token?grant_type=password", publishableKey, { email, password });
      if (response.ok) return await readSession(response);
      const code = await errorCode(response);
      if (code === "invalid_credentials" || code === "user_banned") return null;
      if (code === "email_not_confirmed") return "unconfirmed";
      throw new Error(`Signing in returned ${response.status} ${code}`);
    },

    async refresh(refreshToken) {
      const response = await post("/auth/v1/token?grant_type=refresh_token", publishableKey, {
        refresh_token: refreshToken,
      });
      if (response.ok) return await readSession(response);
      const code = await errorCode(response);
      if (response.status < 500) return null;
      throw new Error(`Refreshing a session returned ${response.status} ${code}`);
    },

    async signOut(accessToken) {
      const response = await post("/auth/v1/logout?scope=local", publishableKey, undefined, accessToken);
      if (response.ok) return true;
      const code = await errorCode(response);
      if (response.status < 500) return code === "session_not_found"; // It had already ended.
      throw new Error(`Signing out returned ${response.status} ${code}`);
    },
  };
}
