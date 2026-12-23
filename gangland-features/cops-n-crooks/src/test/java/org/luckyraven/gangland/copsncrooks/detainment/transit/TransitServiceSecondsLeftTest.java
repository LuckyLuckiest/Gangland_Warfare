package org.luckyraven.gangland.copsncrooks.detainment.transit;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportLeg;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** P-CR04-1: the seconds the cuffed countdown shows exist only while the shipped transit timer is pending. */
@DisplayName("TransitService.timerSecondsLeft - present only while the timer task is pending")
class TransitServiceSecondsLeftTest {

	private final UUID                    playerId  = UUID.randomUUID();
	private final Player                  player    = mock(Player.class);
	private final JavaPlugin              plugin    = mock(JavaPlugin.class);
	private final DetainmentRegistry      registry  = mock(DetainmentRegistry.class);
	private final DetainmentCostsContract costs     = mock(DetainmentCostsContract.class);
	private final DetainmentService       detention = mock(DetainmentService.class);
	private final DetainedPlayer          detained  = new DetainedPlayer(playerId, null, DetainmentState.HANDCUFFED);
	private final BukkitScheduler         scheduler = mock(BukkitScheduler.class);
	private final TransportService        transport = mock(TransportService.class);
	private final TransitService          service   = new TransitService(plugin, detention, registry, costs);

	private static final long T0 = 5_000_000L;

	private MockedStatic<Bukkit> bukkit;

	@BeforeEach
	void setUp() {
		service.clock = () -> T0;
		Map<UUID, DetainedPlayer> map = new HashMap<>();
		map.put(playerId, detained);
		when(player.getUniqueId()).thenReturn(playerId);
		when(registry.getDetainedPlayers()).thenReturn(map);
		when(costs.getTransitDelayTicks()).thenReturn(400); // 20 s
		when(detention.isHandcuffed(player)).thenReturn(true);
		when(scheduler.runTaskLater(eq(plugin), any(Runnable.class), anyLong())).thenReturn(mock(BukkitTask.class));
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@Test
	@DisplayName("a pending 20 s timer 5.2 s in reads 15 (ceil); after cancel it is empty")
	void pendingTimer_secondsLeft() {
		service.schedule(player);
		detained.setTransitExpiresAt(T0 + 14_800L); // 5.2 s of the 20 s are gone

		assertEquals(OptionalLong.of(15), service.timerSecondsLeft(playerId));

		service.cancel(player);

		assertEquals(OptionalLong.empty(), service.timerSecondsLeft(playerId));
	}

	@Test
	@DisplayName("an expiry that is nearly due reads 1, never 0")
	void nearlyDue_isAtLeastOne() {
		service.schedule(player);
		detained.setTransitExpiresAt(T0 + 30L);

		assertEquals(OptionalLong.of(1), service.timerSecondsLeft(playerId));
	}

	@Test
	@DisplayName("whole seconds read as they are, and an expiry already past the clock still reads 1")
	void wholeSeconds_andOverdue() {
		service.schedule(player);
		detained.setTransitExpiresAt(T0 + 15_000L);
		assertEquals(OptionalLong.of(15), service.timerSecondsLeft(playerId));

		detained.setTransitExpiresAt(T0 - 500L); // the task has not run yet but the expiry is behind us
		assertEquals(OptionalLong.of(1), service.timerSecondsLeft(playerId));
	}

	@Test
	@DisplayName("a transport leg that started has no pending task: empty although the expiry is persisted")
	void transportStarted_noTimer_empty() {
		service.setTransport(transport);
		when(transport.start(player)).thenReturn(TransportService.Outcome.started(mock(TransportLeg.class)));

		service.schedule(player);

		assertTrue(detained.getTransitExpiresAt() != null, "the shipped expiry is still persisted");
		assertEquals(OptionalLong.empty(), service.timerSecondsLeft(playerId));
	}

	@Test
	@DisplayName("a transport fallback runs the shipped timer, so the seconds are present")
	void transportFallback_timerRuns() {
		service.setTransport(transport);
		when(transport.start(player)).thenReturn(TransportService.Outcome.fallback("no_station"));

		service.schedule(player);

		assertTrue(service.timerSecondsLeft(playerId).isPresent());
	}

	@Test
	@DisplayName("a player with no timer, and a null id, read empty and never throw")
	void unknownPlayer_empty() {
		assertEquals(OptionalLong.empty(), service.timerSecondsLeft(UUID.randomUUID()));
		assertEquals(OptionalLong.empty(), service.timerSecondsLeft(null));
	}
}
