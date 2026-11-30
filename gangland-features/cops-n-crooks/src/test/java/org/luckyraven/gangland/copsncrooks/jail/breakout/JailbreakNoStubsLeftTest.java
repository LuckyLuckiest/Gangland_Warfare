package org.luckyraven.gangland.copsncrooks.jail.breakout;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The gate of lane jailbreak: every placeholder body of the lane carries the marker comment (or exception text)
 * {@code jailbreak pending}; a green run means every one was replaced. Owned by the last chunk of the lane. (The jail
 * lane's own {@code JailNoStubsLeftTest} keeps passing because the marker contains none of its words.)
 */
@DisplayName("lane jailbreak - no placeholder body is left in its production files")
class JailbreakNoStubsLeftTest {

	private static final String BASE = "src/main/java/org/luckyraven/gangland/copsncrooks/";

	private static final List<String> FILES = List.of("jail/breakout/JailbreakService.java",
	                                                  "listener/jail/JailbreakListener.java",
	                                                  "jail/JailSettings.java",
	                                                  "config/JailModuleConfig.java",
	                                                  "detainment/DetainmentService.java",
	                                                  "detainment/breakfree/Lockpicks.java",
	                                                  "detainment/release/ReleasePipeline.java",
	                                                  "listener/police/DetainmentListener.java");

	@Test
	@DisplayName("no \"jailbreak pending\" marker in the lane's production files")
	void noPlaceholderLeft() throws IOException {
		List<String> offenders = new ArrayList<>();

		for (String file : FILES) {
			Path path = Path.of(BASE + file);
			assertTrue(Files.exists(path), path + " is missing");
			if (Files.readString(path).toLowerCase().contains("jailbreak pending")) offenders.add(file);
		}

		assertTrue(offenders.isEmpty(), "placeholder bodies left in " + offenders);
	}
}
