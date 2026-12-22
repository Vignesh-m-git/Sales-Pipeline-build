package com.salespipeline.app;

/** Everything that can go wrong while signing in. AuthActivity puts each one into words. */
enum Problem {
    EMAIL_INVALID,
    PASSWORD_MISSING,
    PASSWORD_WEAK,
    PASSWORDS_DIFFER,
    CAPTCHA_MISSING,
    CAPTCHA_WRONG,
    WRONG_CREDENTIALS,
    EMAIL_UNCONFIRMED,
    EMAIL_TAKEN,
    TOO_MANY_ATTEMPTS,
    SESSION_ENDED,
    OFFLINE,
    UNEXPECTED
}
