package com.salespipeline.app;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** The phone's copy of the password rules in supabase/functions/auth-api/validation.ts. */
final class PasswordRules {

    enum Rule { LENGTH, LETTERS, NUMBER, SYMBOL, GUESSABLE }

    private static final int MIN_LENGTH = 12;
    /** bcrypt, which Supabase Auth uses, ignores everything after 72 bytes. */
    private static final int MAX_BYTES = 72;
    private static final List<String> COMMON_WORDS =
            List.of("password", "passcode", "qwerty", "welcome", "letmein", "iloveyou");
    /** Swaps people make to disguise a common word: P@ssw0rd reads as password. */
    private static final String LOOKALIKES = "@4031!$57";
    private static final String STAND_FOR = "aaoeiisst";
    private static final int RUN_LENGTH = 4;

    private static final Pattern UPPERCASE = Pattern.compile("\\p{Lu}");
    private static final Pattern LOWERCASE = Pattern.compile("\\p{Ll}");
    private static final Pattern NUMBER = Pattern.compile("[0-9]");
    private static final Pattern SYMBOL = Pattern.compile("[\\p{P}\\p{S}]");

    private PasswordRules() {}

    /** Returns the rules that the password breaks. An empty set means it is acceptable. */
    static Set<Rule> broken(String password, String email) {
        Set<Rule> broken = EnumSet.noneOf(Rule.class);
        if (password.codePointCount(0, password.length()) < MIN_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            broken.add(Rule.LENGTH);
        }
        if (!UPPERCASE.matcher(password).find() || !LOWERCASE.matcher(password).find()) {
            broken.add(Rule.LETTERS);
        }
        if (!NUMBER.matcher(password).find()) broken.add(Rule.NUMBER);
        if (!SYMBOL.matcher(password).find()) broken.add(Rule.SYMBOL);
        if (isGuessable(password, email)) broken.add(Rule.GUESSABLE);
        return broken;
    }

    private static boolean isGuessable(String password, String email) {
        String lower = password.toLowerCase(Locale.ROOT);
        StringBuilder plain = new StringBuilder(lower);
        for (int i = 0; i < plain.length(); i++) {
            int swap = LOOKALIKES.indexOf(plain.charAt(i));
            if (swap >= 0) plain.setCharAt(i, STAND_FOR.charAt(swap));
        }
        for (String word : COMMON_WORDS) {
            if (plain.indexOf(word) >= 0) return true;
        }

        String emailName = email.trim().toLowerCase(Locale.ROOT).split("@", 2)[0];
        if (emailName.length() >= 4 && lower.contains(emailName)) return true;

        return hasRun(lower);
    }

    /** Finds four or more characters in a row that repeat (aaaa) or count up or down (1234, dcba). */
    private static boolean hasRun(String text) {
        int step = Integer.MAX_VALUE;
        int length = 1;
        for (int i = 1; i < text.length(); i++) {
            int thisStep = text.charAt(i) - text.charAt(i - 1);
            length = thisStep == step ? length + 1 : 2;
            step = thisStep;
            if (length >= RUN_LENGTH && Math.abs(step) <= 1) return true;
        }
        return false;
    }
}
