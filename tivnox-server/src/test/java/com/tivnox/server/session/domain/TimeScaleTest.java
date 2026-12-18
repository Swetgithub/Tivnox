package com.tivnox.server.session.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.tivnox.server.shared.TimeScale;

class TimeScaleTest {

    @ParameterizedTest
    @CsvSource({
            "1, 60, 60",
            "2, 30, 30",
            "60, 1, 1"
    })
    void scaleMapsOwnerMinutesToWallSeconds(int scale, int secondsPerMinute, int bannerSeconds) {
        TimeScale time = TimeScale.of(scale);
        assertThat(time.scale()).isEqualTo(scale);
        assertThat(time.secondsPerMinute()).isEqualTo(secondsPerMinute);
        assertThat(time.secondsPerOwnerMinute()).isEqualTo(bannerSeconds);
        assertThat(SessionLimits.seconds(1, time.secondsPerMinute())).isEqualTo(secondsPerMinute);
        assertThat(time.compressed()).isEqualTo(scale != 1);
    }

    @Test
    void defaultScaleIsRealTime() {
        TimeScale time = TimeScale.of(1);
        Deadlines deadlines = Deadlines.compute(
                java.time.Instant.parse("2026-12-18T12:00:00Z"),
                3,
                SessionLimits.seconds(60, time.secondsPerMinute()),
                SessionLimits.seconds(10, time.secondsPerMinute()));
        assertThat(deadlines.paidEndAt()).isEqualTo(deadlines.startAt().plusSeconds(3600));
        assertThat(deadlines.lockAt()).isEqualTo(deadlines.paidEndAt().plusSeconds(600));
    }

    @Test
    void rejectsScaleThatDoesNotDivideSixty() {
        assertThatThrownBy(() -> TimeScale.of(7)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TimeScale.of(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
