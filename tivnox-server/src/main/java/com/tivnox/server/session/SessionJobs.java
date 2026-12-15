package com.tivnox.server.session;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.FixedDelay;

@Configuration
public class SessionJobs {

    @Bean
    RecurringTask<Void> sessionMirror(SessionService sessions) {
        return Tasks.recurring("session-mirror", FixedDelay.ofSeconds(1))
                .execute((instance, context) -> sessions.mirror());
    }
}
