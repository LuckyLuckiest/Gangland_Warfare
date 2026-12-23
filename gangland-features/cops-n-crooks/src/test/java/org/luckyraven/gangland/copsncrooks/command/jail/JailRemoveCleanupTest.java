package org.luckyraven.gangland.copsncrooks.command.jail;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.jail.JailExitRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailExitService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes.Part;
import org.luckyraven.gangland.copsncrooks.place.AdminRegion;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.InOrder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 (P-N05-4, T-1047, T-1238): {@code /glw jail remove <id>} takes the jail's volumes (the cells-restricted
 * companion included), its exit and its station links with it, and says what went.
 */
@SuppressWarnings("unchecked")
@DisplayName("jail remove <id> - cleanup")
class JailRemoveCleanupTest {

	private BukkitStatics   bukkit;
	private JailTestSupport support;
	private JailRegistry    jails;
	private JailService     jailService;
	private JailExitService exitService;
	private CommandMessages messages;
	private StationRegistry stations;
	private Player          player;
	private Argument        remove;

	@BeforeEach
	void setUp() {
		bukkit      = BukkitStatics.install();
		support     = new JailTestSupport();
		jails       = new JailRegistry();
		jailService = new JailService(jails, mock(IRepository.class));
		exitService = mock(JailExitService.class);
		messages    = mock(CommandMessages.class);
		stations    = new StationRegistry(mock(IRepository.class));
		player      = mock(Player.class);
		when(messages.format(any(), anyMap())).thenAnswer(call -> call.getArgument(0).toString());

		remove = new JailRemoveCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), jailService, jails,
		                               messages, support.volumes, exitService, stations);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private void run(int id) {
		Argument idArg = remove.getNode().getChildren().get(0).getData();
		idArg.getAction().accept(idArg, player, new String[]{"jail", "remove", String.valueOf(id)});
	}

	private Jail jail(int id) {
		return jails.setJailLocation(id, support.at(id * 10, 64, 0), 4);
	}

	private void fullVolumes(int id) {
		support.volumes.save(id, Part.CELLS, support.at(id * 10, 60, 0), support.at(id * 10 + 5, 70, 5));
		support.volumes.save(id, Part.QUARRY, support.at(id * 10, 60, 10), support.at(id * 10 + 5, 70, 15));
		support.volumes.save(id, Part.YARD, support.at(id * 10, 60, 20), support.at(id * 10 + 5, 70, 25));
	}

	private List<String> regionNames() {
		return support.regions.all().stream().map(AdminRegion::getName).toList();
	}

	@Test
	@DisplayName("jail 2 with cells, quarry, yard, restricted companion, an exit and two linked stations: all of it goes")
	void remove_dropsVolumesExitAndLinks() {
		jail(2);
		jail(3);
		fullVolumes(2);
		fullVolumes(3);
		Station a = stations.create("Downtown", support.at(1, 64, 1));
		Station b = stations.create("Uptown", support.at(2, 64, 2));
		Station other = stations.create("Harbour", support.at(3, 64, 3));
		stations.linkJail(a.getId(), 2);
		stations.linkJail(b.getId(), 2);
		stations.linkJail(other.getId(), 3);

		run(2);

		assertNull(jails.getJail(2));
		assertTrue(regionNames().stream().noneMatch(name -> name.startsWith("jail-2-")), regionNames().toString());
		assertEquals(4, regionNames().stream().filter(name -> name.startsWith("jail-3-")).count(), "jail 3 untouched");
		verify(exitService).removeExit(2);
		assertNull(a.getJailId());
		assertNull(b.getJailId());
		assertEquals(3, other.getJailId(), "a station of another jail keeps its link");

		InOrder order = inOrder(messages);
		order.verify(messages).format(CommandMessages.Key.JAIL_REMOVED, Map.of("id", "2"));
		order.verify(messages).format(CommandMessages.Key.JAIL_REMOVED_CLEANUP, Map.of("volumes", "4", "links", "2"));
		verify(player).sendMessage(CommandMessages.Key.JAIL_REMOVED_CLEANUP.toString());
	}

	@Test
	@DisplayName("after the removal no -restricted region of jail 2 is left: walking the old cells is no trespass")
	void removedJail_cellsNoLongerRestricted() {
		jail(2);
		fullVolumes(2);
		assertTrue(regionNames().contains("jail-2-cells-restricted"), "setup: the companion exists");

		run(2);

		assertTrue(support.regions.withTag("restricted").stream()
				           .noneMatch(region -> region.getName().startsWith("jail-2-")));
		assertTrue(support.regions.all().isEmpty(), regionNames().toString());
	}

	@Test
	@DisplayName("a jail with nothing to clean says zero volumes and zero links, and still removes the exit")
	void remove_jailWithoutExtras_reportsZeros() {
		jail(5);

		run(5);

		verify(exitService).removeExit(5);
		verify(messages).format(CommandMessages.Key.JAIL_REMOVED_CLEANUP, Map.of("volumes", "0", "links", "0"));
	}

	/** A command wired to a real exit service (real registry, mocked repository), so {@code hasExit} reads real state. */
	private Argument removeWithRealExits(JailExitService real) {
		return new JailRemoveCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), jailService, jails,
		                             messages, support.volumes, real, stations);
	}

	@Test
	@DisplayName("debug line 'JAIL removed <id> volumes=<n> exit=<bool> links=<n>' with a real exit set (sandbox rows grep it)")
	void removeIsLogged_withExit() {
		jail(2);
		fullVolumes(2);
		JailExitService real = new JailExitService(new JailExitRegistry(), mock(IRepository.class));
		real.setExit(2, support.at(20, 64, 0));
		Station a = stations.create("Downtown", support.at(1, 64, 1));
		Station b = stations.create("Uptown", support.at(2, 64, 2));
		stations.linkJail(a.getId(), 2);
		stations.linkJail(b.getId(), 2);
		Argument command = removeWithRealExits(real);

		try (RecordLogCapture capture = new RecordLogCapture(JailRemoveCommand.class)) {
			Argument idArg = command.getNode().getChildren().get(0).getData();
			idArg.getAction().accept(idArg, player, new String[]{"jail", "remove", "2"});

			assertEquals(List.of("JAIL removed 2 volumes=4 exit=true links=2"), capture.lines("JAIL removed"));
		}
		assertTrue(!real.hasExit(2), "the exit is gone after the removal");
	}

	@Test
	@DisplayName("the same line says exit=false when the jail had no exit of its own, and nothing is logged for an unknown jail")
	void removeIsLogged_withoutExit_andNotForUnknown() {
		jail(5);
		JailExitService real = new JailExitService(new JailExitRegistry(), mock(IRepository.class));
		Argument command = removeWithRealExits(real);

		try (RecordLogCapture capture = new RecordLogCapture(JailRemoveCommand.class)) {
			Argument idArg = command.getNode().getChildren().get(0).getData();
			idArg.getAction().accept(idArg, player, new String[]{"jail", "remove", "5"});
			idArg.getAction().accept(idArg, player, new String[]{"jail", "remove", "77"});

			assertEquals(List.of("JAIL removed 5 volumes=0 exit=false links=0"), capture.lines("JAIL removed"));
		}
	}

	@Test
	@DisplayName("an unknown jail id cleans nothing: volumes, exit and links of that id stay")
	void unknownJail_cleansNothing() {
		fullVolumes(8); // regions of a jail id that has no jail (an orphan from an older version)
		Station station = stations.create("Downtown", support.at(1, 64, 1));
		stations.linkJail(station.getId(), 8);

		run(8);

		assertEquals(4, support.regions.all().size());
		verify(exitService, never()).removeExit(anyInt());
		assertEquals(8, station.getJailId());
		verify(messages, never()).format(eq(CommandMessages.Key.JAIL_REMOVED_CLEANUP), anyMap());
	}
}
