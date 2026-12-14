package org.luckyraven.gangland.copsncrooks.detainment.breakfree;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** The read-only {@code isAttempting}: true while his taps are inside the reset window, never a behaviour change. */
@DisplayName("BreakFreeService.isAttempting - a live break-free attempt")
class BreakFreeServiceAttemptingTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000f1");

	private MockedStatic<ActionBarManager> actionBar;
	private DetainmentService              detainment;
	private DetainmentCostsContract        costs;
	private BreakFreeService               service;
	private Player                         player;

	@BeforeEach
	void setUp() {
		actionBar  = mockStatic(ActionBarManager.class);
		detainment = mock(DetainmentService.class);
		costs      = mock(DetainmentCostsContract.class);
		when(costs.getBreakFreeTapsRequired()).thenReturn(10);
		when(costs.getBreakFreeResetWindowTicks()).thenReturn(60); // 3 s
		service = new BreakFreeService(mock(JavaPlugin.class), detainment, costs,
		                               mock(DetainmentMessageContract.class), mock(ReleasePipeline.class),
		                               mock(DetainmentSoundContract.class), mock(CrimeService.class),
		                               mock(WantedMessages.class), () -> 1.0);
		service.pickFinder = p -> false;
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(detainment.isHandcuffed(player)).thenReturn(true);
	}

	@AfterEach
	void tearDown() {
		actionBar.close();
	}

	@Test
	@DisplayName("a tap opens an attempt, reset() closes it, and a player who never tapped is not attempting")
	void tapOpensReset_closes() {
		assertFalse(service.isAttempting(PLAYER_ID), "never tapped");

		service.registerTap(player);

		assertTrue(service.isAttempting(PLAYER_ID), "his tap is inside the reset window");

		service.reset(PLAYER_ID);

		assertFalse(service.isAttempting(PLAYER_ID), "reset closed it");
	}

	@Test
	@DisplayName("a tap older than the reset window no longer counts as an attempt")
	void staleTap_isNotAnAttempt() {
		when(costs.getBreakFreeResetWindowTicks()).thenReturn(1); // 50 ms
		service.registerTap(player);
		try {
			Thread.sleep(120L);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}

		assertFalse(service.isAttempting(PLAYER_ID));
	}

	@Test
	@DisplayName("a null id is not an attempt and does not throw")
	void nullId() {
		assertFalse(service.isAttempting(null));
	}
}
