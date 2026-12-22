// Runs auth-api on this computer with no Supabase project, for working on the
// Android app and for its UI tests. Every captcha has the same answer: ACE47.
// This file is never deployed.

import { createHandler } from "../auth-api/handler.ts";
import { localBackend } from "./local_backend.ts";

Deno.serve({ hostname: "0.0.0.0", port: 8787 }, createHandler(await localBackend(), () => "ACE47"));
