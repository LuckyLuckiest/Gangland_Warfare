package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryMergeTest.FakeInventory;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryMergeTest.Stack;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, C2 (T-1236, probe-confirmed): a JAILED player who respawns without the Paperwork (the
 * server's post-event clear took it) gets one re-issued: the first free hotbar slot, else the first free slot, else
 * dropped at his feet. Idempotent: holding one in the main inventory or the offhand means nothing is given.
 */
@DisplayName("DetainmentListener.onRespawn - a jailed player always has his Paperwork")
class DetainmentListenerRespawnPaperworkTest {

	private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-00000000f232");

	private final FakeInventory inv       = new FakeInventory();
	private final Stack         paperwork = new Stack(Material.WRITTEN_BOOK, 1, "paperwork");
	private final World         world     = mock(World.class);
	private final Location      feet      = new Location(world, 4, 64, 4);

	private DetainmentService    detainment;
	private PaperworkItemFactory factory;
	private Player               player;
	private Location             cell;
	private DetainmentListener   listener;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		factory    = mock(PaperworkItemFactory.class);
		player     = mock(Player.class);
		cell       = new Location(world, 0, 70, 0);
		JailService  jails    = mock(JailService.class);
		JailRegistry registry = mock(JailRegistry.class);
		when(jails.getJailRegistry()).thenReturn(registry);
		when(registry.getJailLocation(ID)).thenReturn(cell);
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		when(player.getInventory()).thenReturn(inv.mock);
		when(player.getWorld()).thenReturn(world);
		when(player.getLocation()).thenReturn(feet);
		when(detainment.isJailed(player)).thenReturn(true);
		when(factory.create()).thenAnswer(call -> paperwork.clone());
		when(factory.isPaperwork(any())).thenAnswer(call -> paperwork.equals(call.getArgument(0)));
		listener = new DetainmentListener(detainment, jails, mock(TransitService.class), factory,
		                                  mock(PaperworkView.class), mock(JailIntakeService.class),
		                                  mock(SeizedInventoryService.class));
	}

	private void respawn() {
		listener.onRespawn(new PlayerRespawnEvent(player, new Location(world, 9, 64, 9), false));
	}

	private long paperworkCount() {
		return java.util.Arrays.stream(inv.items).filter(paperwork::equals).count();
	}

	@Test
	@DisplayName("a jailed respawn without the Paperwork: one is placed in the first free hotbar slot")
	void respawnJailed_withoutPaperwork_reissued() {
		inv.items[0] = new Stack(Material.BREAD, 3);

		respawn();

		assertEquals(paperwork, inv.items[1]);
		assertEquals(1, paperworkCount());
		verify(factory, times(1)).create();
	}

	@Test
	@DisplayName("the hotbar is full: the first free slot of the rest of the inventory")
	void respawnJailed_hotbarFull_firstFreeSlot() {
		for (int i = 0; i < 9; i++) inv.items[i] = new Stack(Material.DIRT, 64);

		respawn();

		assertEquals(paperwork, inv.items[9]);
		assertEquals(1, paperworkCount());
	}

	@Test
	@DisplayName("a full inventory: the Paperwork is dropped at his feet, once")
	void respawnJailed_fullInventory_droppedAtFeet() {
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);

		respawn();

		assertEquals(0, paperworkCount());
		verify(world, times(1)).dropItemNaturally(feet, paperwork);
	}

	@Test
	@DisplayName("a full inventory and a null world: nothing is thrown")
	void respawnJailed_fullInventory_nullWorld_noNpe() {
		when(player.getWorld()).thenReturn(null);
		when(player.getLocation()).thenReturn(new Location(null, 4, 64, 4));
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);

		respawn();

		assertEquals(0, paperworkCount());
	}

	@Test
	@DisplayName("already holding the Paperwork in the main inventory: nothing is given")
	void respawnJailed_holdingPaperwork_nothingGiven() {
		inv.items[4] = paperwork.clone();

		respawn();

		verify(factory, never()).create();
		assertEquals(1, paperworkCount());
	}

	@Test
	@DisplayName("the Paperwork in the offhand counts as held")
	void respawnJailed_paperworkInOffhand_nothingGiven() {
		inv.offhand = paperwork.clone();

		respawn();

		verify(factory, never()).create();
		assertEquals(0, paperworkCount());
		assertNull(inv.items[0]);
	}

	@Test
	@DisplayName("a free (NORMAL) player who respawns gets nothing")
	void respawnNormal_nothing() {
		when(detainment.isJailed(player)).thenReturn(false);

		respawn();

		verify(factory, never()).create();
		assertEquals(0, paperworkCount());
	}

	@Test
	@DisplayName("one PAPERWORK_REISSUE debug line, only when one was actually issued")
	void logsTheReissueLine() {
		try (RecordLogCapture capture = new RecordLogCapture(DetainmentListener.class)) {
			respawn();
			assertEquals(List.of("PAPERWORK_REISSUE Runner"), capture.lines("PAPERWORK_REISSUE"));
		}

		inv.items[5] = paperwork.clone();
		try (RecordLogCapture capture = new RecordLogCapture(DetainmentListener.class)) {
			respawn();
			assertTrue(capture.lines("PAPERWORK_REISSUE").isEmpty());
		}
	}

	@Test
	@DisplayName("the shipped respawn behaviour stays: the cell is the respawn location and handleRespawn runs (guard)")
	void respawnJailed_stillSetsTheCellAndHandlesRespawn() {
		PlayerRespawnEvent event = new PlayerRespawnEvent(player, new Location(world, 9, 64, 9), false);

		listener.onRespawn(event);

		assertEquals(cell, event.getRespawnLocation());
		verify(detainment).handleRespawn(player);
	}
}
