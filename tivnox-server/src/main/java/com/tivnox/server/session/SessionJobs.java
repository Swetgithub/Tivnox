package com.tivnox.server.session;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.FixedDelay;

@Configuration
public class SessionJobs {

    @Bean
    RecurringTask<Void> sessionMirror(
            SessionService sessions,
            @Value("${tivnox.scheduler.poll-seconds}") int pollSeconds) {
        return Tasks.recurring("session-mirror", FixedDelay.ofSeconds(Math.max(1, pollSeconds)))
                .execute((instance, context) -> sessions.mirror());
    }
}
