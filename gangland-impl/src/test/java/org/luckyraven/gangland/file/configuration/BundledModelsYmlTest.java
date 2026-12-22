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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("The shipped models.yml loads with no fault at all")
class BundledModelsYmlTest {

	@Test
	@DisplayName("a real ModelService reads police_chopper and sports_car without an error or a warning")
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
		assertTrue(service.has("police_chopper"));
		assertTrue(service.has("sports_car"));
		assertEquals(Set.of("Body"), service.paintSlots("sports_car"));
		// the sofa was only ever furniture, which Gangland does not offer
		assertFalse(service.has("sofa"));
		assertEquals(Set.of("police_chopper", "sports_car"), shippedModels().getKeys(false));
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

	@Test
	@DisplayName("SC-7: sports_car has a Body zone and every Tyre zone is one of its groups (CarModels.isTyre, the rider rule)")
	void sportsCar_zonesMatchTheCarRules() throws Exception {
		ConfigurationSection car   = shippedModels().getConfigurationSection("sports_car");
		Set<String>          zones = mirrored(car.getConfigurationSection("Zones"), null);
		Set<String>          groups = mirrored(car.getConfigurationSection("Built"), "Group");

		assertTrue(zones.contains("Body"), zones::toString);
		List<String> tyres = zones.stream().filter(zone -> zone.contains("Tyre")).sorted().toList();
		assertFalse(tyres.isEmpty(), zones::toString);
		for (String tyre : tyres) {
			assertTrue(groups.contains(tyre), () -> tyre + " is a zone but not a group: " + groups);
		}
	}

	@Test
	@DisplayName("sports_car: every red part is in the paint slot Body and no other part is, so a colour leaves no red behind")
	void sportsCar_everyRedPartIsPainted() throws Exception {
		ConfigurationSection built = shippedModels().getConfigurationSection("sports_car.Built");
		for (String part : built.getKeys(false)) {
			boolean red = "RED_CONCRETE".equals(built.getString(part + ".Material"));
			assertEquals(red ? "Body" : null, built.getString(part + ".Paint"), part);
		}
	}
}
