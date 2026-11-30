package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 0.22.0 x 0.23.0 merged-tree gate (cnc23 pre-gate item 4): every bundled Cops N Crooks YAML registered in
 * {@code CopsNCrooksYamlConfig.FILES} parses with duplicate keys forbidden, so a merge that left a top-level or nested
 * key twice (Bukkit's loader keeps the last silently) fails here.
 */
@DisplayName("Bundled Cops N Crooks YAML - no duplicate key at any depth")
class BundledYamlNoDuplicateKeysTest {

	private static Yaml strict() {
		LoaderOptions options = new LoaderOptions();
		options.setAllowDuplicateKeys(false);
		return new Yaml(options);
	}

	static List<String> files() {
		return List.of(CopsNCrooksYamlConfig.FILES);
	}

	@Test
	@DisplayName("the strict loader is sensitive: a literal duplicate key is rejected")
	void strictLoaderRejectsDuplicates() {
		assertThrows(YAMLException.class, () -> strict().load(new StringReader("Cops:\n  K9: 1\n  K9: 2\n")));
		assertThrows(YAMLException.class, () -> strict().load(new StringReader("A: 1\nA: 2\n")));
	}

	@ParameterizedTest(name = "{0}.yml")
	@MethodSource("files")
	@DisplayName("each registered file is bundled and has no duplicate key")
	void noDuplicateKeys(String name) throws IOException {
		try (InputStream in = getClass().getClassLoader().getResourceAsStream(
				CopsNCrooksYamlConfig.DIRECTORY + "/" + name + ".yml")) {
			assertNotNull(in, name + ".yml is not bundled in the module jar");
			String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			strict().load(new StringReader(text));
		}
	}
}
