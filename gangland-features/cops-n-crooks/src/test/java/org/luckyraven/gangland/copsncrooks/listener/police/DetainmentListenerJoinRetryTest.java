package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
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
import org.mockito.InOrder;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, P-QP02-4: a restore that failed keeps the snapshot (shipped); the join retries it for a
 * player who is back to NORMAL and still has one held. A player still cuffed or jailed keeps his seizure.
 */
@DisplayName("DetainmentListener.onJoin - a held snapshot is retried")
class DetainmentListenerJoinRetryTest {

	private final UUID id = UUID.randomUUID();

	private DetainmentService      detainment;
	private TransitService         transit;
	private SeizedInventoryService seized;
	private Player                 player;
	private DetainmentListener     listener;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		transit    = mock(TransitService.class);
		seized     = mock(SeizedInventoryService.class);
		player     = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		listener = new DetainmentListener(detainment, mock(JailService.class), transit,
		                                  mock(PaperworkItemFactory.class), mock(PaperworkView.class),
		                                  mock(JailIntakeService.class), seized);
	}

	private void join(DetainmentState state, boolean held) {
		when(detainment.getState(player)).thenReturn(state);
		when(seized.has(id)).thenReturn(held);
		listener.onJoin(new PlayerJoinEvent(player, "joined"));
	}

	@Test
	@DisplayName("state NORMAL and a snapshot held: restored once, after handleJoin and resumeOnJoin")
	void join_normalWithHeldSnapshot_restores() {
		join(DetainmentState.NORMAL, true);

		InOrder order = inOrder(detainment, transit, seized);
		order.verify(detainment).handleJoin(player);
		order.verify(transit).resumeOnJoin(player);
		order.verify(seized).restore(player);
	}

	@Test
	@DisplayName("state JAILED: his seizure stays seized")
	void join_jailed_noRestore() {
		join(DetainmentState.JAILED, true);

		verify(seized, never()).restore(any());
	}

	@Test
	@DisplayName("state HANDCUFFED: his seizure stays seized")
	void join_handcuffed_noRestore() {
		join(DetainmentState.HANDCUFFED, true);

		verify(seized, never()).restore(any());
	}

	@Test
	@DisplayName("state NORMAL with nothing held: nothing to restore (guard)")
	void join_normalNothingHeld_noRestore() {
		join(DetainmentState.NORMAL, false);

		verify(seized, never()).restore(any());
	}
}
