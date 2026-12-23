package org.luckyraven.gangland.copsncrooks.command.jail;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailExitService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawner;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 O-03 (P-O03-3, D-08, D-22): {@code /glw jail setexit <id>} places two cop spawners beside the exit for a
 * station linked to that jail that has none, never inside a CELLS volume; the global form places none.
 *
 * <p>The world is flat: solid up to y 63, air above, so a standable spot at the exit's level has feet at y 64. The code
 * under test must read blocks with {@code World.getBlockAt(int, int, int)} and judge them with
 * {@code Block.isPassable()} (feet and head passable, block below not passable).
 */
@SuppressWarnings("unchecked")
@DisplayName("jail setexit <id> - spawners beside the exit")
class JailSetExitSpawnersTest {

	private static final int JAIL_ID = 4;

	private BukkitStatics   bukkit;
	private JailTestSupport support;
	private JailRegistry    jails;
	private JailExitService exitService;
	private CommandMessages messages;
	private StationRegistry stations;
	private CopSpawnManager spawns;
	private Player          player;
	private Argument        setExit;
	/** Columns {@code (x, z)} the flat world is solid in for every y: a wall. */
	private IntPredicate    wallAtX = x -> false;
	/** Extra solid height at x: the floor top for that column when it differs from 63. */
	private final java.util.Map<Integer, Integer> floorTop = new java.util.HashMap<>();

	@BeforeEach
	void setUp() {
		bukkit      = BukkitStatics.install();
		support     = new JailTestSupport();
		jails       = new JailRegistry();
		jails.setJailLocation(JAIL_ID, support.at(100, 64, 100), 4);
		exitService = mock(JailExitService.class);
		messages    = mock(CommandMessages.class);
		stations    = new StationRegistry(mock(IRepository.class));
		spawns      = mock(CopSpawnManager.class);
		player      = mock(Player.class);

		when(messages.format(any(), anyMap())).thenAnswer(call -> call.getArgument(0).toString());
		// the real manager hands out ids 1, 2, ... from its public ID counter; assignStation reads it
		doAnswer(call -> {
			spawns.ID++;
			return null;
		}).when(spawns).setSpawnerLocation(any(Location.class));
		when(spawns.spawnersOf(anyInt())).thenReturn(List.of());

		Block air   = mock(Block.class);
		Block solid = mock(Block.class);
		when(air.isPassable()).thenReturn(true);
		when(solid.isPassable()).thenReturn(false);
		when(support.world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(call -> {
			int x = call.getArgument(0);
			int y = call.getArgument(1);
			if (wallAtX.test(x)) return solid;
			return y <= floorTop.getOrDefault(x, 63) ? solid : air;
		});
		when(support.world.getBlockAt(any(Location.class))).thenAnswer(call -> {
			Location at = call.getArgument(0);
			return support.world.getBlockAt(at.getBlockX(), at.getBlockY(), at.getBlockZ());
		});

		setExit = new JailSetExitCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), jails, exitService,
		                                 messages, stations, spawns, support.volumes);
		when(player.getLocation()).thenReturn(new Location(support.world, 0, 64, 0, 0f, 0f));
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private Station linkedStation(String name) {
		Station station = stations.create(name, support.at(100, 64, 100));
		assertNotNull(station);
		stations.linkJail(station.getId(), JAIL_ID);
		return station;
	}

	private void runWithId() {
		Argument idArg = setExit.getNode().getChildren().get(0).getData();
		idArg.getAction().accept(idArg, player, new String[]{"jail", "setexit", String.valueOf(JAIL_ID)});
	}

	private List<Location> placed(int times) {
		ArgumentCaptor<Location> captor = ArgumentCaptor.forClass(Location.class);
		verify(spawns, times(times)).setSpawnerLocation(captor.capture());
		return new ArrayList<>(captor.getAllValues());
	}

