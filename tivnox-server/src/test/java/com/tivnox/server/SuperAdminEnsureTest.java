package com.tivnox.server;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

import com.tivnox.server.identity.SuperAdminEnsure;

class SuperAdminEnsureTest {

    @Test
    void prodWithoutVariablesDoesNotCreateAnAdmin() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        SuperAdminEnsure ensure = new SuperAdminEnsure(null, environment, "", "");
        ensure.run(new DefaultApplicationArguments());
    }

    @Test
    void oneVariableWithoutTheOtherFailsStartup() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        SuperAdminEnsure ensure = new SuperAdminEnsure(null, environment, "admin@example.com", "");
        assertThatThrownBy(() -> ensure.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TIVNOX_SUPERADMIN_EMAIL");
    }
}
