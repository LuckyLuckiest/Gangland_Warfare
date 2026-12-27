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
	@DisplayName("GanglandApi.VERSION is 5.0 (0.26.0: AnvilGUI leaves the host jar, a major bump)")
	void versionIs50() {
		assertEquals("5.0", GanglandApi.VERSION);
	}

	private static String hostApi(String module) throws IOException {
		Path root = Path.of(System.getProperty("user.dir")).resolve("..").normalize();
		Path yml  = root.resolve("gangland-features").resolve(module).resolve("src/main/resources/module.yml");
		return Files.readAllLines(yml).stream().filter(l -> l.startsWith("Host_Api:")).findFirst()
		            .map(l -> l.substring("Host_Api:".length()).trim()).orElseThrow();
	}

	@Test
	@DisplayName("all ten modules declare 5.0, so a stale 4.x jar is refused")
	void moduleHostApiLines() throws IOException {
		for (String module : List.of("cops-n-crooks", "gangland-gadget", "gangland-civilians", "gangland-turf",
		                             "gangland-gang", "gangland-gang-fights", "gangland-mail", "gangland-healthbars",
		                             "gangland-lootchest", "gangland-npc-shops")) {
			assertEquals("5.0", hostApi(module), module);
		}
	}
}
