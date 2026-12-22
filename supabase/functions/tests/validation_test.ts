import { deepStrictEqual, strictEqual } from "node:assert";
import { brokenPasswordRules, normaliseEmail } from "../auth-api/validation.ts";

const cases = JSON.parse(
  await Deno.readTextFile(new URL("../../../testdata/validation-cases.json", import.meta.url)),
);

for (const { input, result } of cases.emails) {
  Deno.test(`email ${JSON.stringify(input)} is ${result ? "accepted" : "refused"}`, () => {
    strictEqual(normaliseEmail(input), result);
  });
}

for (const { password, email, broken } of cases.passwords) {
  Deno.test(`password ${JSON.stringify(password)} breaks [${broken}]`, () => {
    deepStrictEqual(brokenPasswordRules(password, email), broken);
  });
}
