package org.luckyraven.gangland.copsncrooks.detainment.breakfree;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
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
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The read-only {@code isAttempting}: true while his taps are inside the reset window, never a behaviour change. */
@DisplayName("BreakFreeService.isAttempting - a live break-free attempt")
class BreakFreeServiceAttemptingTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000f1");

	private static final long T0 = 1_000_000L;

	private final long[] now = {T0};

	private BukkitStatics                  bukkit;
	private BukkitScheduler                scheduler;
	private MockedStatic<ActionBarManager> actionBar;
	private DetainmentService              detainment;
	private DetainmentCostsContract        costs;
	private BreakFreeService               service;
	private Player                         player;

	@BeforeEach
	void setUp() {
		bukkit     = BukkitStatics.install();
		scheduler  = mock(BukkitScheduler.class);
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);
		actionBar  = mockStatic(ActionBarManager.class);
		detainment = mock(DetainmentService.class);
		costs      = mock(DetainmentCostsContract.class);
		when(costs.getBreakFreeTapsRequired()).thenReturn(10);
		when(costs.getBreakFreeResetWindowTicks()).thenReturn(60); // 3 s
		DetainmentMessageContract messages = mock(DetainmentMessageContract.class);
		when(messages.breakFreeProgressActionBar(anyInt(), anyInt())).thenReturn("PROGRESS");
		service = new BreakFreeService(mock(JavaPlugin.class), detainment, costs,
		                               messages, mock(ReleasePipeline.class),
		                               mock(DetainmentSoundContract.class), mock(CrimeService.class),
		                               mock(WantedMessages.class), () -> 1.0);
		service.pickFinder = p -> false;
		service.clock      = () -> now[0];
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(detainment.isHandcuffed(player)).thenReturn(true);
	}

	@AfterEach
	void tearDown() {
		actionBar.close();
		bukkit.close();
	}

	/** Starts the service and returns the once-a-second prompt task it scheduled; the online list holds the player. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private Runnable promptTask() {
		bukkit.statics().when(Bukkit::getOnlinePlayers).thenReturn((Collection) List.of(player));
		service.onInitialize(true);
		ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskTimer(any(Plugin.class), task.capture(), eq(20L), eq(20L));
		return task.getValue();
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
	@DisplayName("a tap older than the reset window no longer counts; one exactly on the window still does")
	void staleTap_isNotAnAttempt() {
		when(costs.getBreakFreeResetWindowTicks()).thenReturn(1); // 50 ms
		service.registerTap(player);

		now[0] = T0 + 50L;
		assertTrue(service.isAttempting(PLAYER_ID), "on the window edge");

		now[0] = T0 + 51L;
		assertFalse(service.isAttempting(PLAYER_ID), "one ms past it");
	}

	@Test
	@DisplayName("P-CR04-1: the idle prompt sends nothing, so the cuffed countdown owns the bar of a player who never tapped")
	void idlePrompt_yieldsToTheCuffedLine() {
		promptTask().run();

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), any(), anyLong()), never());
	}

	@Test
	@DisplayName("a live attempt keeps its progress on the bar every second (25 ticks)")
	void liveAttempt_stillShowsProgress() {
		service.registerTap(player); // its own send is 40 ticks
		now[0] = T0 + 1_000L;

		promptTask().run();

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), eq("PROGRESS"), eq(25L)), times(1));
	}

	@Test
	@DisplayName("once the attempt's window is over the prompt is silent again and the countdown is back")
	void windowOver_promptSendsNothing() {
		service.registerTap(player);
		now[0] = T0 + 3_001L; // window is 60 ticks = 3 s

		promptTask().run();

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), any(), eq(25L)), never());
	}

	@Test
	@DisplayName("a player who is not cuffed any more gets no prompt even with a live counter")
	void notCuffed_noPrompt() {
		service.registerTap(player);
		when(detainment.isHandcuffed(player)).thenReturn(false);

		promptTask().run();

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), any(), eq(25L)), never());
	}

	@Test
	@DisplayName("a null id is not an attempt and does not throw")
	void nullId() {
		assertFalse(service.isAttempting(null));
	}
}
