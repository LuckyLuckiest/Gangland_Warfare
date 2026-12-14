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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * P-JBRK-2: {@code release(p, ESCAPED)} runs every normal release step (transit cancel, items back, paperwork stripped,
 * state cleared, kill combo reset) but does not teleport: the player is released where he stands. Every other reason
 * still teleports to the jail exit.
 */
@DisplayName("ReleasePipeline - ESCAPED releases in place")
class ReleasePipelineEscapedTest {

	private final UUID id = UUID.randomUUID();

	private DetainmentService      detainment;
	private DetainmentRegistry     registry;
	private SeizedInventoryService seized;
	private TransitService         transit;
	private PaperworkItemFactory   paperwork;
	private ReleaseExitContract    exits;
	private KillCombo              killCombo;
	private Player                 player;
	private PlayerInventory        inventory;
	private ReleasePipeline        pipeline;
	private Location               exit;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		detainment = mock(DetainmentService.class);
		registry   = new DetainmentRegistry(mock(IRepository.class), new JailRegistry());
		seized     = mock(SeizedInventoryService.class);
		transit    = mock(TransitService.class);
		paperwork  = mock(PaperworkItemFactory.class);
		exits      = mock(ReleaseExitContract.class);
		killCombo  = mock(KillCombo.class);
		player     = mock(Player.class);
		inventory  = mock(PlayerInventory.class);
		exit       = mock(Location.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn("Inmate");
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getContents()).thenReturn(new ItemStack[0]);
		registry.getDetainedPlayers().put(id, new DetainedPlayer(id, 7, DetainmentState.JAILED));
		when(detainment.getState(player)).thenReturn(DetainmentState.JAILED);
		when(exits.resolveExit(7)).thenReturn(exit);
		pipeline = new ReleasePipeline(detainment, registry, seized, transit, paperwork, exits, killCombo,
		                           mock(WantedMessages.class));
	}

	@Test
	@DisplayName("ESCAPED: items restored, state cleared, combo reset, and no exit teleport")
	void escapedSkipsExitTeleport() {
		pipeline.release(player, ReleaseReasonJailbreakTest.escaped());

		InOrder order = inOrder(transit, seized, detainment, killCombo);
		order.verify(transit).cancel(player);
		order.verify(seized).restore(player);
		order.verify(detainment).release(player);
		order.verify(killCombo).resetCombo(id);
		verifyNoInteractions(exits);
		verify(player, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("ESCAPED strips leftover paperwork like every other reason")
	void escapedStripsPaperwork() {
		ItemStack form = mock(ItemStack.class);
		when(inventory.getContents()).thenReturn(new ItemStack[] {form, null});
		when(paperwork.isPaperwork(form)).thenReturn(true);

		pipeline.release(player, ReleaseReasonJailbreakTest.escaped());

		verify(inventory).setItem(0, null);
	}

	@Test
	@DisplayName("a sentence served (any other reason) still teleports to the jail exit")
	void otherReasonsStillTeleport() {
		pipeline.release(player, ReleaseReason.SENTENCE_COMPLETE);

		verify(player).teleport(exit);
	}
}
