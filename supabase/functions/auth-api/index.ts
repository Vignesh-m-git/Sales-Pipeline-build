import { createHandler } from "./handler.ts";
import { supabaseBackend } from "./supabase.ts";

/** Supabase provides these settings to every deployed function. */
function setting(name: string): string {
  const value = Deno.env.get(name);
  if (!value) throw new Error(`${name} is not set`);
  return value;
}

Deno.serve(createHandler(supabaseBackend(
  setting("SUPABASE_URL"),
  JSON.parse(setting("SUPABASE_PUBLISHABLE_KEYS")).default,
  JSON.parse(setting("SUPABASE_SECRET_KEYS")).default,
)));
