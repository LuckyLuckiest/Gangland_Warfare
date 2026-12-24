package org.luckyraven.gangland;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.module.ModuleDescriptor;
import org.luckyraven.keystone.update.PluginVersion;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every shipped module.yml declares a Host_Api the host satisfies (same major, minor at most the host's), and the
 * modules that use members added in the current api line declare exactly that line. 0.24.1 (api 3.3, SignSaleCheck)
 * puts gadget on the 3.3 line; cops-n-crooks stays on 3.2 and the rest on 3.0 (an older minor loads on a 3.3 host),
 * and a 2.x module is refused.
 */
@DisplayName("module.yml Host_Api - at most GanglandApi.VERSION; gadget carries 3.3, "
		+ "cops-n-crooks 3.2, the rest 3.0 (GL-T4)")
class HostApiConsistencyTest {

	/** Module ids that read host members added in the current VERSION (0.24.1: gadget implements SignSaleCheck). */
	static final Set<String> ON_CURRENT = Set.of("gadget");

	/** Module ids on the 3.2 line: they inject the host's ModelService bean. */
	static final Set<String> ON_THREE_TWO = Set.of("copsncrooks");

	/** Module ids that stay on the 3.0 line (minor floor: a 3.0 module loads on a 3.3 host). */
	static final Set<String> ON_THREE_OH = Set.of("npcshops", "lootchest", "civilians", "turf", "gang", "fights", "mail",
	                                              "healthbars");

	private static List<Map<String, Object>> descriptors() throws IOException {
		List<Map<String, Object>> out = new ArrayList<>();
		try (Stream<Path> dirs = Files.list(Path.of("..", "gangland-features"))) {
			for (Path dir : dirs.toList()) {
				Path file = dir.resolve("src/main/resources/module.yml");
				if (!Files.isRegularFile(file)) {
					continue;
				}
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					Map<String, Object> map = new Yaml().load(reader);
					out.add(map);
				}
			}
		}
		return out;
	}

	private static int[] parse(Object version) {
		String[] parts = String.valueOf(version).trim().split("\\.");
		return new int[]{Integer.parseInt(parts[0]), parts.length > 1 ? Integer.parseInt(parts[1]) : 0};
	}

	@Test
	@DisplayName("every module.yml Host_Api has the host's major and a minor at most the host's")
	void everyHostApi_isSatisfiedByTheHost() throws IOException {
		int[] host = parse(GanglandApi.VERSION);
		List<Map<String, Object>> all = descriptors();
		assertFalse(all.isEmpty(), "no module.yml found under ../gangland-features");
		for (Map<String, Object> descriptor : all) {
			int[] wanted = parse(descriptor.get("Host_Api"));
			assertEquals(host[0], wanted[0], descriptor.get("Id") + " Host_Api major");
			assertTrue(wanted[1] <= host[1], descriptor.get("Id") + " Host_Api minor above the host's");
		}
	}

	@Test
	@DisplayName("the modules that read the current api line declare it")
	void currentApiReaders_declareTheCurrentLine() throws IOException {
		Set<String> seen = new java.util.HashSet<>();
		Set<String> seenTwo = new java.util.HashSet<>();
		Set<String> seenOld = new java.util.HashSet<>();
		for (Map<String, Object> descriptor : descriptors()) {
			String id = String.valueOf(descriptor.get("Id"));
			if (ON_CURRENT.contains(id)) {
				seen.add(id);
				assertEquals("3.3", String.valueOf(descriptor.get("Host_Api")), id + " Host_Api");
			}
			if (ON_THREE_TWO.contains(id)) {
				seenTwo.add(id);
				assertEquals("3.2", String.valueOf(descriptor.get("Host_Api")), id + " Host_Api");
			}
			if (ON_THREE_OH.contains(id)) {
				seenOld.add(id);
				assertEquals("3.0", String.valueOf(descriptor.get("Host_Api")), id + " Host_Api");
			}
		}
		assertEquals(ON_CURRENT, seen, "every current-line module ships a module.yml");
		assertEquals(ON_THREE_TWO, seenTwo, "every 3.2 module ships a module.yml");
		assertEquals(ON_THREE_OH, seenOld, "every 3.0-line module ships a module.yml");
	}

	@Test
	@DisplayName("everyModuleDeclaresHostMajor3")
	void everyModuleDeclaresHostMajor3() throws IOException {
		assertEquals(3, parse(GanglandApi.VERSION)[0], "GanglandApi major");
		for (Map<String, Object> descriptor : descriptors()) {
			int[] wanted = parse(descriptor.get("Host_Api"));
			assertEquals(3, wanted[0], descriptor.get("Id") + " Host_Api major");
			assertTrue(wanted[1] <= parse(GanglandApi.VERSION)[1], descriptor.get("Id") + " Host_Api minor");
		}
	}

	private static ModuleDescriptor module(String hostApi) {
		return new ModuleDescriptor("gadget", "Gangland Gadget", "0.22.0", "org.luckyraven.gangland.gadget.GadgetModule",
		                            hostApi, List.of(), List.of(), "", Path.of("gadget.jar"));
	}

	@Test
	@DisplayName("a stale 2.7 module is refused by the host (P13: module.host.incompatible, different major)")
	void staleTwoSevenModuleIsRefused() {
		PluginVersion host = PluginVersion.parse(GanglandApi.VERSION);

		assertFalse(module("2.7").isCompatibleWith(host), "a 2.7 module must not load on the 3.3 host");
		assertFalse(module("2.0").isCompatibleWith(host), "any 2.x module must not load on the 3.3 host");
		assertTrue(module("3.0").isCompatibleWith(host), "a 3.0 module loads");
	}

	@Test
	@DisplayName("3.0 to 3.3 modules load on the 3.3 host; a 3.4 or 2.7 module does not (minor floor)")
	void olderMinorsLoadOnTheHost() {
		PluginVersion host = PluginVersion.parse(GanglandApi.VERSION);

		assertEquals("3.3", GanglandApi.VERSION, "the host line");
		assertTrue(module("3.0").isCompatibleWith(host), "3.0 on 3.3");
		assertTrue(module("3.1").isCompatibleWith(host), "3.1 on 3.3");
		assertTrue(module("3.2").isCompatibleWith(host), "3.2 on 3.3");
		assertTrue(module("3.3").isCompatibleWith(host), "3.3 on 3.3");
		assertFalse(module("3.4").isCompatibleWith(host), "3.4 on 3.3");
		assertFalse(module("2.7").isCompatibleWith(host), "2.7 on 3.3");
	}

	@Test
	@DisplayName("GL-CH-2: a 3.2 module (it injects ModelService) is refused on a 0.23.x host, api 3.1")
	void threeTwoModuleIsRefusedOnThreeOneHost() {
		PluginVersion oldHost = PluginVersion.parse("3.1");

		assertFalse(module("3.2").isCompatibleWith(oldHost), "3.2 on 3.1");
		assertTrue(module("3.1").isCompatibleWith(oldHost), "3.1 on 3.1");
	}

	@Test
	@DisplayName("a 3.1 module is refused on a 3.0 host (module.host.incompatible, newer minor)")
	void threeOneModuleIsRefusedOnThreeOhHost() {
		PluginVersion oldHost = PluginVersion.parse("3.0");

		assertFalse(module("3.1").isCompatibleWith(oldHost), "3.1 on 3.0");
		assertTrue(module("3.0").isCompatibleWith(oldHost), "3.0 on 3.0");
	}
}
