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
	@DisplayName("GanglandApi.VERSION is 3.3 (0.24.1: a module can refuse an item at the sell signs)")
	void versionIs33() {
		assertEquals("3.3", GanglandApi.VERSION);
	}

	private static String hostApi(String module) throws IOException {
		Path root = Path.of(System.getProperty("user.dir")).resolve("..").normalize();
		Path yml  = root.resolve("gangland-features").resolve(module).resolve("src/main/resources/module.yml");
		return Files.readAllLines(yml).stream().filter(l -> l.startsWith("Host_Api:")).findFirst()
		            .map(l -> l.substring("Host_Api:".length()).trim()).orElseThrow();
	}

	@Test
	@DisplayName("gadget declares 3.3 (SignSaleCheck), cops-n-crooks 3.2 (ModelService); the other eight stay on 3.0")
	void moduleHostApiLines() throws IOException {
		assertEquals("3.3", hostApi("gangland-gadget"));
		assertEquals("3.2", hostApi("cops-n-crooks"));
		for (String module : List.of("gangland-civilians", "gangland-turf", "gangland-gang", "gangland-gang-fights",
		                             "gangland-mail", "gangland-healthbars", "gangland-lootchest",
		                             "gangland-npc-shops")) {
			assertEquals("3.0", hostApi(module), module);
		}
	}
}
