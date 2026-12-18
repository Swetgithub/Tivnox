package com.tivnox.server.shared;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Owner minutes become wall seconds here. Scale 1 is real time. Compression is never implied by a Spring profile.
 */
@Component
public final class TimeScale {

    private final int scale;

    public TimeScale(@Value("${tivnox.session.time-scale:1}") int scale) {
        this.scale = checked(scale);
    }

    public static TimeScale of(int scale) {
        return new TimeScale(scale);
    }

    public int scale() {
        return scale;
    }

    public int secondsPerMinute() {
        return 60 / scale;
    }

    /** Wall seconds that one Console minute lasts. Shown in the test-mode banner. */
    public int secondsPerOwnerMinute() {
        return secondsPerMinute();
    }

    public boolean compressed() {
        return scale != 1;
    }

    private static int checked(int scale) {
        if (scale < 1 || 60 % scale != 0) {
            throw new IllegalArgumentException("tivnox.session.time-scale must be a divisor of 60 and at least 1");
        }
        return scale;
    }
}
