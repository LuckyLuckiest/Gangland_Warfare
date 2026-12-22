package org.luckyraven.gangland.gadget.car.config;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.keystone.logging.Logger;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

	private static CarAddon loadedAddon(String yaml, List<String> warnings) throws InvalidConfigurationException {
		org.apache.logging.log4j.core.Logger logger =
				(org.apache.logging.log4j.core.Logger) Logger.getLogger(CarAddon.class);
		AbstractAppender capture = new AbstractAppender("car-addon-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				if (event.getLevel() == Level.WARN) {
					warnings.add(event.getMessage().getFormattedMessage());
				}
			}
		};
		capture.start();
		logger.addAppender(capture);
		try {
			return loadedAddon(yaml);
		} finally {
			logger.removeAppender(capture);
		}
	}

	@Test
	@DisplayName("Paint and Color_Name: read when set; absent means no paint and no colour name, with no warning")
	void paint_readOrEmpty() throws InvalidConfigurationException {
		List<String> warnings = new ArrayList<>();
		CarAddon     addon    = loadedAddon("""
				painted_car:
				   Material: MINECART
				   Display_Name: "&bPainted"
				   Color_Name: black
				   Paint:
				      Body: BLACK_CONCRETE
				      Stripe: white_concrete
				plain_car:
				   Material: MINECART
				   Display_Name: "&bPlain"
				   Color_Name: ""
				""", warnings);

		assertEquals(Map.of("Body", Material.BLACK_CONCRETE, "Stripe", Material.WHITE_CONCRETE),
		             addon.getCar("painted_car").getPaint());
		assertEquals("black", addon.getCar("painted_car").getColorName());
		assertEquals(Map.of(), addon.getCar("plain_car").getPaint());
		assertNull(addon.getCar("plain_car").getColorName());
		assertEquals(List.of(), warnings);
	}

	@Test
	@DisplayName("Paint: each value that is no item is one warning with the car and the key; the other slots stay")
	void paint_badMaterial_warnsAndIsLeftOut() throws InvalidConfigurationException {
		List<String> warnings = new ArrayList<>();
		CarAddon     addon    = loadedAddon("""
				bad_car:
				   Material: MINECART
				   Display_Name: "&bBad"
				   Paint:
				      Typo: BLACK_CONCRETTE
				      Block_Only: WATER
				      Nothing: AIR
				      Empty: ""
				      Body: BLACK_CONCRETE
				scalar_car:
				   Material: MINECART
				   Display_Name: "&bScalar"
				   Paint: BLACK_CONCRETE
				""", warnings);

		assertEquals(Map.of("Body", Material.BLACK_CONCRETE), addon.getCar("bad_car").getPaint());
		assertEquals(Map.of(), addon.getCar("scalar_car").getPaint());
		assertEquals(5, warnings.size(), warnings::toString);
		for (String slot : List.of("Typo", "Block_Only", "Nothing", "Empty")) {
			assertEquals(1, warnings.stream().filter(w -> w.contains("bad_car") && w.contains("Paint." + slot)).count(),
			             warnings::toString);
		}
		assertTrue(warnings.stream().anyMatch(w -> w.contains("scalar_car") && w.contains("Paint")),
		           warnings::toString);
	}

	private static String bundledCarsYml() throws Exception {
		try (InputStream in = CarAddonLoadTest.class.getResourceAsStream("/items/cars.yml")) {
			assertNotNull(in, "items/cars.yml is not on the classpath");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	@DisplayName("bundledCarsYml: the shipped items/cars.yml draws sports_car with the sports_car model (SC-7), in the "
				 + "model's own red")
	void bundledCarsYml_sportsCarHasItsModel() throws Exception {
		Car car = loadedAddon(bundledCarsYml()).getCar("sports_car");

		assertEquals("sports_car", car.getModel());
		assertEquals("red", car.getColorName());
		assertEquals(Map.of(), car.getPaint());
	}

	@Test
	@DisplayName("bundledCarsYml: sports_car_black is the sports car with its body in black")
	void bundledCarsYml_blackSportsCar() throws Exception {
		List<String> warnings = new ArrayList<>();
		CarAddon     addon    = loadedAddon(bundledCarsYml(), warnings);
		Car          red      = addon.getCar("sports_car");
		Car          black    = addon.getCar("sports_car_black");

		assertNotNull(black);
		assertEquals(List.of(), warnings);
		assertEquals("sports_car", black.getModel());
		assertEquals("black", black.getColorName());
		assertEquals(Map.of("Body", Material.BLACK_CONCRETE), black.getPaint());
		assertEquals(addon.getCars().size(), addon.getCars().values().stream().map(Car::getDisplayName).distinct().count());
		assertEquals(addon.getCars().size(),
		             addon.getCars().values().stream().map(Car::getCustomModelData).distinct().count());

		assertEquals(red.getItemMaterial(), black.getItemMaterial());
		assertEquals(red.getMaxSpeed(), black.getMaxSpeed(), 1e-9);
		assertEquals(red.getAcceleration(), black.getAcceleration(), 1e-9);
		assertEquals(red.getDeceleration(), black.getDeceleration(), 1e-9);
		assertEquals(red.getTurnSpeed(), black.getTurnSpeed(), 1e-9);
		assertEquals(red.getMaxHealth(), black.getMaxHealth(), 1e-9);
		assertEquals(red.getFlatTyreSpeed(), black.getFlatTyreSpeed(), 1e-9);
		assertEquals(red.isFuelEnabled(), black.isFuelEnabled());
		assertEquals(red.getFuelKey(), black.getFuelKey());
		assertEquals(red.getMaxFuel(), black.getMaxFuel());
		assertEquals(red.getMaxDurability(), black.getMaxDurability());
	}

	@Test
	@DisplayName("bundledCarsYml: six car types, each with its model, its paint and the word for its color")
	void bundledCarsYml_everyTypeHasItsLook() throws Exception {
		List<String> warnings = new ArrayList<>();
		CarAddon     addon    = loadedAddon(bundledCarsYml(), warnings);

		assertEquals(List.of(), warnings);
		assertEquals(Set.of("sports_car", "sports_car_black", "pickup_truck", "sedan", "van", "police_cruiser"),
		             addon.getCars().keySet());
		assertLook(addon, "pickup_truck", Map.of("Body", Material.BLUE_CONCRETE), "blue");
		assertLook(addon, "sedan", Map.of("Body", Material.WHITE_CONCRETE), "white");
		assertLook(addon, "van", Map.of("Body", Material.YELLOW_CONCRETE), "yellow");
		assertLook(addon, "police_cruiser",
		           Map.of("Body", Material.BLACK_CONCRETE, "Doors", Material.WHITE_CONCRETE), "black and white");
	}

	private static void assertLook(CarAddon addon, String id, Map<String, Material> paint, String colorName) {
		Car car = addon.getCar(id);
		assertEquals(id, car.getModel());
		assertEquals(paint, car.getPaint(), id);
		assertEquals(colorName, car.getColorName(), id);
	}

	@Test
	@DisplayName("bundledCarsYml: the police cruiser is 0.1 faster than the sports car, handles as it does and burns no fuel, so a police car keeps up with a driver at full speed (F2)")
	void bundledCarsYml_cruiserIsALittleFasterThanTheSportsCar() throws Exception {
		CarAddon addon   = loadedAddon(bundledCarsYml());
		Car      sports  = addon.getCar("sports_car");
		Car      cruiser = addon.getCar("police_cruiser");

		assertEquals(0.8, sports.getMaxSpeed(), 1e-9);
		// a player's sports car measured about 0.85 on the sandbox; PoliceCarChaseTest (cop module) drives the chase with 0.9
		assertEquals(0.9, cruiser.getMaxSpeed(), 1e-9);
		assertEquals(sports.getAcceleration(), cruiser.getAcceleration(), 1e-9);
		assertEquals(sports.getDeceleration(), cruiser.getDeceleration(), 1e-9);
		assertEquals(sports.getTurnSpeed(), cruiser.getTurnSpeed(), 1e-9);
		assertFalse(cruiser.isFuelEnabled());
	}
}
