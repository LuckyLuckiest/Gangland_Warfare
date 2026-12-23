package org.luckyraven.gangland.gadget.sign;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.GanglandApi;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Gadget half of the sign switch (DESIGN-sign 1.3, 8): the car signs keep their FQNs and behaviour but now speak
 * keystone-sign's types, and the module descriptor takes the 3.0 line. Checked by class name so the test reads the
 * same before and after the import repoint; header and permission behaviour stays pinned by
 * {@code CarSignHeaderCompatibilityTest} and {@code CarTradeSignCharacterisationTest}.
 */
@DisplayName("Car signs - keystone-sign types, Host_Api = GanglandApi.VERSION (DESIGN-sign 1.3/8)")
class CarSignKeystoneSwitchTest {

	private static final String K = "org.luckyraven.keystone.sign.";

	@Test
	@DisplayName("CarSignContribution.signs returns Keystone Sign instances")
	void contributionReturnsKeystoneSigns() throws NoSuchMethodException {
		Method signs = CarSignContribution.class.getMethod("signs", String.class);

		assertEquals("java.util.List<" + K + "type.Sign>", signs.getGenericReturnType().getTypeName());
	}

	@Test
	@DisplayName("the car trade signs are Keystone Signs (through BaseTradeSign) and their validator is Keystone's")
	void carSignsSpeakKeystoneTypes() {
		assertTrue(implementsInHierarchy(CarBuySign.class, K + "type.Sign"), "CarBuySign");
		assertTrue(implementsInHierarchy(CarSellSign.class, K + "type.Sign"), "CarSellSign");
		assertTrue(superclassNames(CarSignValidator.class).contains(K + "validation.AbstractSignValidator"),
		           "CarSignValidator");
	}

	@Test
	@DisplayName("module.yml declares Host_Api GanglandApi.VERSION and the pom names keystone-sign")
	void moduleYml_declaresHostApi() throws Exception {
		Path module = Path.of(System.getProperty("user.dir"));
		String yml = Files.readString(module.resolve("src/main/resources/module.yml"), StandardCharsets.UTF_8);
		String pom = Files.readString(module.resolve("pom.xml"), StandardCharsets.UTF_8);

		String hostApi = "Host_Api: " + GanglandApi.VERSION;
		assertTrue(yml.lines().anyMatch(line -> line.trim().equals(hostApi)), hostApi);
		assertTrue(pom.contains("<artifactId>keystone-sign</artifactId>"), "gadget pom names keystone-sign");
	}

	private static java.util.List<String> superclassNames(Class<?> type) {
		java.util.List<String> names = new java.util.ArrayList<>();
		for (Class<?> c = type.getSuperclass(); c != null; c = c.getSuperclass()) {
			names.add(c.getName());
		}
		return names;
	}

	private static boolean implementsInHierarchy(Class<?> type, String interfaceName) {
		for (Class<?> c = type; c != null; c = c.getSuperclass()) {
			if (Arrays.stream(c.getInterfaces()).anyMatch(i -> i.getName().equals(interfaceName))) {
				return true;
			}
		}
		return false;
	}
}
