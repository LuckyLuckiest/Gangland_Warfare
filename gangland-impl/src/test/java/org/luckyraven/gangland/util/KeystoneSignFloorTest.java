package org.luckyraven.gangland.util;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * P14 (DESIGN-sign 3): Gangland 0.22.0 needs keystone-sign, which first shipped in Keystone 1.17.0, so the floor the
 * build bakes into the jar must refuse every older Keystone at the existing {@link KeystoneFloor} check instead of
 * letting a {@code NoClassDefFoundError} through. Reads the real filtered resource, not a fixture.
 */
@DisplayName("Keystone floor - 2.2.0 or newer (saved item upgrade, text prompt, native item tags, keystone-sign)")
class KeystoneSignFloorTest {

	private static String bakedFloor() {
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getResource("keystone-floor.properties")).thenAnswer(
				invocation -> KeystoneSignFloorTest.class.getClassLoader()
				                                         .getResourceAsStream("keystone-floor.properties"));
		return KeystoneFloor.floor(plugin);
	}

	@Test
	@DisplayName("the baked floor is a filtered version, not the raw placeholder")
	void floorIsFiltered() {
		assertNotNull(bakedFloor(), "keystone-floor.properties must be filtered from <keystone.version>");
	}

	@Test
	@DisplayName("Keystone 1.x, 2.0.x and 2.1.x are refused, 2.2.0 passes")
	void olderKeystoneIsRefused() {
		String floor = bakedFloor();

		assertFalse(KeystoneFloor.satisfied("1.16.0", floor), "1.16.0 has no keystone-sign");
		assertFalse(KeystoneFloor.satisfied("1.15.5", floor), "1.15.5 has no keystone-sign");
		assertFalse(KeystoneFloor.satisfied("1.17.0", floor), "1.17.0 still needs NBTAPI");
		assertFalse(KeystoneFloor.satisfied("1.18.0", floor), "1.18.0 has the models but still needs NBTAPI");
		assertFalse(KeystoneFloor.satisfied("2.0.1", floor), "2.0.1 has no text prompt");
		assertFalse(KeystoneFloor.satisfied("2.1.1", floor), "2.1.1 has no SavedItemInput");
		assertTrue(KeystoneFloor.satisfied("2.2.0", floor), "2.2.0 has SavedItemInput");
	}
}
