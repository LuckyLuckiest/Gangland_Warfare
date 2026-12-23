package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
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
 * Judge-fix r1 (sandbox JAIL-2): the left click that STARTS digging must not be cancelled for a jailed player on a
 * block of his own quarry, otherwise CraftBukkit never begins the dig and no BlockBreakEvent ever fires. Everything
 * else restrained stays cancelled.
 */
@DisplayName("DetainmentListener.onInteract - the quarry dig click")
class DetainmentListenerQuarryDigTest {

	private DetainmentService  detainment;
	private DetainmentListener listener;
	private Player             player;
	private Block              block;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		player     = mock(Player.class);
		block      = mock(Block.class);
		listener   = new DetainmentListener(detainment, mock(JailService.class), mock(TransitService.class),
		                                    mock(PaperworkItemFactory.class), mock(PaperworkView.class),
		                                    mock(JailIntakeService.class),
		                                  mock(SeizedInventoryService.class));
		when(detainment.isRestrained(player)).thenReturn(true);
	}

	private PlayerInteractEvent click(Action action) {
		PlayerInteractEvent event = mock(PlayerInteractEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getAction()).thenReturn(action);
		when(event.getClickedBlock()).thenReturn(block);
		return event;
	}

	@Test
	@DisplayName("jailed, left click on an own-quarry block: not cancelled")
	void quarryBlockLeftClickIsLeftAlone() {
		when(detainment.isJailed(player)).thenReturn(true);
		when(detainment.canDigQuarry(player, block)).thenReturn(true);
		PlayerInteractEvent event = click(Action.LEFT_CLICK_BLOCK);

		listener.onInteract(event);

		verify(event, never()).setCancelled(true);
	}

	@Test
	@DisplayName("jailed, left click on a block that is not own-quarry: cancelled")
	void otherBlockLeftClickStaysCancelled() {
		when(detainment.isJailed(player)).thenReturn(true);
		when(detainment.canDigQuarry(player, block)).thenReturn(false);
		PlayerInteractEvent event = click(Action.LEFT_CLICK_BLOCK);

		listener.onInteract(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("jailed, RIGHT click on an own-quarry block: still cancelled")
	void rightClickStaysCancelled() {
		when(detainment.isJailed(player)).thenReturn(true);
		when(detainment.canDigQuarry(player, block)).thenReturn(true);
		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK);

		listener.onInteract(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("handcuffed (not jailed), left click on a quarry block: cancelled")
	void handcuffedStaysCancelled() {
		when(detainment.isJailed(player)).thenReturn(false);
		when(detainment.canDigQuarry(player, block)).thenReturn(true);
		PlayerInteractEvent event = click(Action.LEFT_CLICK_BLOCK);

		listener.onInteract(event);

		verify(event).setCancelled(true);
	}
}
