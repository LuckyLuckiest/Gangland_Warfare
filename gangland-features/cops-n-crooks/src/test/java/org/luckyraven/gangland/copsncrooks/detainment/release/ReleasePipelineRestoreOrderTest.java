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
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.mockito.InOrder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, P-QP02-3/4: the Paperwork is stripped BEFORE the restore (so the merge never keeps it as
 * a "gained" item), and a restore that failed with the snapshot still held is told to the player and logged.
 */
@DisplayName("ReleasePipeline - strip the Paperwork first, and tell a failed restore")
class ReleasePipelineRestoreOrderTest {

	private final UUID id = UUID.randomUUID();

	private DetainmentService      detainment;
	private DetainmentRegistry     registry;
	private SeizedInventoryService seized;
	private TransitService         transit;
	private PaperworkItemFactory   paperwork;
	private ReleaseExitContract    exits;
	private KillCombo              killCombo;
	private WantedMessages         messages;
	private Player                player;
	private PlayerInventory        inventory;
	private ItemStack              book;
	private ReleasePipeline        pipeline;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		registry   = new DetainmentRegistry(mock(IRepository.class), new JailRegistry());
		seized     = mock(SeizedInventoryService.class);
		transit    = mock(TransitService.class);
		paperwork  = mock(PaperworkItemFactory.class);
		exits      = mock(ReleaseExitContract.class);
		killCombo  = mock(KillCombo.class);
		messages   = mock(WantedMessages.class);
		player     = mock(Player.class);
		inventory  = mock(PlayerInventory.class);
		book       = mock(ItemStack.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn("Inmate");
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getContents()).thenReturn(new ItemStack[]{null, mock(ItemStack.class), book});
		when(paperwork.isPaperwork(book)).thenReturn(true);
		when(messages.format(eq(WantedMessages.Key.SEIZED_RESTORE_FAILED), any())).thenReturn("RESTORE-FAILED");
		when(detainment.getState(player)).thenReturn(DetainmentState.JAILED);
		pipeline = new ReleasePipeline(detainment, registry, seized, transit, paperwork, exits, killCombo, messages);
	}

	@Test
	@DisplayName("the Paperwork slot is emptied before the restore runs")
	void paperworkStrippedBeforeRestore() {
		when(seized.restore(player)).thenReturn(true);

		pipeline.release(player, ReleaseReason.BAIL);

		InOrder order = inOrder(inventory, seized);
		order.verify(inventory).setItem(2, null);
		order.verify(seized).restore(player);
		verify(inventory, times(1)).setItem(any(int.class), any());
	}

	@Test
	@DisplayName("the whole sequence: transit, strip, restore, release, kill combo, teleport")
	void fullOrder() {
		Location exit = mock(Location.class);
		registry.getDetainedPlayers().put(id, new DetainedPlayer(id, 7, DetainmentState.JAILED));
		when(exits.resolveExit(7)).thenReturn(exit);
		when(seized.restore(player)).thenReturn(true);

		pipeline.release(player, ReleaseReason.SENTENCE_COMPLETE);

		InOrder order = inOrder(transit, inventory, seized, detainment, killCombo, player);
		order.verify(transit).cancel(player);
		order.verify(inventory).setItem(2, null);
		order.verify(seized).restore(player);
		order.verify(detainment).release(player);
		order.verify(killCombo).resetCombo(id);
		order.verify(player).teleport(exit);
	}

	@Test
	@DisplayName("a restore that failed with the snapshot still held: one chat line to the player and one ERROR")
	void failedRestore_tellsThePlayer() {
		when(seized.restore(player)).thenReturn(false);
		when(seized.has(id)).thenReturn(true);

		try (RecordLogCapture capture = new RecordLogCapture(ReleasePipeline.class)) {
			pipeline.release(player, ReleaseReason.BAIL);

			List<String> errors = capture.lines("Seized inventory of Inmate could not be restored");
			assertEquals(1, errors.size(), errors.toString());
		}

		verify(player, times(1)).sendMessage("RESTORE-FAILED");
		verify(detainment).release(player);
	}

	@Test
	@DisplayName("a restore that worked says nothing")
	void restoreOk_noMessage() {
		when(seized.restore(player)).thenReturn(true);

		pipeline.release(player, ReleaseReason.BAIL);

		verify(player, never()).sendMessage(any(String.class));
	}

	@Test
	@DisplayName("nothing seized (restore false, has false) says nothing: only a held snapshot is a failure")
	void nothingSeized_noMessage() {
		when(seized.restore(player)).thenReturn(false);
		when(seized.has(id)).thenReturn(false);

		pipeline.release(player, ReleaseReason.BAIL);

		verify(player, never()).sendMessage(any(String.class));
	}

	@Test
	@DisplayName("a failed restore does not stop the release: cuffs off, combo reset, teleport still happen")
	void failedRestore_stillReleases() {
		Location exit = mock(Location.class);
		registry.getDetainedPlayers().put(id, new DetainedPlayer(id, 7, DetainmentState.JAILED));
		when(exits.resolveExit(7)).thenReturn(exit);
		when(seized.restore(player)).thenReturn(false);
		when(seized.has(id)).thenReturn(true);

		pipeline.release(player, ReleaseReason.BAIL);

		verify(detainment).release(player);
		verify(killCombo).resetCombo(id);
		verify(player).teleport(exit);
	}
}