	@Test
	@DisplayName("a linked station without spawners gets two, 2 blocks left and right of the exit, joined to it")
	void setexitWithId_linkedStationWithoutSpawners_placesTwoBesideTheExit() {
		Station station = linkedStation("Downtown");

		runWithId();

		List<Location> spots = placed(2);
		List<Integer> xs = spots.stream().map(Location::getBlockX).sorted().toList();
		assertEquals(List.of(-2, 2), xs);
		spots.forEach(spot -> {
			assertEquals(64, spot.getBlockY());
			assertEquals(0, spot.getBlockZ());
		});
		verify(exitService).setExit(JAIL_ID, player.getLocation());
		verify(spawns).assignStation(1, station.getId());
		verify(spawns).assignStation(2, station.getId());
		verify(messages).format(CommandMessages.Key.JAIL_EXIT_SPAWNERS, Map.of("count", "2", "station", "Downtown"));
		verify(player).sendMessage(CommandMessages.Key.JAIL_EXIT_SPAWNERS.toString());
	}

	@Test
	@DisplayName("a side spot one block up (a step) is used at the higher level")
	void stepUp_isUsed() {
		linkedStation("Downtown");
		floorTop.put(2, 64);

		runWithId();

		List<Location> spots = placed(2);
		Location right = spots.stream().filter(spot -> spot.getBlockX() == 2).findFirst().orElseThrow();
		assertEquals(65, right.getBlockY());
	}

	@Test
	@DisplayName("a side spot inside a CELLS volume is not used: that spawner goes on the exit, none lands in the cells")
	void candidateInsideCells_isSkipped() {
		linkedStation("Downtown");
		support.volumes.save(JAIL_ID, JailVolumes.Part.CELLS, support.at(-6, 60, -3), support.at(-1, 70, 3));

		runWithId();

		List<Location> spots = placed(2);
		assertEquals(List.of(0, 2), spots.stream().map(Location::getBlockX).sorted().toList());
		for (Location spot : spots) {
			assertFalse(support.volumes.contains(JAIL_ID, JailVolumes.Part.CELLS, spot), "spawner in the cells: " + spot);
		}
	}

	@Test
	@DisplayName("a CELLS volume of another jail is avoided too")
	void candidateInsideAnotherJailsCells_isSkipped() {
		linkedStation("Downtown");
		jails.setJailLocation(9, support.at(-100, 64, 0), 4);
		support.volumes.save(9, JailVolumes.Part.CELLS, support.at(1, 60, -3), support.at(6, 70, 3));

		runWithId();

		for (Location spot : placed(2)) {
			assertFalse(support.volumes.contains(9, JailVolumes.Part.CELLS, spot), "spawner in jail 9's cells");
		}
	}

	@Test
	@DisplayName("no standable side spot at all: both spawners go on the exit itself")
	void noStandableSpot_fallsBackToTheExit() {
		linkedStation("Downtown");
		wallAtX = x -> x == -2 || x == 2;

		runWithId();

		List<Location> spots = placed(2);
		spots.forEach(spot -> {
			assertEquals(0, spot.getBlockX());
			assertEquals(64, spot.getBlockY());
			assertEquals(0, spot.getBlockZ());
		});
	}

	@Test
	@DisplayName("the exit's facing decides the sides: yaw 90 puts them on the z axis")
	void yaw90_sidesAreOnTheZAxis() {
		linkedStation("Downtown");
		when(player.getLocation()).thenReturn(new Location(support.world, 0, 64, 0, 90f, 0f));

		runWithId();

		List<Location> spots = placed(2);
		assertEquals(List.of(-2, 2), spots.stream().map(Location::getBlockZ).sorted().toList());
		spots.forEach(spot -> assertEquals(0, spot.getBlockX()));
	}

	@Test
	@DisplayName("a side spot one block down (a step down, dy -1) is used at the lower level")
	void stepDown_isUsed() {
		linkedStation("Downtown");
		floorTop.put(2, 62);

		runWithId();

		List<Location> spots = placed(2);
		Location right = spots.stream().filter(spot -> spot.getBlockX() == 2).findFirst().orElseThrow();
		assertEquals(63, right.getBlockY());
		Location left = spots.stream().filter(spot -> spot.getBlockX() == -2).findFirst().orElseThrow();
		assertEquals(64, left.getBlockY());
	}

