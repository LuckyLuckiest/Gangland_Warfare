package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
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
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, P-QP02-1. Bukkit's death order is modelled: the drops list is filled BEFORE the event; the
 * handler runs the intake (which seizes and clears the inventory); the server clears the inventory AFTER the event
 * unless keep-inventory is set. So a seized cuffed death must lose its own items from the drops (they come back at
 * release) and set keep-inventory (so the Paperwork given during the event survives), while a death that seized
 * nothing drops as vanilla.
 *
 * <p>C1 = the duplication half (T-1180, probe-confirmed), C2 = the Paperwork half (T-1236, probe-confirmed).
 */
@DisplayName("DetainmentListener.onDeath - a cuffed death is booked with his items held, not dropped")
class DetainmentListenerDeathCommitTest {

	private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-00000000e232");

	private final FakeInventory  inv       = new FakeInventory();
	private final Stack          paperwork = new Stack(Material.WRITTEN_BOOK, 1, "paperwork");
	private final Stack          skull     = new Stack(Material.PLAYER_HEAD, 1, "foreign");
	private final boolean[]      held      = {false};

	private DetainmentService      detainment;
	private TransitService         transit;
	private SeizedInventoryService seized;
	private Player                 player;
	private DetainmentListener     listener;
	private boolean                storeOnCommit = true;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		transit    = mock(TransitService.class);
		seized     = mock(SeizedInventoryService.class);
		player     = mock(Player.class);
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		when(player.getInventory()).thenReturn(inv.mock);
		when(detainment.isHandcuffed(player)).thenReturn(true);
		when(seized.has(ID)).thenAnswer(call -> held[0]);
		// the intake, as the transit commit runs it: snapshot + clear + the Paperwork in slot 0
		doAnswer(call -> {
			if (storeOnCommit) {
				held[0] = true;
				inv.mock.clear();
				inv.items[0] = paperwork;
			}
			return null;
		}).when(transit).commitNow(player);
		PaperworkItemFactory factory = mock(PaperworkItemFactory.class);
		when(factory.isPaperwork(any())).thenAnswer(call -> paperwork.equals(call.getArgument(0)));
		listener = new DetainmentListener(detainment, mock(JailService.class), transit, factory,
		                                  mock(PaperworkView.class), mock(JailIntakeService.class), seized);
	}

	private PlayerDeathEvent die(ItemStack... drops) {
		return new PlayerDeathEvent(player, new ArrayList<>(List.of(drops)), 0, "Runner was killed");
	}

	private Stack sword() {
		return new Stack(Material.IRON_SWORD, 1);
	}

	private Stack dirt() {
		return new Stack(Material.DIRT, 64);
	}

	private void wearAndCarry() {
		inv.items[0]  = sword();
		inv.items[1]  = dirt();
		inv.armour[3] = new Stack(Material.IRON_HELMET, 1);
		inv.offhand   = new Stack(Material.SHIELD, 1);
	}

	// ------------------------------------------------------------------ C1: the duplication half

	@Test
	@DisplayName("seized: his own items leave the drops (one per stack), a foreign drop stays, keep-inventory is set")
	void cuffedDeath_seized_dropsRemoved_keepInventory() {
		wearAndCarry();
		PlayerDeathEvent event = die(sword(), dirt(), new Stack(Material.IRON_HELMET, 1), new Stack(Material.SHIELD, 1),
		                             skull);

		listener.onDeath(event);

		verify(transit).commitNow(player);
		assertEquals(List.of(skull), event.getDrops());
		assertTrue(event.getKeepInventory());
	}

	@Test
	@DisplayName("armour and offhand are counted once: a foreign helmet equal to the worn one is removed only once")
	void cuffedDeath_armourNotCountedTwice() {
		inv.armour[3] = new Stack(Material.IRON_HELMET, 1);
		PlayerDeathEvent event = die(new Stack(Material.IRON_HELMET, 1), new Stack(Material.IRON_HELMET, 1));

		listener.onDeath(event);

		assertEquals(1, event.getDrops().size(), event.getDrops().toString());
	}

	@Test
	@DisplayName("two equal stacks in the inventory remove two equal drops; a third equal drop (another plugin) stays")
	void cuffedDeath_removesOnePerRememberedStack() {
		inv.items[0] = dirt();
		inv.items[1] = dirt();
		PlayerDeathEvent event = die(dirt(), dirt(), dirt());

		listener.onDeath(event);

		assertEquals(1, event.getDrops().size(), event.getDrops().toString());
		assertTrue(event.getKeepInventory());
	}

	@Test
	@DisplayName("nothing seized (no free cell, or the snapshot failed): the death drops as vanilla, keep-inventory untouched")
	void cuffedDeath_nothingSeized_dropsUntouched() {
		wearAndCarry();
		storeOnCommit = false;
		PlayerDeathEvent event = die(sword(), dirt(), skull);

		listener.onDeath(event);

		assertEquals(List.of(sword(), dirt(), skull), event.getDrops());
		assertFalse(event.getKeepInventory());
	}

	@Test
	@DisplayName("a snapshot already held before this death (HELD) is not this death's: drops untouched (guard)")
	void cuffedDeath_heldBefore_dropsUntouched() {
		wearAndCarry();
		held[0]       = true;
		storeOnCommit = false;
		PlayerDeathEvent event = die(sword(), dirt(), skull);

		listener.onDeath(event);

		assertEquals(List.of(sword(), dirt(), skull), event.getDrops());
		assertFalse(event.getKeepInventory());
	}

	@Test
	@DisplayName("a player who is not handcuffed is left alone: no commit, drops untouched (guard)")
	void notHandcuffed_nothingHappens() {
		when(detainment.isHandcuffed(player)).thenReturn(false);
		wearAndCarry();
		PlayerDeathEvent event = die(sword(), skull);

		listener.onDeath(event);

		verify(transit, never()).commitNow(any());
		assertEquals(List.of(sword(), skull), event.getDrops());
		assertFalse(event.getKeepInventory());
	}

	@Test
	@DisplayName("one DEATHCOMMIT debug line per cuffed death: seized flag and how many drops were removed")
	void logsTheDeathCommitLine() {
		wearAndCarry();
		PlayerDeathEvent event = die(sword(), dirt(), skull);

		try (RecordLogCapture capture = new RecordLogCapture(DetainmentListener.class)) {
			listener.onDeath(event);

			assertEquals(List.of("DEATHCOMMIT Runner seized=true dropsRemoved=2"), capture.lines("DEATHCOMMIT"));
		}
	}

	@Test
	@DisplayName("the DEATHCOMMIT line for a death that seized nothing says seized=false dropsRemoved=0")
	void logsTheDeathCommitLine_nothingSeized() {
		wearAndCarry();
		storeOnCommit = false;

		try (RecordLogCapture capture = new RecordLogCapture(DetainmentListener.class)) {
			listener.onDeath(die(sword(), skull));

			assertEquals(List.of("DEATHCOMMIT Runner seized=false dropsRemoved=0"), capture.lines("DEATHCOMMIT"));
		}
	}

	// ------------------------------------------------------------------ C2: the Paperwork half

	@Test
	@DisplayName("no Paperwork stays in the drops after the commit; foreign drops stay")
	void cuffedDeath_paperworkNotInDrops() {
		storeOnCommit = false;
		PlayerDeathEvent event = die(paperwork.clone(), skull);

		listener.onDeath(event);

		assertEquals(List.of(skull), event.getDrops());
		assertFalse(event.getKeepInventory(), "nothing was seized, so the death is otherwise vanilla");
	}

	@Test
	@DisplayName("with a seizure the Paperwork is out of the drops too (works next to the duplication half)")
	void cuffedDeath_seized_paperworkAlsoOutOfDrops() {
		wearAndCarry();
		PlayerDeathEvent event = die(sword(), paperwork.clone(), skull);

		listener.onDeath(event);

		assertEquals(List.of(skull), event.getDrops());
		assertTrue(event.getKeepInventory());
	}

	// ------------------------------------------------------------------ T-1236: a jailed (not cuffed) death

	@Test
	@DisplayName("T-1236: a jailed death (not handcuffed) drops no live Paperwork, foreign drops stay, no commit")
	void jailedDeath_paperworkNotInDrops() {
		when(detainment.isHandcuffed(player)).thenReturn(false);
		PlayerDeathEvent event = die(paperwork.clone(), skull);

		listener.onDeath(event);

		verify(transit, never()).commitNow(any());
		assertEquals(List.of(skull), event.getDrops());
		assertFalse(event.getKeepInventory());
	}
}
