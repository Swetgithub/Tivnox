package com.tivnox.server.session.domain;

public final class SessionLimits {

    public static final int COUNTDOWN_SECONDS = 3;
    public static final int MAX_PAID_MINUTES = 12 * 60;
    public static final int MAX_GRACE_MINUTES = 60;

    private SessionLimits() {
    }

    public static void paidMinutes(int minutes) {
        if (minutes < 1 || minutes > MAX_PAID_MINUTES) {
            throw new IllegalArgumentException("paid");
        }
    }

    public static void graceMinutes(int minutes) {
        if (minutes < 0 || minutes > MAX_GRACE_MINUTES) {
            throw new IllegalArgumentException("grace");
        }
    }

    public static int seconds(int minutes, int secondsPerMinute) {
        long seconds = (long) minutes * secondsPerMinute;
        if (seconds > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("range");
        }
        return (int) seconds;
    }
}
