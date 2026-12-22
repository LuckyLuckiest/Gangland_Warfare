package org.luckyraven.gangland.gadget.config;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.PaletteColor;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GadgetSettings")
class GadgetSettingsTest {

	private YamlConfiguration module;
	private YamlConfiguration legacy;
	private GadgetSettings    settings;

	@BeforeEach
	void setUp() throws Exception {
		module = new YamlConfiguration();
		try (Reader reader = new InputStreamReader(
				getClass().getResourceAsStream("/gadget/gadget_settings.yml"), StandardCharsets.UTF_8)) {
			module.load(reader);
		}
		legacy = new YamlConfiguration();

		FileHandler moduleFile = mock(FileHandler.class);
		when(moduleFile.getFileConfiguration()).thenReturn(module);
		when(moduleFile.getDirectory()).thenReturn("gadget/gadget_settings");
		when(moduleFile.getFileType()).thenReturn(".yml");

		FileHandler legacyFile = mock(FileHandler.class);
		when(legacyFile.getFileConfiguration()).thenReturn(legacy);

		FileManager fileManager = mock(FileManager.class);
		when(fileManager.getFile("settings")).thenReturn(legacyFile);

		settings = new GadgetSettings(moduleFile, fileManager);
	}

	@Test
	@DisplayName("the shipped gadget_settings.yml carries the old code defaults")
	void shippedDefaults() {
		settings.initialize();

		assertEquals(20, settings.getJetpackThrustRampTicks());
		assertEquals(0.022, settings.getJetpackDescentAccel());
		assertEquals(-0.5, settings.getJetpackMaxDescentSpeed());
		assertEquals(0.03, settings.getJetpackHorizInfluence());
		assertEquals(0.25, settings.getJetpackMaxHorizSpeed());
		assertEquals(0.5, settings.getCarReverseSpeedRatio());
		assertEquals(3.0, settings.getCarHardBrakeMultiplier());
		assertEquals(1, settings.getCarFuelConsumePerTick());
		assertEquals("Mechanic", settings.getGarageMechanicName());
	}

	@Test
	@DisplayName("a customised settings.yml value wins while the module file holds the default")
	void legacyWins() {
		legacy.set("Gadgets.Jetpack.Thrust_Ramp_Ticks", 40);
		legacy.set("Gadgets.Car.Hard_Brake_Multiplier", 5.0);

		settings.initialize();

		assertEquals(40, settings.getJetpackThrustRampTicks());
		assertEquals(5.0, settings.getCarHardBrakeMultiplier());
		assertEquals(0.5, settings.getCarReverseSpeedRatio());
	}

	@Test
	@DisplayName("a customised module value wins over settings.yml")
	void moduleWins() {
		module.set("Gadgets.Jetpack.Thrust_Ramp_Ticks", 10);
		legacy.set("Gadgets.Jetpack.Thrust_Ramp_Ticks", 40);

		settings.initialize();

		assertEquals(10, settings.getJetpackThrustRampTicks());
	}

	@Test
	@DisplayName("cornerKnobs_defaultsAndClamp: missing keys -> 0.3 and 45.0; angle 5 -> 10, 120 -> 90; speed -1 -> off")
	void cornerKnobs_defaultsAndClamp() {
		module.set("Gadgets.Car.Npc_Corner_Speed", null);
		module.set("Gadgets.Car.Npc_Corner_Angle", null);
		settings.initialize();

		assertEquals(0.3, settings.getNpcCornerSpeed(), 1e-12, "a file without the key keeps the default");
		assertEquals(45.0, settings.getNpcCornerAngle(), 1e-12, "a file without the key keeps the default");

		module.set("Gadgets.Car.Npc_Corner_Angle", 5.0);
		settings.initialize();
		assertEquals(10.0, settings.getNpcCornerAngle(), 1e-12, "angle clamped up to 10");

		module.set("Gadgets.Car.Npc_Corner_Angle", 120.0);
		settings.initialize();
		assertEquals(90.0, settings.getNpcCornerAngle(), 1e-12, "angle clamped down to 90");

		module.set("Gadgets.Car.Npc_Corner_Angle", 30.0);
		module.set("Gadgets.Car.Npc_Corner_Speed", -1.0);
		settings.initialize();
		assertTrue(settings.getNpcCornerSpeed() <= 0.0, "a negative speed switches the cap off");
		assertEquals(30.0, settings.getNpcCornerAngle(), 1e-12, "an in-range angle is kept");

		module.set("Gadgets.Car.Npc_Corner_Speed", 0.45);
		settings.initialize();
		assertEquals(0.45, settings.getNpcCornerSpeed(), 1e-12, "a configured speed is kept");
	}

