package org.luckyraven.gangland.copsncrooks.detainment.release;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.combo.KillCombo;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, O-11 and the NO_CELL exit chain: a jailed player whose jail has no exit is released at the
 * spawn of the world he stands in (console WARN naming the jail id), a no-cell release uses the exit chain without a
 * jail, a dead player is not teleported, an escapee and a cuffed player with no row still are not.
 */
@DisplayName("ReleasePipeline - exit fallback: world spawn (O-11) and the NO_CELL chain")
class ReleasePipelineExitFallbackTest {

	private final UUID id = UUID.randomUUID();

	private DetainmentService  detainment;
	private DetainmentRegistry registry;
	private ReleaseExitContract exits;
	private Player             player;
	private World              world;
	private Location           spawn;
	private ReleasePipeline    pipeline;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		registry   = new DetainmentRegistry(mock(IRepository.class), new JailRegistry());
		exits      = mock(ReleaseExitContract.class);
		player     = mock(Player.class);
		world      = mock(World.class);
		spawn      = new Location(world, 100, 64, 100);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(inventory.getContents()).thenReturn(new ItemStack[0]);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn("Inmate");
		when(player.getInventory()).thenReturn(inventory);
		when(player.getWorld()).thenReturn(world);
		when(world.getSpawnLocation()).thenReturn(spawn);
		pipeline = new ReleasePipeline(detainment, registry, mock(SeizedInventoryService.class),
		                               mock(TransitService.class), mock(PaperworkItemFactory.class), exits,
		                               mock(KillCombo.class), mock(WantedMessages.class));
	}

	private void row(Integer jailId, DetainmentState state) {
		registry.getDetainedPlayers().put(id, new DetainedPlayer(id, jailId, state));
		when(detainment.getState(player)).thenReturn(state);
	}

	// ------------------------------------------------------------------ O-11

	@Test
	@DisplayName("a jail without an exit (nothing in the chain): he goes to the world spawn and the WARN names the jail")
	void jailWithoutExit_goesToWorldSpawn() {
		row(7, DetainmentState.JAILED);
		when(exits.resolveExit(7)).thenReturn(null);

		try (RecordLogCapture capture = new RecordLogCapture(ReleasePipeline.class)) {
			pipeline.release(player, ReleaseReason.SENTENCE_COMPLETE);

			List<String> warns = capture.lines("Jail 7 has no exit");
			assertEquals(1, warns.size(), warns.toString());
			assertTrue(warns.get(0).contains("Inmate"), warns.get(0));
			assertTrue(warns.get(0).contains("/glw jail setexit 7"), warns.get(0));
		}

		verify(player).teleport(spawn);
	}

	@Test
	@DisplayName("a jail with an exit still goes to that exit: no WARN, no spawn, the label says jail")
	void jailWithExit_isUnchanged() {
		Location exit = new Location(world, 5, 70, 5);
		row(7, DetainmentState.JAILED);
		when(exits.resolveExit(7)).thenReturn(exit);

		try (RecordLogCapture capture = new RecordLogCapture(ReleasePipeline.class)) {
			assertEquals("jail", pipeline.releaseWithExit(player, ReleaseReason.BAIL));

			assertTrue(capture.lines("Jail 7 has no exit").isEmpty());
		}

		verify(player).teleport(exit);
		verify(player, never()).teleport(spawn);
	}

	@Test
	@DisplayName("a jail without an exit and a player in no world: nothing is thrown and nobody is teleported")
	void jailWithoutExit_nullWorld_noTeleport_noNpe() {
		row(7, DetainmentState.JAILED);
		when(exits.resolveExit(7)).thenReturn(null);
		when(player.getWorld()).thenReturn(null);

		pipeline.release(player, ReleaseReason.ADMIN);

		verify(detainment).release(player);
		verify(player, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("a world with no spawn location: nothing is thrown and nobody is teleported")
	void jailWithoutExit_worldWithoutSpawn_noTeleport() {
		row(7, DetainmentState.JAILED);
		when(world.getSpawnLocation()).thenReturn(null);

		pipeline.release(player, ReleaseReason.RESCUED);

		verify(player, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("the debug line RELEASE names the reason and where he went: spawn, or none when he stays")
	void logsTheReleaseLine() {
		row(7, DetainmentState.JAILED);

		try (RecordLogCapture capture = new RecordLogCapture(ReleasePipeline.class)) {
			assertEquals("spawn", pipeline.releaseWithExit(player, ReleaseReason.SENTENCE_COMPLETE));
			assertEquals(List.of("RELEASE Inmate reason=SENTENCE_COMPLETE exit=spawn"), capture.lines("RELEASE"));
		}

		registry.getDetainedPlayers().clear();
		try (RecordLogCapture capture = new RecordLogCapture(ReleasePipeline.class)) {
			assertEquals("none", pipeline.releaseWithExit(player, ReleaseReason.BAIL));
			assertEquals(List.of("RELEASE Inmate reason=BAIL exit=none"), capture.lines("RELEASE"));
		}
	}

	// ------------------------------------------------------------------ NO_CELL

	@Test
	@DisplayName("NO_CELL with no row: the chain without a jail decides; its location is the teleport target")
	void noCell_usesFallbackChain() {
		Location global = new Location(world, 7, 65, 7);
		when(detainment.getState(player)).thenReturn(DetainmentState.NORMAL);
		when(exits.resolveFallbackExit()).thenReturn(global);

		pipeline.release(player, ReleaseReason.NO_CELL);

		verify(player).teleport(global);
		verify(exits, never()).resolveExit(anyInt());
		verify(detainment).release(player);
	}

	@Test
	@DisplayName("NO_CELL with nothing in the chain: the spawn of his world")
	void noCell_thenWorldSpawn() {
		when(detainment.getState(player)).thenReturn(DetainmentState.NORMAL);
		when(exits.resolveFallbackExit()).thenReturn(null);

		pipeline.release(player, ReleaseReason.NO_CELL);

		verify(player).teleport(spawn);
	}

	@Test
	@DisplayName("NO_CELL for a cuffed player whose row has no jail id: still the chain, not 'no row, no teleport'")
	void noCell_cuffedRowWithoutJailId_usesTheChain() {
		Location global = new Location(world, 7, 65, 7);
		row(null, DetainmentState.HANDCUFFED);
		when(exits.resolveFallbackExit()).thenReturn(global);

		pipeline.release(player, ReleaseReason.NO_CELL);

		verify(player).teleport(global);
	}

	@Test
	@DisplayName("NO_CELL for a dead player: released, but not teleported (he respawns normally)")
	void noCell_deadPlayer_notTeleported() {
		when(player.isDead()).thenReturn(true);
		when(detainment.getState(player)).thenReturn(DetainmentState.HANDCUFFED);
		when(exits.resolveFallbackExit()).thenReturn(new Location(world, 7, 65, 7));

		pipeline.release(player, ReleaseReason.NO_CELL);

		verify(detainment).release(player);
		verify(player, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("NO_CELL with a chain hit and no world: the chain location does not need the world, he is teleported")
	void noCell_chainHit_nullWorld_stillTeleports() {
		Location global = new Location(world, 7, 65, 7);
		when(player.getWorld()).thenReturn(null);
		when(detainment.getState(player)).thenReturn(DetainmentState.NORMAL);
		when(exits.resolveFallbackExit()).thenReturn(global);

		pipeline.release(player, ReleaseReason.NO_CELL);

		verify(player).teleport(global);
	}

	@Test
	@DisplayName("NO_CELL with nothing in the chain and no world: nothing is thrown (guard)")
	void noCell_nullWorld_noNpe() {
		when(player.getWorld()).thenReturn(null);
		when(detainment.getState(player)).thenReturn(DetainmentState.NORMAL);

		pipeline.release(player, ReleaseReason.NO_CELL);

		verify(detainment).release(player);
		verify(player, never()).teleport(any(Location.class));
	}

	// ------------------------------------------------------------------ unchanged

	@Test
	@DisplayName("ESCAPED with no exit anywhere is still released on the spot (guard)")
	void escaped_stillNoTeleport() {
		row(7, DetainmentState.JAILED);
		when(exits.resolveExit(7)).thenReturn(null);

		pipeline.release(player, ReleaseReason.ESCAPED);

		verify(detainment).release(player);
		verify(player, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("a cuffed player with no row released by ADMIN is still not teleported and the exits are not asked (guard)")
	void cuffedNoRow_stillNoTeleport() {
		when(detainment.getState(player)).thenReturn(DetainmentState.HANDCUFFED);

		pipeline.release(player, ReleaseReason.ADMIN);

		verifyNoInteractions(exits);
		verify(player, never()).teleport(any(Location.class));
	}
}
