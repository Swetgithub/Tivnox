package com.tivnox.server.identity;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
@Profile("dev")
public class DevSeed implements ApplicationRunner {

    public static final UUID PLATFORM_TENANT = UUID.fromString("11111111-1111-4111-8111-111111111111");
    public static final String ADMIN_EMAIL = "admin@tivnox.local";
    public static final String ADMIN_PASSWORD = "Platform-Admin-12";
    public static final String OWNER_EMAIL = "owner@demo.tivnox.local";
    public static final String OWNER_PASSWORD = "Demo-Owner-12";

    private final JdbcTemplate admin;
    private final PasswordPolicy passwords;
    private final OperatorService operator;
    private final TotpService totp;
    private final Environment environment;

    public DevSeed(
            @Qualifier("flywayDataSource") DataSource adminDataSource,
            PasswordPolicy passwords,
            OperatorService operator,
            TotpService totp,
            Environment environment) {
        this.admin = new JdbcTemplate(adminDataSource);
        this.passwords = passwords;
        this.operator = operator;
        this.totp = totp;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (List.of(environment.getActiveProfiles()).contains("prod")) {
            throw new IllegalStateException("dev seed refuses to run in prod");
        }
        String envEmail = environment.getProperty("tivnox.superadmin.email", "");
        String envPassword = environment.getProperty("tivnox.superadmin.password", "");
        boolean envAdmin = envEmail != null && !envEmail.isBlank() && envPassword != null && !envPassword.isBlank();
        Integer existing = admin.queryForObject("select count(*) from users where email = ?", Integer.class, ADMIN_EMAIL);
        if (!envAdmin && (existing == null || existing == 0)) {
            String secret = "JBSWY3DPEHPK3PXP";
            admin.update(
                    """
                    insert into users (tenant_id, email, password_hash, role, status, totp_secret_enc, totp_enabled)
                    values (?, ?, ?, 'PLATFORM_ADMIN', 'ACTIVE', ?, true)
                    """,
                    PLATFORM_TENANT,
                    ADMIN_EMAIL,
                    passwords.encoder().encode(ADMIN_PASSWORD),
                    totp.encrypt(secret));
        }
        Integer owner = admin.queryForObject("select count(*) from users where email = ?", Integer.class, OWNER_EMAIL);
        if (owner == null || owner == 0) {
            operator.createTenantAndOwner("Demo Parlor", OWNER_EMAIL, OWNER_PASSWORD);
        }
    }
}
