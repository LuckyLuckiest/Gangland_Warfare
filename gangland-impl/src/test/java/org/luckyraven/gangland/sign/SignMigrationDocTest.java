package org.luckyraven.gangland.sign;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DESIGN-sign 8: the migration note tells a server owner to replace Keystone, the core jar and every module jar
 * together (first line), carries the 2.x -> 3.0 import table for module authors, and the api/module-loader docs name
 * the new line. The doc is a deliverable of the switch, so its load-bearing sentences are pinned.
 */
@DisplayName("Sign migration documentation (DESIGN-sign 8)")
class SignMigrationDocTest {

	private static String read(String relative) throws IOException {
		Path file = Path.of("..").resolve(relative);
		assertTrue(Files.isRegularFile(file), relative + " must exist");
		return Files.readString(file, StandardCharsets.UTF_8);
	}

	@Test
	@DisplayName("migration-0.22.0.md opens with the replace-everything-together line")
	void migrationFirstLine() throws IOException {
		String first = read("documentation/migration-0.22.0.md").lines().findFirst().orElse("");

		assertTrue(first.contains("Keystone") && first.contains("core") && first.contains("every module jar")
		           && first.contains("together"), "first line: " + first);
	}

	@Test
	@DisplayName("the sign section carries the import table, Host_Api 3.0 and the Debug.Modules note")
	void migrationSignSection() throws IOException {
		String doc = read("documentation/migration-0.22.0.md");

		for (String needle : List.of("keystone-sign", "Host_Api: 3.0", "org.luckyraven.gangland." + "sign.SignType",
		                             "org.luckyraven.keystone.sign.SignType", "SimpleParsedSign",
		                             "module.host.incompatible", "sign-api", "Debug.Modules",
		                             "gangland.sign.create")) {
			assertTrue(doc.contains(needle), "migration-0.22.0.md must mention " + needle);
		}
	}

	@Test
	@DisplayName("gangland-api.md and module-loader.md state the 3.0 line")
	void apiAndModuleLoaderDocs() throws IOException {
		assertTrue(read("documentation/gangland-api.md").contains("## Api 3.0"), "gangland-api.md needs an Api 3.0 section");
		assertTrue(read("documentation/gangland-api.md").contains("`GanglandApi.VERSION` is `\"3.0\"`"),
		           "gangland-api.md must state VERSION 3.0");
		String loader = read("documentation/module-loader.md");
		assertTrue(loader.contains("keystone-sign"), "module-loader.md must tell module authors to add keystone-sign");
		assertTrue(!loader.contains("`sign-api` in transitively"), "module-loader.md must stop saying sign-api is re-exported");
	}
}