	@Test
	@DisplayName("cornerKnobs_shippedYmlCarriesThem: both keys under Gadgets.Car with the defaults, each after a plain-words comment")
	void cornerKnobs_shippedYmlCarriesThem() throws Exception {
		assertEquals(0.3, module.getDouble("Gadgets.Car.Npc_Corner_Speed", -1.0), 1e-12);
		assertEquals(45.0, module.getDouble("Gadgets.Car.Npc_Corner_Angle", -1.0), 1e-12);

		settings.initialize();
		assertEquals(0.3, settings.getNpcCornerSpeed(), 1e-12);
		assertEquals(45.0, settings.getNpcCornerAngle(), 1e-12);

		String text;
		try (Reader reader = new InputStreamReader(getClass().getResourceAsStream("/gadget/gadget_settings.yml"),
		                                           StandardCharsets.UTF_8)) {
			text = new java.io.BufferedReader(reader).lines().collect(java.util.stream.Collectors.joining("\n"));
		}
		List<String> lines = List.of(text.split("\n"));
		for (String key : List.of("Npc_Corner_Speed:", "Npc_Corner_Angle:")) {
			int index = -1;
			for (int i = 0; i < lines.size(); i++) {
				if (lines.get(i).trim().startsWith(key)) {
					index = i;
				}
			}
			assertTrue(index > 0, key + " is in the file");
			assertTrue(lines.get(index - 1).trim().startsWith("#"), key + " has a comment line above it");
		}
		assertTrue(text.contains("6 blocks per second"), "the speed comment says what 0.3 means");
		assertTrue(text.contains("police"), "the comment says only NPC-driven cars (police cars) use it");
	}

	@Test
	@DisplayName("cornerKnobs_reloadPicksUpNewValues: initialize() again re-reads the module file")
	void cornerKnobs_reloadPicksUpNewValues() {
		settings.initialize();
		module.set("Gadgets.Car.Npc_Corner_Speed", 0.5);
		module.set("Gadgets.Car.Npc_Corner_Angle", 60.0);

		settings.initialize();

		assertEquals(0.5, settings.getNpcCornerSpeed(), 1e-12);
		assertEquals(60.0, settings.getNpcCornerAngle(), 1e-12);
	}


	@Test
	@DisplayName("palette: ships the sixteen concrete colors, and a file from before the block has the same ones")
	void palette_shippedIsTheDefault() {
		settings.initialize();
		Map<String, PaletteColor> shipped = settings.getGaragePalette();
		assertEquals(16, shipped.size());
		assertEquals(new PaletteColor("light_blue", "light blue", Material.LIGHT_BLUE_CONCRETE, null),
		             shipped.get("light_blue"));

		module.set("Garage", null);
		settings.initialize();
		assertEquals(shipped, settings.getGaragePalette());
	}

	@Test
	@DisplayName("palette: Name falls back to the id, Price is optional and never negative, a bad Material leaves the color out")
	void palette_reads() {
		module.set("Garage.Palette", null);
		module.set("Garage.Palette.sky.Material", "light_blue_concrete");
		module.set("Garage.Palette.sky.Price", 250);
		module.set("Garage.Palette.gold.Name", "golden");
		module.set("Garage.Palette.gold.Material", "GOLD_BLOCK");
		module.set("Garage.Palette.gold.Price", -5);
		module.set("Garage.Palette.none.Material", "NO_SUCH_THING");
		module.set("Garage.Palette.air.Material", "AIR");

		settings.initialize();

		assertEquals(List.of(new PaletteColor("sky", "sky", Material.LIGHT_BLUE_CONCRETE, 250.0),
		                     new PaletteColor("gold", "golden", Material.GOLD_BLOCK, null)),
		             List.copyOf(settings.getGaragePalette().values()));
	}

	@Test
	@DisplayName("garage prices: shipped as the code defaults, zero is allowed")
	void garagePrices_read() {
		assertEquals(500.0, module.getDouble("Garage.Repaint.Price", -1));
		assertEquals(2.0, module.getDouble("Garage.Repair.Price_Per_Point", -1));
		assertEquals(150.0, module.getDouble("Garage.Tyres.Price", -1));
		settings.initialize();
		assertPrices(500.0, 2.0, 150.0);

		module.set("Garage", null);
		settings.initialize();
		assertPrices(500.0, 2.0, 150.0);

		module.set("Garage.Repaint.Price", 0);
		module.set("Garage.Repair.Price_Per_Point", 0.25);
		module.set("Garage.Tyres.Price", 1_000);
		settings.initialize();
		assertPrices(0.0, 0.25, 1_000.0);
	}

	@Test
	@DisplayName("garage prices: a negative, a non-number and an infinite one are the default")
	void garagePrices_broken() {
		module.set("Garage.Repaint.Price", -1);
		module.set("Garage.Repair.Price_Per_Point", "cheap");
		module.set("Garage.Tyres.Price", Double.POSITIVE_INFINITY);

		settings.initialize();

		assertPrices(500.0, 2.0, 150.0);
	}

	private void assertPrices(double repaint, double perPoint, double tyre) {
		assertEquals(repaint, settings.getGarageRepaintPrice());
		assertEquals(perPoint, settings.getGarageRepairPrice());
		assertEquals(tyre, settings.getGarageTyrePrice());
	}
}
