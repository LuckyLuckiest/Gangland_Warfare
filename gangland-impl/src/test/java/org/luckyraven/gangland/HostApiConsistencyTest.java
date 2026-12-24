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
 * modules declare exactly the current line; 0.26.0 (api 5.0) puts all ten there, and a 4.x module is refused.
 */
@DisplayName("module.yml Host_Api - every module on the 5.0 line, a stale 4.x jar is refused")
class HostApiConsistencyTest {

	/** All ten shipped modules: since 0.26.0 (api 5.0) each declares the current line. */
	static final Set<String> ON_CURRENT = Set.of("copsncrooks", "gadget", "npcshops", "lootchest", "civilians", "turf",
	                                             "gang", "fights", "mail", "healthbars");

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
	@DisplayName("every module declares the current api line, 5.0")
	void everyModule_declaresTheCurrentLine() throws IOException {
		Set<String> seen = new java.util.HashSet<>();
		for (Map<String, Object> descriptor : descriptors()) {
			String id = String.valueOf(descriptor.get("Id"));
			seen.add(id);
			assertEquals("5.0", String.valueOf(descriptor.get("Host_Api")), id + " Host_Api");
		}
		assertEquals(ON_CURRENT, seen, "every module ships a module.yml");
		assertEquals(5, parse(GanglandApi.VERSION)[0], "GanglandApi major");
	}

	private static ModuleDescriptor module(String hostApi) {
		return new ModuleDescriptor("gadget", "Gangland Gadget", "0.22.0", "org.luckyraven.gangland.gadget.GadgetModule",
		                            hostApi, List.of(), List.of(), "", Path.of("gadget.jar"));
	}

	@Test
	@DisplayName("a stale 4.x module is refused by the host (module.host.incompatible, different major)")
	void staleFourXModuleIsRefused() {
		PluginVersion host = PluginVersion.parse(GanglandApi.VERSION);

		assertEquals("5.0", GanglandApi.VERSION, "the host line");
		assertFalse(module("4.0").isCompatibleWith(host), "a 4.0 module must not load on the 5.0 host");
		assertFalse(module("3.3").isCompatibleWith(host), "a 3.3 module must not load on the 5.0 host");
		assertFalse(module("3.1").isCompatibleWith(host), "a 3.1 module must not load on the 5.0 host");
		assertFalse(module("3.0").isCompatibleWith(host), "a 3.0 module must not load on the 5.0 host");
		assertFalse(module("2.7").isCompatibleWith(host), "a 2.7 module must not load on the 5.0 host");
		assertFalse(module("5.1").isCompatibleWith(host), "a 5.1 module needs a newer host");
		assertTrue(module("5.0").isCompatibleWith(host), "a 5.0 module loads");
	}
}
