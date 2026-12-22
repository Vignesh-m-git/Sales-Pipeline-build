package com.salespipeline.app;

import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/** The phone's copy of the email rules in supabase/functions/auth-api/validation.ts. */
final class EmailRules {

    private static final int MAX_LENGTH = 254;
    private static final int NAME_MAX_LENGTH = 64;
    private static final Pattern FORMAT = Pattern.compile(
            "[a-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*"
                    + "@(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}");
    private static final Pattern CONTROL_CHARACTER = Pattern.compile("[\\x00-\\x1f\\x7f-\\x9f]");

    private EmailRules() {}

    /** Returns the address in lower case without outer spaces, or null when it isn't a valid email. */
    @Nullable
    static String normalise(String input) {
        if (CONTROL_CHARACTER.matcher(input).find()) return null;
        String email = input.trim().toLowerCase(Locale.ROOT);
        if (email.length() > MAX_LENGTH || email.indexOf('@') > NAME_MAX_LENGTH) return null;
        return FORMAT.matcher(email).matches() ? email : null;
    }
}
