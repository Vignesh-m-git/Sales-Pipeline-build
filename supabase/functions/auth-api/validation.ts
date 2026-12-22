// Input rules for sign-in and sign-up. The Android app applies the same rules
// (EmailRules.java, PasswordRules.java) so people see problems early, but this
// copy is the one that counts. testdata/validation-cases.json tests both.

const EMAIL_MAX_LENGTH = 254;
const EMAIL_NAME_MAX_LENGTH = 64;
const EMAIL_FORMAT =
  /^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*@(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/;

const PASSWORD_MIN_LENGTH = 12;
/** bcrypt, which Supabase Auth uses, ignores everything after 72 bytes. */
const PASSWORD_MAX_BYTES = 72;
const COMMON_WORDS = ["password", "passcode", "qwerty", "welcome", "letmein", "iloveyou"];
/** Swaps people make to disguise a common word: P@ssw0rd reads as password. */
// deno-fmt-ignore
const LOOKALIKES: Record<string, string> = {
  "@": "a", "4": "a", "0": "o", "3": "e", "1": "i", "!": "i", "$": "s", "5": "s", "7": "t",
};
const RUN_LENGTH = 4;

export type PasswordRule = "length" | "letters" | "number" | "symbol" | "guessable";

// Line breaks and other control characters are the raw material of header
// injection, so no field may contain them.
// deno-lint-ignore no-control-regex
const CONTROL_CHARACTERS = /[\u0000-\u001f\u007f-\u009f]/;

export function hasControlCharacters(value: string): boolean {
  return CONTROL_CHARACTERS.test(value);
}

/** Returns the address in lower case without outer spaces, or null when it isn't a valid email. */
export function normaliseEmail(input: string): string | null {
  if (hasControlCharacters(input)) return null;
  const email = input.trim().toLowerCase();
  if (email.length > EMAIL_MAX_LENGTH || email.indexOf("@") > EMAIL_NAME_MAX_LENGTH) return null;
  return EMAIL_FORMAT.test(email) ? email : null;
}

export function passwordFitsBcrypt(password: string): boolean {
  return new TextEncoder().encode(password).length <= PASSWORD_MAX_BYTES;
}

/** Lists the password rules that `password` breaks. An empty list means it is acceptable. */
export function brokenPasswordRules(password: string, email: string): PasswordRule[] {
  const broken: PasswordRule[] = [];
  if ([...password].length < PASSWORD_MIN_LENGTH || !passwordFitsBcrypt(password)) broken.push("length");
  if (!/\p{Lu}/u.test(password) || !/\p{Ll}/u.test(password)) broken.push("letters");
  if (!/[0-9]/.test(password)) broken.push("number");
  if (!/[\p{P}\p{S}]/u.test(password)) broken.push("symbol");
  if (isGuessable(password, email)) broken.push("guessable");
  return broken;
}

function isGuessable(password: string, email: string): boolean {
  const lower = password.toLowerCase();
  const plain = [...lower].map((c) => LOOKALIKES[c] ?? c).join("");
  if (COMMON_WORDS.some((word) => plain.includes(word))) return true;

  const emailName = email.trim().toLowerCase().split("@")[0];
  if (emailName.length >= 4 && lower.includes(emailName)) return true;

  return hasRun(lower);
}

/** Finds four or more characters in a row that repeat (aaaa) or count up or down (1234, dcba). */
function hasRun(text: string): boolean {
  let step = NaN;
  let length = 1;
  for (let i = 1; i < text.length; i++) {
    const thisStep = text.charCodeAt(i) - text.charCodeAt(i - 1);
    length = thisStep === step && Math.abs(step) <= 1 ? length + 1 : 2;
    step = thisStep;
    if (length >= RUN_LENGTH && Math.abs(step) <= 1) return true;
  }
  return false;
}
