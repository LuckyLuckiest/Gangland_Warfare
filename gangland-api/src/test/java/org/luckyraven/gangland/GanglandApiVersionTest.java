package org.luckyraven.gangland;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GanglandApiVersionTest {

	@Test
	@DisplayName("GanglandApi.VERSION is 3.2 (0.25.0: the host provides the ModelService bean)")
	void versionIs32() {
		assertEquals("3.2", GanglandApi.VERSION);
	}

	private static String hostApi(String module) throws IOException {
		Path root = Path.of(System.getProperty("user.dir")).resolve("..").normalize();
		Path yml  = root.resolve("gangland-features").resolve(module).resolve("src/main/resources/module.yml");
		return Files.readAllLines(yml).stream().filter(l -> l.startsWith("Host_Api:")).findFirst()
		            .map(l -> l.substring("Host_Api:".length()).trim()).orElseThrow();
	}

	@Test
	@DisplayName("gadget and cops-n-crooks declare 3.2 (they inject ModelService); the other eight stay on 3.0")
	void moduleHostApiLines() throws IOException {
		for (String module : List.of("cops-n-crooks", "gangland-gadget")) {
			assertEquals("3.2", hostApi(module), module);
		}
		for (String module : List.of("gangland-civilians", "gangland-turf", "gangland-gang", "gangland-gang-fights",
		                             "gangland-mail", "gangland-healthbars", "gangland-lootchest",
		                             "gangland-npc-shops")) {
			assertEquals("3.0", hostApi(module), module);
		}
	}
}
