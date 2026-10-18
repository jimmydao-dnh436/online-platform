package com.project.online_platform;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** NFR-MNT-01: fails when a module uses another module's internals or when modules depend on each other in a cycle. */
class ModularityTests {

    @Test
    void modulesRespectTheirBoundaries() {
        ApplicationModules.of(OnlinePlatformApplication.class).verify();
    }
}
