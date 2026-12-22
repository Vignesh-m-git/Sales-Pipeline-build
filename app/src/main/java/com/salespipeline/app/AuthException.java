package com.salespipeline.app;

import java.util.EnumSet;

/** A request that failed, described as problems the screen can show. */
final class AuthException extends Exception {

    final EnumSet<Problem> problems;
    /** How long to wait before trying again. Only set for TOO_MANY_ATTEMPTS. */
    final int retryAfterMinutes;

    AuthException(Problem problem) {
        this(EnumSet.of(problem), 0);
    }

    AuthException(EnumSet<Problem> problems, int retryAfterMinutes) {
        this.problems = problems;
        this.retryAfterMinutes = retryAfterMinutes;
    }
}