	@Test
	@DisplayName("the debug line 'EXIT_SPAWNERS jail=<id> station=<sid> placed=<n> at=<x,y,z;x,y,z>' is logged once (sandbox rows grep it)")
	void placement_isLoggedAtDebug() {
		Station station = linkedStation("Downtown");

		try (RecordLogCapture capture = new RecordLogCapture(JailSetExitCommand.class)) {
			runWithId();

			List<String> lines = capture.lines("EXIT_SPAWNERS");
			assertEquals(1, lines.size(), lines.toString());
			String prefix = "EXIT_SPAWNERS jail=" + JAIL_ID + " station=" + station.getId() + " placed=2 at=";
			assertTrue(lines.get(0).startsWith(prefix), lines.get(0));
			List<String> at = new ArrayList<>(List.of(lines.get(0).substring(prefix.length()).split(";")));
			java.util.Collections.sort(at);
			assertEquals(List.of("-2,64,0", "2,64,0"), at, lines.get(0));
		}
	}

	@Test
	@DisplayName("no EXIT_SPAWNERS line when nothing was placed (station already has spawners)")
	void noPlacement_isNotLogged() {
		linkedStation("Downtown");
		when(spawns.spawnersOf(anyInt())).thenReturn(List.of(mock(CopSpawner.class)));

		try (RecordLogCapture capture = new RecordLogCapture(JailSetExitCommand.class)) {
			runWithId();

			assertTrue(capture.lines("EXIT_SPAWNERS").isEmpty());
		}
	}

	@Test
	@DisplayName("a station that already has a spawner is left alone")
	void stationAlreadyHasSpawners_noneAdded() {
		Station station = linkedStation("Downtown");
		when(spawns.spawnersOf(station.getId())).thenReturn(List.of(mock(CopSpawner.class)));

		runWithId();

		verify(spawns, never()).setSpawnerLocation(any());
		verify(spawns, never()).assignStation(anyInt(), any());
		verify(messages, never()).format(org.mockito.ArgumentMatchers.eq(CommandMessages.Key.JAIL_EXIT_SPAWNERS), anyMap());
		verify(exitService).setExit(JAIL_ID, player.getLocation());
	}

	@Test
	@DisplayName("no station links to the jail: the exit is set and no spawner is placed")
	void noLinkedStation_noSpawners() {
		stations.create("Elsewhere", support.at(1, 64, 1)); // not linked

		runWithId();

		verify(spawns, never()).setSpawnerLocation(any());
		verify(exitService).setExit(JAIL_ID, player.getLocation());
	}

	@Test
	@DisplayName("two linked stations without spawners: only the first (lowest id) gets the pair")
	void twoStations_onlyTheFirstGetsSpawners() {
		Station first = linkedStation("Downtown");
		linkedStation("Uptown");

		runWithId();

		placed(2);
		verify(spawns, times(2)).assignStation(anyInt(), org.mockito.ArgumentMatchers.eq(first.getId()));
		verify(spawns, times(2)).assignStation(anyInt(), any());
	}

	@Test
	@DisplayName("a station linked to another jail is not served")
	void stationLinkedToAnotherJail_isIgnored() {
		Station other = stations.create("Other", support.at(1, 64, 1));
		assertNotNull(other);
		stations.linkJail(other.getId(), JAIL_ID + 1);

		runWithId();

		verify(spawns, never()).setSpawnerLocation(any());
	}

	@Test
	@DisplayName("the global form (no id) sets the global exit and places no spawner (D-22)")
	void globalSetexit_noSpawners() {
		linkedStation("Downtown");

		setExit.getAction().accept(setExit, player, new String[]{"jail", "setexit"});

		verify(exitService).setGlobalExit(player.getLocation());
		verify(spawns, never()).setSpawnerLocation(any());
		assertTrue(spawns.ID == 0);
	}

	@Test
	@DisplayName("an unknown jail id changes nothing: no exit, no spawner")
	void unknownJail_changesNothing() {
		Argument idArg = setExit.getNode().getChildren().get(0).getData();

		idArg.getAction().accept(idArg, player, new String[]{"jail", "setexit", "77"});

		verify(exitService, never()).setExit(anyInt(), any());
		verify(spawns, never()).setSpawnerLocation(any());
	}
}
