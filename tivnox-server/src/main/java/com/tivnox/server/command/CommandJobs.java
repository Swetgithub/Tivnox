package com.tivnox.server.command;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.FixedDelay;

@Configuration
public class CommandJobs {

    @Bean
    RecurringTask<Void> commandSweep(CommandService commands) {
        return Tasks.recurring("command-sweep", FixedDelay.ofSeconds(1))
                .execute((instance, context) -> commands.sweep());
    }
}
