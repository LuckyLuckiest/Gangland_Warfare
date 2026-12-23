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
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 post-merge gate item 6 (JAILRM-1): an admin removes a jail that still holds an inmate. The inmate's later
 * release (O-11) finds no exit for the removed jail, so he goes to the world spawn with the WARN, and the release never
 * throws. Real {@link JailRegistry} and {@link JailService}; the exit chain sees only the jails that still exist.
 */
@DisplayName("Jail removed with an inmate - the inmate's release goes to the world spawn with the WARN")
class JailRemovedInmateReleaseTest {

	private static final int    JAIL_ID = 7;
	private final UUID         id      = UUID.randomUUID();

	private JailRegistry       jails;
	private JailService        jailService;
	private DetainmentRegistry registry;
	private DetainmentService  detainment;
	private ReleaseExitContract exits;
	private Player             player;
	private World              world;
	private Location           spawn;
	private ReleasePipeline    pipeline;

	@BeforeEach
	void setUp() {
		jails       = new JailRegistry();
		jailService = new JailService(jails, mock(IRepository.class));
		registry    = new DetainmentRegistry(mock(IRepository.class), jails);
		detainment  = mock(DetainmentService.class);

		world = mock(World.class);
		spawn = new Location(world, 100, 64, 100);
		when(world.getSpawnLocation()).thenReturn(spawn);

		jails.addJail(new Jail(JAIL_ID, new Location(world, 5, 64, 5), 2));

		// the exit chain: a jail's exit exists only while the jail does; no global exit, no fallback waypoint
		exits = mock(ReleaseExitContract.class);
		when(exits.resolveExit(JAIL_ID)).thenAnswer(call -> jails.getJail(JAIL_ID) == null ? null : spawn);
		when(exits.resolveFallbackExit()).thenReturn(null);

		PlayerInventory inventory = mock(PlayerInventory.class);
		when(inventory.getContents()).thenReturn(new ItemStack[0]);
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn("Inmate");
		when(player.getInventory()).thenReturn(inventory);
		when(player.getWorld()).thenReturn(world);
		when(detainment.getState(player)).thenReturn(DetainmentState.JAILED);

		pipeline = new ReleasePipeline(detainment, registry, mock(SeizedInventoryService.class),
		                               mock(TransitService.class), mock(PaperworkItemFactory.class), exits,
		                               mock(KillCombo.class), mock(WantedMessages.class));

		registry.getDetainedPlayers().put(id, new DetainedPlayer(id, JAIL_ID, DetainmentState.JAILED));
	}

	@Test
	@DisplayName("the jail is gone and the inmate's row still names it, so the release has to fall through to the spawn")
	void removedJail_rowStillNamesIt() {
		jailService.removeJail(JAIL_ID);

		assertNull(jails.getJail(JAIL_ID));
		assertEquals(Integer.valueOf(JAIL_ID), registry.getDetainedPlayers().get(id).getJailId());
	}

	@Test
	@DisplayName("the inmate's release goes to the world spawn, the WARN names the removed jail, and nothing throws")
	void inmateRelease_worldSpawn_warn_noThrow() {
		jailService.removeJail(JAIL_ID);

		try (RecordLogCapture capture = new RecordLogCapture(ReleasePipeline.class)) {
			assertDoesNotThrow(() -> pipeline.release(player, ReleaseReason.SENTENCE_COMPLETE));
			List<String> warns = capture.lines("Jail 7 has no exit");
			assertEquals(1, warns.size(), warns.toString());
			assertTrue(warns.get(0).contains("Inmate"), warns.get(0));
			assertTrue(warns.get(0).contains("/glw jail setexit 7"), warns.get(0));
		}
		verify(player).teleport(spawn);
	}

	@Test
	@DisplayName("a removed jail whose world has no spawn: no teleport and no exception, the release still completes")
	void inmateRelease_noSpawn_noThrow() {
		jailService.removeJail(JAIL_ID);
		when(world.getSpawnLocation()).thenReturn(null);

		assertDoesNotThrow(() -> pipeline.release(player, ReleaseReason.SENTENCE_COMPLETE));
		verify(detainment).release(player);
	}
}
