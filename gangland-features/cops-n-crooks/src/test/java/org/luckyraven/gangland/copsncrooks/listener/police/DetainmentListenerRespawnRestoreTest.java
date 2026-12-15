package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.jail.JailService;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 gate-fix r1 (C4): a prisoner released while on the death screen skips the dead-player restore; the respawn
 * must give back the held snapshot to a player who is NORMAL, as the join does. A re-arrest would otherwise return HELD.
 */
@DisplayName("DetainmentListener.onRespawn - a held snapshot is restored for a released player")
class DetainmentListenerRespawnRestoreTest {

	private final UUID id = UUID.randomUUID();

	private DetainmentService      detainment;
	private SeizedInventoryService seized;
	private Player                player;
	private DetainmentListener     listener;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		seized     = mock(SeizedInventoryService.class);
		player     = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		listener = new DetainmentListener(detainment, mock(JailService.class), mock(TransitService.class),
		                                  mock(PaperworkItemFactory.class), mock(PaperworkView.class),
		                                  mock(JailIntakeService.class), seized);
	}

	private void respawn(DetainmentState state, boolean held) {
		when(detainment.getState(player)).thenReturn(state);
		when(seized.has(id)).thenReturn(held);
		listener.onRespawn(new PlayerRespawnEvent(player, mock(Location.class), false));
	}

	@Test
	@DisplayName("state NORMAL and a snapshot held: restored on respawn")
	void respawn_normalWithHeldSnapshot_restores() {
		respawn(DetainmentState.NORMAL, true);

		verify(seized).restore(player);
	}

	@Test
	@DisplayName("state NORMAL with nothing held: nothing to restore")
	void respawn_normalNothingHeld_noRestore() {
		respawn(DetainmentState.NORMAL, false);

		verify(seized, never()).restore(any());
	}

	@Test
	@DisplayName("state HANDCUFFED: his seizure stays seized")
	void respawn_handcuffed_noRestore() {
		respawn(DetainmentState.HANDCUFFED, true);

		verify(seized, never()).restore(any());
	}
}
