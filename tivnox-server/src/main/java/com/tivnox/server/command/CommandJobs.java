package com.tivnox.server.command;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.FixedDelay;

@Configuration
public class CommandJobs {

    @Bean
    RecurringTask<Void> commandSweep(
            CommandService commands,
            @Value("${tivnox.scheduler.poll-seconds}") int pollSeconds) {
        return Tasks.recurring("command-sweep", FixedDelay.ofSeconds(Math.max(1, pollSeconds)))
                .execute((instance, context) -> commands.sweep());
    }
}
