package org.luckyraven.gangland.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.bootstrap.GanglandContext;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * DESIGN-sign 2.2 (P6/P8): keystone-sign keeps a JVM-wide header claim keyed by owner, so every Gangland registry must
 * be built under the one constant {@code GameplayConfig.SIGN_OWNER}, never {@code gangland.getName()} (a mocked
 * Gangland returns null there, and the claim map is never reset between tests). The registry is read by reflection so
 * the test compiles against both the old and the Keystone registry class.
 */
@DisplayName("Sign owner - GameplayConfig claims glw-* under the SIGN_OWNER constant (P6/P8)")
class SignOwnerTest {

	private static Object ownerOf(Object registry) throws Exception {
		Method getOwner = Arrays.stream(registry.getClass().getMethods()).filter(m -> m.getName().equals("getOwner"))
		                        .findFirst().orElse(null);
		assertNotNull(getOwner, "the sign type registry must expose its owner (keystone-sign SignTypeRegistry)");
		return getOwner.invoke(registry);
	}

	@Test
	@DisplayName("SIGN_OWNER is the literal Gangland_Warfare")
	void signOwnerIsTheLiteral() {
		assertEquals("Gangland_Warfare", GameplayConfig.SIGN_OWNER);
	}

	@Test
	@DisplayName("signTypeRegistry bean is owned by SIGN_OWNER even when Gangland.getName() is null")
	void registryBeanUsesTheConstantNotThePluginName() throws Exception {
		Gangland gangland = mock(Gangland.class);

		Object registry = new GameplayConfig(gangland, mock(GanglandContext.class)).signTypeRegistry();

		assertEquals(GameplayConfig.SIGN_OWNER, ownerOf(registry));
		assertTrue(!"".equals(ownerOf(registry)), "a blank owner would collide with every other plugin");
	}

	@Test
	@DisplayName("two config instances (a bean reload) build registries under the same owner")
	void reloadKeepsTheOwner() throws Exception {
		Object first  = new GameplayConfig(mock(Gangland.class), mock(GanglandContext.class)).signTypeRegistry();
		Object second = new GameplayConfig(mock(Gangland.class), mock(GanglandContext.class)).signTypeRegistry();

		assertEquals(ownerOf(first), ownerOf(second));
		assertEquals("Gangland_Warfare", ownerOf(second));
	}
}
