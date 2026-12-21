package org.luckyraven.gangland.gadget.car.config;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Mirrors {@code grapple.config.GrappleAddonLoadTest}: the Material key must name a real material, otherwise the car
 * is skipped with a warning (T-38) — it must not silently load as a minecart.
 */
@DisplayName("CarAddon — initialize (an unrecognised Material skips the entry)")
class CarAddonLoadTest {

	private static final String YAML = """
			valid_car:
			   Material: MINECART
			   Display_Name: "&bValid Car"

			typo_car:
			   Material: NOT_A_REAL_MATERIAL_XYZ
			   Display_Name: "&bTypo Car"
			""";

	@BeforeAll
	static void bootstrapBukkitRegistry() {
		BukkitRegistryFixture.install();

		// See GrappleAddonLoadTest: XMaterial's class init parses the MC version out of Bukkit.getVersion().
		when(Bukkit.getServer().getVersion()).thenReturn("git-Spigot-abcdef (MC: 1.21.11)");
	}

	private static final String MODEL_YAML = """
			modelled_car:
			   Material: MINECART
			   Display_Name: "&bModelled"
			   Model: sports_car
			   Vehicle:
			      Flat_Tyre_Speed: 2.0

			plain_car:
			   Material: MINECART
			   Display_Name: "&bPlain"

			slow_car:
			   Material: MINECART
			   Display_Name: "&bSlow"
			   Model: ""
			   Vehicle:
			      Flat_Tyre_Speed: 0

			full_car:
			   Material: MINECART
			   Display_Name: "&bFull"
			   Vehicle:
			      Flat_Tyre_Speed: 1.0
			""";

	private static CarAddon loadedAddon() throws InvalidConfigurationException {
		return loadedAddon(YAML);
	}

	private static CarAddon loadedAddon(String yaml) throws InvalidConfigurationException {
		YamlConfiguration config = new YamlConfiguration();
		config.loadFromString(yaml);

		FileManager fileManager = mock(FileManager.class);
		FileHandler fileHandler = mock(FileHandler.class);
		when(fileManager.getFile("cars")).thenReturn(fileHandler);
		when(fileHandler.getFileConfiguration()).thenReturn(config);

		CarAddon addon = new CarAddon(key -> {}, fileManager, null);
		addon.initialize();
		return addon;
	}

	@Test
	@DisplayName("a car with a recognised Material loads with that material")
	void recognisedMaterial_loads() throws InvalidConfigurationException {
		CarAddon addon = loadedAddon();

		assertNotNull(addon.getCar("valid_car"));
		assertEquals(Material.MINECART, addon.getCar("valid_car").getItemMaterial());
	}

	@Test
	@DisplayName("a car whose Material is not a real material is skipped, not loaded as a minecart")
	void unrecognisedMaterial_skipped() throws InvalidConfigurationException {
		CarAddon addon = loadedAddon();

		assertNull(addon.getCar("typo_car"), "an unrecognised Material must skip the car, not default to MINECART");
	}

	@Test
	@DisplayName("Flat_Tyre_Speed: absent gives 0.5, 2.0 and 1.0 give 0.95, 0 gives 0.05")
	void flatTyreSpeed_defaultAndClamp() throws InvalidConfigurationException {
		CarAddon addon = loadedAddon(MODEL_YAML);

		assertEquals(0.5, addon.getCar("plain_car").getFlatTyreSpeed(), 1e-9);
		assertEquals(0.95, addon.getCar("modelled_car").getFlatTyreSpeed(), 1e-9);
		assertEquals(0.95, addon.getCar("full_car").getFlatTyreSpeed(), 1e-9);
		assertEquals(0.05, addon.getCar("slow_car").getFlatTyreSpeed(), 1e-9);
	}

	@Test
	@DisplayName("Model: read when set; absent or empty means a plain minecart")
	void model_readOrNull() throws InvalidConfigurationException {
		CarAddon addon = loadedAddon(MODEL_YAML);

		assertEquals("sports_car", addon.getCar("modelled_car").getModel());
		assertNull(addon.getCar("plain_car").getModel());
		assertNull(addon.getCar("slow_car").getModel());
	}

	@Test
	@DisplayName("Flat_Tyre_Speed: .nan and .inf are not a speed and give 0.5 (G-4, GC-4)")
	void flatTyreSpeed_notFinite_givesHalf() throws InvalidConfigurationException {
		CarAddon addon = loadedAddon("""
				nan_car:
				   Material: MINECART
				   Display_Name: "&bNaN"
				   Vehicle:
				      Flat_Tyre_Speed: .nan
				inf_car:
				   Material: MINECART
				   Display_Name: "&bInf"
				   Vehicle:
				      Flat_Tyre_Speed: .inf
				""");

		assertEquals(0.5, addon.getCar("nan_car").getFlatTyreSpeed(), 1e-9);
		assertEquals(0.5, addon.getCar("inf_car").getFlatTyreSpeed(), 1e-9);
	}

	@Test
	@DisplayName("bundledCarsYml: the shipped items/cars.yml draws sports_car with the sports_car model (SC-7)")
	void bundledCarsYml_sportsCarHasItsModel() throws Exception {
		String yaml;
		try (InputStream in = CarAddonLoadTest.class.getResourceAsStream("/items/cars.yml")) {
			assertNotNull(in, "items/cars.yml is not on the classpath");
			yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}

		assertEquals("sports_car", loadedAddon(yaml).getCar("sports_car").getModel());
	}
}
