package com.project.online_platform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

/** Starts the whole application. It needs a database, so it is skipped when DB_URL is not set. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class OnlinePlatformApplicationTests {

	@Test
	void contextLoads() {
	}

}
