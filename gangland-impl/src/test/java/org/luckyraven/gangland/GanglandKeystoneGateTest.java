package org.luckyraven.gangland;

import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.gangland.util.KeystoneFloor;
import org.mockito.MockedConstruction;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase H23 (T-19, T-28, T-42): Gangland 0.25.0 stores item tags through Keystone 2.0.0, so it refuses a Keystone whose
 * major is below 2 or unreadable, before anything Keystone 1.x lacks runs, with the line the upgrade guide quotes, and
 * still disables cleanly afterwards. NBTAPI is no longer a dependency. Mirrors Bartizan's BartizanKeystoneGateTest.
 */
@DisplayName("Gangland - Keystone 2 version gate (H23)")
class GanglandKeystoneGateTest {

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"1.17.1", "1.13.0", "abc", "", "dev", "v2.0.0", "v1.17.1"})
	@DisplayName("refuses Keystone 1.x and an unreadable version before the context, and disables cleanly")
	void refusesOldOrUnreadableKeystone(String keystoneVersion) {
		Gangland      gangland      = mockGangland(keystoneVersion);
		PluginManager pluginManager = gangland.getServer().getPluginManager();

		try (MockedConstruction<GanglandContext> contexts = mockConstruction(GanglandContext.class)) {
			gangland.onEnable();

			assertTrue(contexts.constructed().isEmpty(), "nothing past the gate may run");
		}

		verify(pluginManager).disablePlugin(gangland);
		assertDoesNotThrow(gangland::onDisable);
	}

	@ParameterizedTest
	@ValueSource(strings = {"2.0.0", "2.0.0-SNAPSHOT", "2.1.3", "10.0.0"})
	@DisplayName("passes Keystone 2.0.0 and newer on to the context")
	void acceptsKeystoneTwo(String keystoneVersion) {
		Gangland      gangland      = mockGangland(keystoneVersion);
		PluginManager pluginManager = gangland.getServer().getPluginManager();

		try (MockedConstruction<GanglandContext> contexts = mockConstruction(GanglandContext.class, (ctx, c) -> {
			throw new IllegalStateException("past the gate");
		})) {
			assertThrows(RuntimeException.class, gangland::onEnable);
		}

		verify(pluginManager, never()).disablePlugin(gangland);
	}

	@Test
	@DisplayName("the refusal is the one line the upgrade guide quotes")
	void refusalLine() {
		assertEquals("Gangland 0.26.0 needs Keystone 2.1.0 or newer, found 1.17.1. It stays disabled.",
		             KeystoneFloor.refusal("0.26.0", "1.17.1", "2.1.0"));
		assertEquals("Gangland 0.26.0 needs Keystone 2.1.0 or newer, found none. It stays disabled.",
		             KeystoneFloor.refusal("0.26.0", null, "2.1.0"));
		assertEquals("Gangland 0.26.0 needs Keystone 2.0.0 or newer, found 1.17.1. It stays disabled.",
		             KeystoneFloor.refusal("0.26.0", "1.17.1", null), "a jar whose floor cannot be read");
		assertNull(KeystoneFloor.refusal("0.26.0", "2.0.0", "2.1.0"), "the floor check that follows refuses it");
	}

	@Test
	@DisplayName("plugin.yml depends on Keystone and no longer on NBTAPI")
	void descriptorDropsNbtApi() throws Exception {
		try (InputStream in = Gangland.class.getClassLoader().getResourceAsStream("plugin.yml")) {
			assertNotNull(in);
			YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
					new InputStreamReader(in, StandardCharsets.UTF_8));

			assertEquals(List.of("Keystone"), yaml.getStringList("depend"));
			assertFalse(yaml.getStringList("softdepend").contains("NBTAPI"));
		}
	}

	@Test
	@DisplayName("no source or pom names NBTAPI's de.tr7zw packages")
	void noNbtApiReferences() throws Exception {
		Path root = Path.of(System.getProperty("user.dir")).getParent();
		try (Stream<Path> files = Files.walk(root)) {
			List<Path> hits = files.filter(p -> !p.toString().contains("target"))
			                       .filter(p -> p.toString().endsWith(".java") || p.toString().endsWith("pom.xml"))
			                       .filter(p -> !p.getFileName().toString().equals("GanglandKeystoneGateTest.java"))
			                       .filter(p -> {
				                       try {
					                       return Files.readString(p).contains("de.tr7zw");
				                       } catch (Exception e) {
					                       return false;
				                       }
			                       })
			                       .toList();
			assertTrue(hits.isEmpty(), "files naming de.tr7zw: " + hits);
		}
	}

	private static Gangland mockGangland(String keystoneVersion) {
		Gangland gangland = mock(Gangland.class);
		doCallRealMethod().when(gangland).onEnable();
		doCallRealMethod().when(gangland).onDisable();

		Server          server          = mock(Server.class);
		PluginManager   pluginManager   = mock(PluginManager.class);
		ServicesManager servicesManager = mock(ServicesManager.class);
		when(server.getPluginManager()).thenReturn(pluginManager);
		when(server.getServicesManager()).thenReturn(servicesManager);
		when(gangland.getServer()).thenReturn(server);
		when(gangland.getDescription()).thenReturn(
				new PluginDescriptionFile("Gangland_Warfare", "0.25.0", "org.luckyraven.gangland.Gangland"));

		if (keystoneVersion != null) {
			Plugin keystone = mock(Plugin.class);
			when(keystone.getDescription()).thenReturn(
					new PluginDescriptionFile("Keystone", keystoneVersion, "org.luckyraven.keystone.KeystonePlugin"));
			when(pluginManager.getPlugin("Keystone")).thenReturn(keystone);
		}
		return gangland;
	}
}
