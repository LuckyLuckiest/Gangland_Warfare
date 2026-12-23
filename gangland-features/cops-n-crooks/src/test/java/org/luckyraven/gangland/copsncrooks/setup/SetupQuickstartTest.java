package org.luckyraven.gangland.copsncrooks.setup;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.command.cops.setup.SetupCommand;
import org.luckyraven.gangland.copsncrooks.command.jail.JailCreateCommand;
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.npc.police.config.DispatchSettings;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.setup.SetupMessages.Key;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 O-03 (P-O03-1, P-O03-2): {@code /glw cop setup quickstart <name...>} builds the jail, the station and the
 * link in one step and refuses atomically. Also pins the shipped strings and the commands.json row.
 */
@DisplayName("cop setup quickstart")
class SetupQuickstartTest {

	@TempDir(cleanup = CleanupMode.NEVER)
	Path tempDir;

	private SetupFixture fx;
	private Player       admin;

	@BeforeAll
	static void primeMessageStatics() throws ReflectiveOperationException {
		RecordFixture.primeMessageStatics();
	}

	@BeforeEach
	void setUp() throws IOException {
		fx    = new SetupFixture(tempDir);
		admin = fx.admin(); // stands at (5, 64, 5) of "world"
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	@Test
	@DisplayName("empty registries: one jail at the player with Max_Capacity, a station of that name at the same spot, linked")
	void quickstart_createsJailStationAndLink() {
		fx.commands.quickstart(admin, "Downtown");

		assertEquals(1, fx.jails.getCells().size());
		Jail jail = fx.jails.getCells().get(0);
		assertEquals(5.0, jail.getLocation().getX());
		assertEquals(64.0, jail.getLocation().getY());
		assertEquals(5.0, jail.getLocation().getZ());
		assertEquals(SetupFixture.JAIL_CAPACITY, jail.getMaxCapacity());

		Station station = fx.stations.byName("Downtown");
		assertNotNull(station);
		assertEquals(1, fx.stations.all().size());
		assertEquals(5.0, station.getX());
		assertEquals(5.0, station.getZ());
		assertEquals(jail.getId(), station.getJailId());

		String done = fx.text(Key.QUICKSTART_DONE, Map.of("jail", String.valueOf(jail.getId()), "name", "Downtown",
		                                                  "station", String.valueOf(station.getId())));
		verify(admin).sendMessage(done);
		assertTrue(done.contains("/glw jail setexit " + jail.getId()), done);
	}

	@Test
	@DisplayName("a spawner within Station_Radius joins the new station, as a station save does")
	void quickstart_joinsNearbySpawners() {
		when(fx.spawns.assignNearby(any(Station.class), anyDouble())).thenReturn(1);

		fx.commands.quickstart(admin, "Downtown");

		Station station = fx.stations.byName("Downtown");
		assertNotNull(station);
		verify(fx.spawns).assignNearby(station, DispatchSettings.DEFAULT.stationRadius());
	}

	@Test
	@DisplayName("a jail 3 blocks away: refuses with Quickstart_Jail_Nearby and creates nothing")
	void quickstart_jailNearby_refusesAndCreatesNothing() {
		fx.jails.setJailLocation(30, fx.at(8, 64, 5), 4);

		fx.commands.quickstart(admin, "Downtown");

		verify(admin).sendMessage(fx.text(Key.QUICKSTART_JAIL_NEARBY, Map.of("blocks", "5")));
		assertEquals(1, fx.jails.getCells().size());
		assertTrue(fx.stations.all().isEmpty());
		verify(fx.spawns, never()).assignNearby(any(Station.class), anyDouble());
	}

	@Test
	@DisplayName("a jail at the same coordinates in another world is not nearby")
	void quickstart_jailInAnotherWorld_isNotNearby() {
		fx.jails.setJailLocation(30, new Location(SetupFixture.world("nether"), 5, 64, 5), 4);

		fx.commands.quickstart(admin, "Downtown");

		assertEquals(2, fx.jails.getCells().size());
		assertNotNull(fx.stations.byName("Downtown"));
	}

	@Test
	@DisplayName("a taken station name refuses with the shipped duplicate line and creates no jail")
	void quickstart_duplicateName_refusesAndCreatesNothing() {
		fx.stations.create("Downtown", fx.at(50, 64, 50));

		fx.commands.quickstart(admin, "downtown");

		verify(admin).sendMessage(fx.text(Key.STATION_DUPLICATE, Map.of("name", "downtown")));
		assertTrue(fx.jails.getCells().isEmpty());
		assertEquals(1, fx.stations.all().size());
	}

	@Test
	@DisplayName("a blank name refuses with Quickstart_Name_Missing and creates nothing")
	void quickstart_blankName_refuses() {
		fx.commands.quickstart(admin, "   ");

		verify(admin).sendMessage(fx.text(Key.QUICKSTART_NAME_MISSING));
		assertTrue(fx.jails.getCells().isEmpty());
		assertTrue(fx.stations.all().isEmpty());
	}

	// ---- the shared nearby rule (extracted from jail create) ----

	@Test
	@DisplayName("jailNearby: strictly under 5 blocks, same world only, a jail without a location never counts")
	void jailNearby_rule() {
		JailRegistry jails = new JailRegistry();
		jails.setJailLocation(1, fx.at(0, 64, 0), 4);

		assertTrue(JailCreateCommand.jailNearby(jails, fx.at(4.9, 64, 0), 5));
		assertFalse(JailCreateCommand.jailNearby(jails, fx.at(5, 64, 0), 5), "exactly 5 blocks is not nearby");
		assertFalse(JailCreateCommand.jailNearby(jails, new Location(SetupFixture.world("nether"), 1, 64, 0), 5));
		assertFalse(JailCreateCommand.jailNearby(new JailRegistry(), fx.at(0, 64, 0), 5));
	}

	// ---- the command node ----

	@Test
	@DisplayName("the quickstart node exists, takes a greedy name and runs for a permitted player")
	void node_runsForPermittedPlayer() {
		when(admin.hasPermission(SetupSelections.PERMISSION)).thenReturn(true);
		Argument quickstart = nodeOf(new SetupCommand(mock(org.bukkit.plugin.java.JavaPlugin.class), new Tree<>(),
		                                              mock(Argument.class), fx.commands), "quickstart");
		assertNotNull(quickstart, "no quickstart node under cop setup");
		Argument name = quickstart.getNode().getChildren().get(0).getData();

		name.getAction().accept(name, admin, new String[]{"cop", "setup", "quickstart", "Down", "town"});

		assertNotNull(fx.stations.byName("Down town"));
		assertEquals(1, fx.jails.getCells().size());
	}

	@Test
	@DisplayName("a sender without gangland.command.cop.setup is turned away and nothing is created")
	void node_permissionDenied() {
		when(admin.hasPermission(SetupSelections.PERMISSION)).thenReturn(false);
		Argument quickstart = nodeOf(new SetupCommand(mock(org.bukkit.plugin.java.JavaPlugin.class), new Tree<>(),
		                                              mock(Argument.class), fx.commands), "quickstart");
		assertNotNull(quickstart, "no quickstart node under cop setup");
		Argument name = quickstart.getNode().getChildren().get(0).getData();

		name.getAction().accept(name, admin, new String[]{"cop", "setup", "quickstart", "Downtown"});

		verify(admin).sendMessage(fx.text(Key.NO_PERMISSION));
		assertTrue(fx.jails.getCells().isEmpty());
		assertNull(fx.stations.byName("Downtown"));
	}

	@Test
	@DisplayName("the console is refused (player only): the not-player line, nothing is created")
	void node_consoleSender_refused() {
		CommandSender console = mock(CommandSender.class);
		when(console.hasPermission(SetupSelections.PERMISSION)).thenReturn(true);
		Argument quickstart = nodeOf(new SetupCommand(mock(org.bukkit.plugin.java.JavaPlugin.class), new Tree<>(),
		                                              mock(Argument.class), fx.commands), "quickstart");
		assertNotNull(quickstart, "no quickstart node under cop setup");
		Argument name = quickstart.getNode().getChildren().get(0).getData();

		name.getAction().accept(name, console, new String[]{"cop", "setup", "quickstart", "Downtown"});

		verify(console).sendMessage(fx.text(Key.NOT_PLAYER));
		assertTrue(fx.jails.getCells().isEmpty());
		assertNull(fx.stations.byName("Downtown"));
	}

	@Test
	@DisplayName("debug line 'QUICKSTART <name> jail=<id> station=<sid>' is logged once on success, none on a refusal")
	void quickstart_isLoggedAtDebug() {
		try (RecordLogCapture capture = new RecordLogCapture(SetupCommands.class)) {
			fx.commands.quickstart(admin, "   ");
			assertTrue(capture.lines("QUICKSTART").isEmpty(), "a refusal must not log QUICKSTART");

			fx.commands.quickstart(admin, "Downtown");

			Jail jail = fx.jails.getCells().get(0);
			Station station = fx.stations.byName("Downtown");
			assertNotNull(station);
			assertEquals(List.of("QUICKSTART Downtown jail=" + jail.getId() + " station=" + station.getId()),
			             capture.lines("QUICKSTART"));
		}
	}

	private static Argument nodeOf(SetupCommand setup, String word) {
		for (var child : setup.getNode().getChildren()) {
			if (java.util.Arrays.asList(child.getData().getArguments()).contains(word)) return child.getData();
		}
		return null;
	}

	// ---- shipped resources ----

	@Test
	@DisplayName("setup.yml ships the three quickstart lines with the same text as their in-code fallback")
	void setupYaml_shipsQuickstartKeys() throws IOException {
		YamlConfiguration yaml = load("/copsncrooks/setup.yml");

		for (Key key : new Key[]{Key.QUICKSTART_DONE, Key.QUICKSTART_JAIL_NEARBY, Key.QUICKSTART_NAME_MISSING}) {
			assertTrue(yaml.isString(key.path), key.path + " is missing from setup.yml");
			assertEquals(key.fallback, yaml.getString(key.path), key.path);
		}
	}

	@Test
	@DisplayName("commands.json carries cop_setup_quickstart with the agreed usage")
	void commandsJson_hasQuickstartEntry() throws IOException {
		try (InputStream in = SetupQuickstartTest.class.getResourceAsStream("/commands.json")) {
			assertNotNull(in, "commands.json is not on the classpath");
			JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8))
					.getAsJsonObject();

			assertTrue(root.has("cop_setup_quickstart"), "cop_setup_quickstart is missing from commands.json");
			JsonObject row = root.getAsJsonObject("cop_setup_quickstart");
			assertEquals("/glw cop setup quickstart <name>", row.get("usage").getAsString());
			assertFalse(row.get("description").getAsString().isBlank());
			assertTrue(root.has("cop_setup_save"), "an older entry vanished");
		}
	}

	private static YamlConfiguration load(String resource) throws IOException {
		try (InputStream in = SetupQuickstartTest.class.getResourceAsStream(resource)) {
			assertNotNull(in, resource + " is not on the classpath");
			return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
		}
	}
}
