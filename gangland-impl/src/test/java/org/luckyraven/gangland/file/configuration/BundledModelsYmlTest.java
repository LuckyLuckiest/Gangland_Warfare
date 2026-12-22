package org.luckyraven.gangland.file.configuration;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("The shipped models.yml loads with no fault at all")
class BundledModelsYmlTest {

	/** Every shipped car model with its paint slots. */
	private static final Map<String, Set<String>> CARS = Map.of("sports_car", Set.of("Body"),
	                                                            "pickup_truck", Set.of("Body"),
	                                                            "sedan", Set.of("Body"),
	                                                            "van", Set.of("Body"),
	                                                            "police_cruiser", Set.of("Body", "Doors"));

	/** The most displays a car model may have: a street holds several cars, so they stay light for players. */
	private static final int CAR_DISPLAYS = 40;

	/** Every shipped helicopter model with the most displays it may have. */
	private static final Map<String, Integer> CHOPPERS = Map.of("police_chopper", 48, "heavy_chopper", 48,
	                                                            "scout_chopper", 30);

	@Test
	@DisplayName("a real ModelService reads every shipped model without an error or a warning")
	void shippedFile_loadsClean() throws Exception {
		FileHandler file = mock(FileHandler.class);
		try (Reader reader = new InputStreamReader(BundledModelsYmlTest.class.getResourceAsStream("/models.yml"),
		                                           StandardCharsets.UTF_8)) {
			ConfigReport report = new ConfigReport();
			when(file.getParsedDocument()).thenReturn(new ConfigParser().parse(null, reader, report));
			assertTrue(report.issues().isEmpty(), () -> "parse: " + report.issues());
		}

		ModelService service = new ModelService(mock(JavaPlugin.class));

		// The test classpath is Spigot 1.16.5, where the display API is absent: the service reports that once, on its
		// first load, and that is about the server, not the file.
		List<Fault> first = service.load(file, true);
		assertTrue(first.stream().allMatch(f -> "model.display.unavailable".equals(f.code())), () -> first.toString());

		List<Fault> second = service.load(file, true);
		assertEquals(List.of(), second);
		Set<String> ids = new HashSet<>(CARS.keySet());
		ids.addAll(CHOPPERS.keySet());
		for (String id : ids) {
			assertTrue(service.has(id), id);
			assertEquals(CARS.getOrDefault(id, Set.of()), service.paintSlots(id), id);
		}
		// the sofa was only ever furniture, which Gangland does not offer
		assertFalse(service.has("sofa"));
		assertEquals(ids, shippedModels().getKeys(false));
	}

	private static ConfigurationSection shippedModels() throws Exception {
		try (Reader reader = new InputStreamReader(BundledModelsYmlTest.class.getResourceAsStream("/models.yml"),
		                                           StandardCharsets.UTF_8)) {
			ConfigurationSection models = YamlConfiguration.loadConfiguration(reader).getConfigurationSection("Models");
			assertNotNull(models, "models.yml has a Models section");
			return models;
		}
	}

	/** The names a section's entries end up with: Mirror: true turns one name into name_Right and name_Left. */
	private static Set<String> mirrored(ConfigurationSection entries, String nameKey) {
		Set<String> names = new HashSet<>();
		for (String key : entries.getKeys(false)) {
			ConfigurationSection entry = entries.getConfigurationSection(key);
			String name = nameKey == null ? key : entry.getString(nameKey);
			if (name == null) {
				continue;
			}
			if (entry.getBoolean("Mirror")) {
				names.add(name + "_Right");
				names.add(name + "_Left");
			} else {
				names.add(name);
			}
		}
		return names;
	}

	@Test
	@DisplayName("SC-7: no shipped model has a Pack section, so nobody with the pack is shown carrier items")
	void shippedFile_hasNoPack() throws Exception {
		ConfigurationSection models = shippedModels();
		for (String id : models.getKeys(false)) {
			assertFalse(models.isSet(id + ".Pack"), id + " has a Pack section");
		}
	}

	/** How many displays a model is drawn with: Copies and Mirror multiply a part. */
	private static int displays(ConfigurationSection model) {
		ConfigurationSection built = model.getConfigurationSection("Built");
		return built.getKeys(false).stream()
		            .mapToInt(part -> built.getInt(part + ".Copies", 1) * (built.getBoolean(part + ".Mirror") ? 2 : 1))
		            .sum();
	}

	@Test
	@DisplayName("SC-7: every car model has a Body zone, its Tyre zones and its Tyre groups are the same four (CarModels.isTyre, the rider rule), and it has at most 40 displays")
	void cars_followTheCarRules() throws Exception {
		for (String id : CARS.keySet()) {
			ConfigurationSection car = shippedModels().getConfigurationSection(id);
			assertNotNull(car, id);
			Set<String> zones  = mirrored(car.getConfigurationSection("Zones"), null);
			Set<String> groups = mirrored(car.getConfigurationSection("Built"), "Group");

			assertTrue(zones.contains("Body"), () -> id + ": " + zones);
			Set<String> tyres = Set.of("Front_Tyre_Right", "Front_Tyre_Left", "Rear_Tyre_Right", "Rear_Tyre_Left");
			assertEquals(tyres, zones.stream().filter(zone -> zone.contains("Tyre")).collect(Collectors.toSet()), id);
			assertEquals(tyres, groups.stream().filter(group -> group.contains("Tyre")).collect(Collectors.toSet()), id);
			assertTrue(displays(car) <= CAR_DISPLAYS, () -> id + " has " + displays(car) + " displays");
		}
	}

	@Test
	@DisplayName("every helicopter model has a hitbox, a Cabin and a Tail zone, a zone per rotor group, and stays in its display limit")
	void choppers_followTheChopperRules() throws Exception {
		for (Map.Entry<String, Integer> entry : CHOPPERS.entrySet()) {
			String               id      = entry.getKey();
			ConfigurationSection chopper = shippedModels().getConfigurationSection(id);
			assertNotNull(chopper, id);
			Set<String> zones = mirrored(chopper.getConfigurationSection("Zones"), null);

			assertFalse(chopper.getConfigurationSection("Hitboxes").getKeys(false).isEmpty(), id);
			assertTrue(zones.containsAll(Set.of("Cabin", "Tail")), () -> id + ": " + zones);
			assertTrue(zones.containsAll(mirrored(chopper.getConfigurationSection("Built"), "Group")),
			           () -> id + ": " + zones);
			assertTrue(displays(chopper) <= entry.getValue(), () -> id + " has " + displays(chopper) + " displays");
		}
	}

	@Test
	@DisplayName("every part in a car's body color, and no other part, is in the paint slot Body, so a color leaves none of the old one behind")
	void cars_everyBodyColoredPartIsPainted() throws Exception {
		for (String id : CARS.keySet()) {
			ConfigurationSection built = shippedModels().getConfigurationSection(id + ".Built");
			assertNotNull(built, id);
			String color = built.getString("Body.Material");
			for (String part : built.getKeys(false)) {
				assertEquals(color.equals(built.getString(part + ".Material")), "Body".equals(built.getString(part + ".Paint")),
				             id + "." + part);
			}
		}
	}
}
