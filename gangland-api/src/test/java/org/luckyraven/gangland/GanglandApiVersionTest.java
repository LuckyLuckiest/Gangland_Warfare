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
	@DisplayName("GanglandApi.VERSION is 3.0 (the sign switch takes the major, DESIGN-sign D1)")
	void versionIs3_0() {
		assertEquals("3.0", GanglandApi.VERSION);
	}

	private static String hostApi(String module) throws IOException {
		Path root = Path.of(System.getProperty("user.dir")).resolve("..").normalize();
		Path yml  = root.resolve("gangland-features").resolve(module).resolve("src/main/resources/module.yml");
		return Files.readAllLines(yml).stream().filter(l -> l.startsWith("Host_Api:")).findFirst()
		            .map(l -> l.substring("Host_Api:".length()).trim()).orElseThrow();
	}

	@Test
	@DisplayName("a major bump re-declares every module: nothing stays on a 2.x Host_Api line")
	void everyModuleDeclaresHost3_0() throws IOException {
		for (String module : List.of("gangland-civilians", "gangland-turf", "gangland-gang", "gangland-gang-fights",
		                             "gangland-mail", "gangland-healthbars", "cops-n-crooks", "gangland-gadget",
		                             "gangland-lootchest", "gangland-npc-shops")) {
			assertEquals("3.0", hostApi(module), module);
		}
	}
}
