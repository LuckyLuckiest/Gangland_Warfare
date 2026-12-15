package org.luckyraven.gangland.copsncrooks.detainment.release;

import org.bukkit.Location;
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
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.mockito.InOrder;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 pre-gate, T-1282: (a) stacks that do not fit on release are dropped at the exit, after the teleport, not in
 * the cell before it; (b) a dead player's held snapshot is not applied inside the death event (the post-event clear
 * would wipe it): it stays held for the join retry.
 */
@DisplayName("ReleasePipeline - overflow lands at the exit, a dead player's snapshot stays held (T-1282)")
class ReleasePipelineOverflowAndDeathTest {

	private final UUID id = UUID.randomUUID();

	private DetainmentService      detainment;
	private DetainmentRegistry     registry;
	private SeizedInventoryService seized;
	private ReleaseExitContract    exits;
	private Player                 player;
	private ReleasePipeline        pipeline;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		registry   = new DetainmentRegistry(mock(IRepository.class), new JailRegistry());
		seized     = mock(SeizedInventoryService.class);
		exits      = mock(ReleaseExitContract.class);
		player     = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn("Inmate");
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(inventory.getContents()).thenReturn(new ItemStack[0]);
		when(player.getInventory()).thenReturn(inventory);
		when(detainment.getState(player)).thenReturn(DetainmentState.JAILED);
		pipeline = new ReleasePipeline(detainment, registry, seized, mock(TransitService.class),
		                               mock(PaperworkItemFactory.class), exits, mock(KillCombo.class),
		                               mock(WantedMessages.class));
	}

	@Test
	@DisplayName("the overflow is deferred before the restore and dropped after the exit teleport")
	void overflow_isDroppedAfterTheTeleport() {
		Location exit = mock(Location.class);
		registry.getDetainedPlayers().put(id, new DetainedPlayer(id, 7, DetainmentState.JAILED));
		when(exits.resolveExit(7)).thenReturn(exit);
		when(seized.restore(player)).thenReturn(true);

		pipeline.release(player, ReleaseReason.SENTENCE_COMPLETE);

		InOrder order = inOrder(seized, player);
		order.verify(seized).deferOverflow(player);
		order.verify(seized).restore(player);
		order.verify(player).teleport(exit);
		order.verify(seized).dropOverflow(player);
	}

	@Test
	@DisplayName("an escapee (no teleport) still gets the deferred overflow dropped, where he stands")
	void escaped_stillDropsTheOverflow() {
		when(seized.restore(player)).thenReturn(true);

		pipeline.release(player, ReleaseReason.ESCAPED);

		InOrder order = inOrder(seized);
		order.verify(seized).restore(player);
		order.verify(seized).dropOverflow(player);
	}

	@Test
	@DisplayName("a dead player (no-cell death-commit): the held snapshot is not restored inside the death event")
	void deadPlayer_snapshotNotRestored() {
		when(player.isDead()).thenReturn(true);
		when(seized.has(id)).thenReturn(true);

		pipeline.release(player, ReleaseReason.NO_CELL);

		verify(seized, never()).restore(any());
		verify(player, never()).sendMessage(any(String.class));
		verify(detainment).release(player);
	}
}
