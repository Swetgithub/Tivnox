package com.tivnox.server.identity;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Order(100)
public class SuperAdminEnsure implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminEnsure.class);

    private final OperatorService operator;
    private final Environment environment;
    private final String email;
    private final String password;

    public SuperAdminEnsure(
            OperatorService operator,
            Environment environment,
            @Value("${tivnox.superadmin.email:}") String email,
            @Value("${tivnox.superadmin.password:}") String password) {
        this.operator = operator;
        this.environment = environment;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean emailSet = email != null && !email.isBlank();
        boolean passwordSet = password != null && !password.isBlank();
        if (!emailSet && !passwordSet) {
            if (isProd()) {
                log.warn("TIVNOX_SUPERADMIN_EMAIL and TIVNOX_SUPERADMIN_PASSWORD are missing. No platform admin was created.");
            }
            return;
        }
        if (!emailSet || !passwordSet) {
            throw new IllegalStateException(
                    "Set both TIVNOX_SUPERADMIN_EMAIL and TIVNOX_SUPERADMIN_PASSWORD, or leave both empty.");
        }
        operator.ensurePlatformAdmin(email, password);
        log.info("super admin ensured for {}", email.trim().toLowerCase());
    }

    private boolean isProd() {
        return List.of(environment.getActiveProfiles()).contains("prod");
    }
}
