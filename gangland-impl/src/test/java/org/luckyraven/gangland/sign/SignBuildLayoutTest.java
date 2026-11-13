package org.luckyraven.gangland.sign;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The build half of the sign switch (DESIGN-sign 8, acceptance: "shaded core jar contains no keystone sign classes"):
 * {@code gangland-ui/} and its {@code sign-api} are gone, {@code keystone-sign} is a {@code provided} dependency
 * (never shaded: its classes come from {@code Keystone.jar}) and every consumer pom names it.
 */
@DisplayName("Sign build layout - sign-api deleted, keystone-sign provided (DESIGN-sign 8)")
class SignBuildLayoutTest {

	private static final Path ROOT = Path.of("..").normalize();

	private static String pom(String relative) throws IOException {
		return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
	}

	@Test
	@DisplayName("gangland-ui aggregator and sign-api sources are deleted")
	void signApiModuleIsDeleted() {
		// The module is gone when its pom and sources are gone. A checkout that built it before the switch still
		// holds a git-ignored gangland-ui/sign-api/target folder, which must not fail the build.
		assertFalse(Files.exists(ROOT.resolve("gangland-ui/sign-api/pom.xml")), "gangland-ui/sign-api must be deleted");
		assertFalse(Files.exists(ROOT.resolve("gangland-ui/sign-api/src")), "gangland-ui/sign-api must be deleted");
		assertFalse(Files.exists(ROOT.resolve("gangland-ui/pom.xml")), "the aggregator held only sign-api");
	}

	@Test
	@DisplayName("no pom names sign-api or the gangland-ui aggregator any more")
	void noPomNamesSignApi() throws IOException {
		for (String pom : List.of("pom.xml", "gangland-api/pom.xml", "gangland-impl/pom.xml",
		                          "gangland-features/gangland-gadget/pom.xml", "gangland-build/pom.xml")) {
			String text = pom(pom);
			assertFalse(text.contains("<artifactId>sign-api</artifactId>"), pom + " still depends on sign-api");
			assertFalse(text.contains("<module>gangland-ui</module>"), pom + " still lists gangland-ui");
		}
	}

	@Test
	@DisplayName("root dependencyManagement pins keystone-sign at provided scope on the keystone version")
	void rootPinsKeystoneSignProvided() throws IOException {
		Matcher entry = Pattern.compile(
				"<artifactId>keystone-sign</artifactId>\\s*<version>\\$\\{keystone\\.version}</version>\\s*"
				+ "<scope>provided</scope>").matcher(pom("pom.xml"));

		assertTrue(entry.find(), "root pom must manage org.luckyraven:keystone-sign ${keystone.version} provided");
	}

	@Test
	@DisplayName("api, impl and gadget depend on keystone-sign")
	void consumersDependOnKeystoneSign() throws IOException {
		for (String pom : List.of("gangland-api/pom.xml", "gangland-impl/pom.xml",
		                          "gangland-features/gangland-gadget/pom.xml")) {
			assertTrue(pom(pom).contains("<artifactId>keystone-sign</artifactId>"), pom + " must name keystone-sign");
		}
	}

	@Test
	@DisplayName("keystone-sign is never given a compile scope that the shade plugin could pick up")
	void keystoneSignIsNeverCompileScope() throws IOException {
		for (String pom : List.of("gangland-api/pom.xml", "gangland-impl/pom.xml",
		                          "gangland-features/gangland-gadget/pom.xml")) {
			Matcher dep = Pattern.compile("<artifactId>keystone-sign</artifactId>\\s*(<version>[^<]*</version>\\s*)?"
			                              + "(<scope>([a-z]+)</scope>)?").matcher(pom(pom));
			assertTrue(dep.find(), pom + " must name keystone-sign");
			String scope = dep.group(3);
			assertTrue(scope == null || scope.equals("provided"), pom + " keystone-sign scope " + scope);
			assertEquals(1, Pattern.compile("<artifactId>keystone-sign</artifactId>").matcher(pom(pom)).results()
			                       .count(), pom + " names keystone-sign exactly once");
		}
	}
}
