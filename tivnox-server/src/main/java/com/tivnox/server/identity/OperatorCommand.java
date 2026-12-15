package com.tivnox.server.identity;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty("tivnox.operator.action")
public class OperatorCommand implements ApplicationRunner {

    private final OperatorService operator;

    public OperatorCommand(OperatorService operator) {
        this.operator = operator;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!"create-tenant".equals(args.getOptionValues("tivnox.operator.action") == null
                ? System.getProperty("tivnox.operator.action")
                : "create-tenant")) {
            return;
        }
        String name = required(args, "tenant-name");
        String email = required(args, "owner-email");
        String password = required(args, "owner-password");
        operator.createTenantAndOwner(name, email, password);
    }

    private static String required(ApplicationArguments args, String name) {
        if (args.getOptionValues(name) == null || args.getOptionValues(name).isEmpty()) {
            throw new IllegalStateException("missing --" + name);
        }
        return args.getOptionValues(name).get(0);
    }
}
