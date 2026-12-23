package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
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
import org.luckyraven.gangland.copsncrooks.jail.JailService;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-JBRK-1 and the wall click of P-JBRK-2 in {@code DetainmentListener}: a JAILED player may pick up what
 * {@code DetainmentService.canSmuggle} allows (a thrown-in lockpick) and may right-click the loose wall without the
 * restraint cancelling it; everything else, and every handcuffed player, stays blocked exactly as before. A real
 * {@link EntityPickupItemEvent} is used so the cancel state is the real one.
 */
@DisplayName("DetainmentListener - the smuggled lockpick and the loose wall")
class DetainmentListenerPickupTest {

	private DetainmentService  detainment;
	private DetainmentListener listener;
	private Player             player;
	private ItemStack          lockpick;
	private ItemStack          bread;
	private Block              wall;
	private Block              stone;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		player     = mock(Player.class);
		lockpick   = mock(ItemStack.class);
		bread      = mock(ItemStack.class);
		wall       = mock(Block.class);
		stone      = mock(Block.class);
		listener   = new DetainmentListener(detainment, mock(JailService.class), mock(TransitService.class),
		                                    mock(PaperworkItemFactory.class), mock(PaperworkView.class),
		                                    mock(JailIntakeService.class),
		                                  mock(SeizedInventoryService.class));
		when(detainment.isRestrained(player)).thenReturn(true);
		when(detainment.canSmuggle(player, lockpick)).thenReturn(true);
		when(detainment.canJailbreakWall(player, wall)).thenReturn(true);
	}

	private EntityPickupItemEvent pickup(ItemStack stack) {
		Item item = mock(Item.class);
		when(item.getItemStack()).thenReturn(stack);
		return new EntityPickupItemEvent(player, item, 0);
	}

	private PlayerInteractEvent click(Action action, Block clicked) {
		PlayerInteractEvent event = mock(PlayerInteractEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getAction()).thenReturn(action);
		when(event.getClickedBlock()).thenReturn(clicked);
		return event;
	}

	@Test
	@DisplayName("jailed: the lockpick may be picked up, bread may not")
	void jailedPicksLockpickOnly() {
		when(detainment.isJailed(player)).thenReturn(true);

		EntityPickupItemEvent pick = pickup(lockpick);
		listener.onPickup(pick);
		EntityPickupItemEvent snack = pickup(bread);
		listener.onPickup(snack);

		assertFalse(pick.isCancelled(), "the smuggled lockpick");
		assertTrue(snack.isCancelled(), "everything else stays blocked");
	}

	@Test
	@DisplayName("handcuffed (not yet jailed): even a lockpick pickup is cancelled")
	void handcuffedCannotPickUpLockpick() {
		when(detainment.isJailed(player)).thenReturn(false);

		EntityPickupItemEvent pick = pickup(lockpick);
		listener.onPickup(pick);

		assertTrue(pick.isCancelled());
		verify(detainment, never()).canSmuggle(player, lockpick);
	}

	@Test
	@DisplayName("a free player's pickup is left alone")
	void freePlayerLeftAlone() {
		when(detainment.isRestrained(player)).thenReturn(false);

		EntityPickupItemEvent pick = pickup(bread);
		listener.onPickup(pick);

		assertFalse(pick.isCancelled());
	}

	@Test
	@DisplayName("a mob picking an item up is not touched by the restraint")
	void nonPlayerIgnored() {
		Item item = mock(Item.class);
		when(item.getItemStack()).thenReturn(bread);
		EntityPickupItemEvent event = new EntityPickupItemEvent(mock(Zombie.class), item, 0);

		listener.onPickup(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("jailed, right click on the loose wall: not cancelled, so the restraint does not tick every 200 ms")
	void jailedWallRightClickLeftAlone() {
		when(detainment.isJailed(player)).thenReturn(true);

		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);
		listener.onInteract(event);

		verify(event, never()).setCancelled(true);
		verify(detainment, never()).tickVisuals(player);
	}

	@Test
	@DisplayName("jailed, right click on any other block, or left click on the wall: still cancelled")
	void otherClicksStillCancelled() {
		when(detainment.isJailed(player)).thenReturn(true);

		PlayerInteractEvent stoneClick = click(Action.RIGHT_CLICK_BLOCK, stone);
		listener.onInteract(stoneClick);
		verify(stoneClick).setCancelled(true);

		PlayerInteractEvent leftClick = click(Action.LEFT_CLICK_BLOCK, wall);
		listener.onInteract(leftClick);
		verify(leftClick).setCancelled(true);
	}

	@Test
	@DisplayName("handcuffed, right click on a block the predicate would accept: still cancelled")
	void handcuffedWallClickCancelled() {
		when(detainment.isJailed(player)).thenReturn(false);

		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);
		listener.onInteract(event);

		verify(event).setCancelled(true);
		verify(detainment, never()).canJailbreakWall(player, wall);
	}
}
