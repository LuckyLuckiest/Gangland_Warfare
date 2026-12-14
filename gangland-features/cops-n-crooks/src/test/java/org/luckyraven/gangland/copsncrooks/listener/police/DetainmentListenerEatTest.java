package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 pre-gate, T-1048 / council C-67: food bought at the jail commissary can be eaten while JAILED. A right click
 * with an edible item (not CHORUS_FRUIT, which teleports) is left alone; every other item use stays denied, and a
 * handcuffed (not yet jailed) player cannot eat.
 */
@DisplayName("DetainmentListener - eating in jail")
class DetainmentListenerEatTest {

	private DetainmentService  detainment;
	private DetainmentListener listener;
	private Player             player;
	private Block              stone;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		player     = mock(Player.class);
		stone      = mock(Block.class);
		listener   = new DetainmentListener(detainment, mock(JailService.class), mock(TransitService.class),
		                                    mock(PaperworkItemFactory.class), mock(PaperworkView.class),
		                                    mock(JailIntakeService.class),
		                                  mock(SeizedInventoryService.class));
		when(detainment.isRestrained(player)).thenReturn(true);
		when(detainment.isJailed(player)).thenReturn(true);
	}

	private PlayerInteractEvent use(Action action, Material held, Block clicked) {
		PlayerInteractEvent event = mock(PlayerInteractEvent.class);
		ItemStack           stack = mock(ItemStack.class);
		when(stack.getType()).thenReturn(held);
		when(event.getPlayer()).thenReturn(player);
		when(event.getAction()).thenReturn(action);
		when(event.getItem()).thenReturn(stack);
		when(event.getClickedBlock()).thenReturn(clicked);
		return event;
	}

	@Test
	@DisplayName("jailed, right click in the air with bread: not cancelled, so the player can eat it")
	void jailedEatsBreadInAir() {
		PlayerInteractEvent event = use(Action.RIGHT_CLICK_AIR, Material.BREAD, null);

		listener.onInteract(event);

		verify(event, never()).setCancelled(true);
	}

	@Test
	@DisplayName("jailed, right click on a block with bread in hand: eating is allowed, the block itself is not used")
	void jailedEatsBreadAtBlock() {
		PlayerInteractEvent event = use(Action.RIGHT_CLICK_BLOCK, Material.BREAD, stone);

		listener.onInteract(event);

		verify(event, never()).setCancelled(true);
		verify(event).setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
	}

	@Test
	@DisplayName("jailed, chorus fruit (it teleports) and every non-edible item stay denied")
	void jailedOtherItemsDenied() {
		PlayerInteractEvent chorus = use(Action.RIGHT_CLICK_AIR, Material.CHORUS_FRUIT, null);
		listener.onInteract(chorus);
		verify(chorus).setCancelled(true);

		PlayerInteractEvent ender = use(Action.RIGHT_CLICK_AIR, Material.ENDER_PEARL, null);
		listener.onInteract(ender);
		verify(ender).setCancelled(true);
	}

	@Test
	@DisplayName("jailed, a left click with bread in hand is still denied")
	void jailedLeftClickWithBreadDenied() {
		PlayerInteractEvent event = use(Action.LEFT_CLICK_AIR, Material.BREAD, null);

		listener.onInteract(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("handcuffed (not jailed): bread is denied like everything else")
	void handcuffedCannotEat() {
		when(detainment.isJailed(player)).thenReturn(false);
		PlayerInteractEvent event = use(Action.RIGHT_CLICK_AIR, Material.BREAD, null);

		listener.onInteract(event);

		verify(event).setCancelled(true);
	}
}
