// A local copy of what auth-api needs from Supabase: a real Postgres, held in
// memory, with the real migrations applied, and a small imitation of Supabase
// Auth. Used by the tests and by dev_server.ts.

import { PGlite } from "@electric-sql/pglite";
import type { Backend, Session } from "../auth-api/supabase.ts";

const MIGRATIONS = new URL("../../migrations/", import.meta.url);

export interface LocalBackend extends Backend {
  /** The database itself, for tests that look behind the scenes. */
  database: PGlite;
  /** Accounts as email -> password. */
  accounts: Map<string, string>;
}

export async function localBackend(): Promise<LocalBackend> {
  const database = await PGlite.create();
  // The roles and default permissions every Supabase project starts with.
  await database.exec(`
    create role anon; create role authenticated; create role service_role;
    alter default privileges in schema public grant execute on functions to anon, authenticated, service_role;
    alter default privileges in schema public grant all on tables to anon, authenticated, service_role;
  `);
  const files = [...Deno.readDirSync(MIGRATIONS)].map((file) => file.name).sort();
  for (const file of files) await database.exec(await Deno.readTextFile(new URL(file, MIGRATIONS)));

  const accounts = new Map<string, string>();
  const sessions = new Map<string, Session>();

  function startSession(email: string): Session {
    const session = {
      accessToken: `header.${crypto.randomUUID()}.signature`,
      refreshToken: crypto.randomUUID(),
      expiresAt: Math.floor(Date.now() / 1000) + 3600,
      user: { id: crypto.randomUUID(), email },
    };
    sessions.set(session.refreshToken, session);
    return session;
  }

  return {
    database,
    accounts,

    rpc(name, args) {
      const call = Object.keys(args).map((argument, i) => `${argument} => $${i + 1}`).join(", ");
      return database.transaction(async (transaction) => {
        await transaction.exec("set local role service_role");
        const { rows } = await transaction.query<{ result: unknown }>(
          `select public.${name}(${call}) as result`,
          Object.values(args),
        );
        return rows[0].result;
      });
    },

    createUser(email, password) {
      if (accounts.has(email)) return Promise.resolve("email_taken");
      accounts.set(email, password);
      return Promise.resolve("created");
    },

    signIn(email, password) {
      return Promise.resolve(accounts.get(email) === password ? startSession(email) : null);
    },

    refresh(refreshToken) {
      const session = sessions.get(refreshToken);
      sessions.delete(refreshToken);
      return Promise.resolve(session ? startSession(session.user.email) : null);
    },

    signOut(accessToken) {
      const found = [...sessions].find(([, session]) => session.accessToken === accessToken);
      return Promise.resolve(found ? sessions.delete(found[0]) : false);
    },
  };
}
