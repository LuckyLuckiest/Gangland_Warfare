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
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 transport M6: "already has a leg" is handled, so no 20 s timer runs beside the live leg. */
@DisplayName("TransitService - a second schedule while a leg is live")
class TransitServiceAlreadyTest {

	private final UUID               playerId  = UUID.randomUUID();
	private final Player             player    = mock(Player.class);
	private final JavaPlugin         plugin    = mock(JavaPlugin.class);
	private final BukkitScheduler    scheduler = mock(BukkitScheduler.class);
	private final TransportService   transport = mock(TransportService.class);
	private final DetainmentRegistry registry  = mock(DetainmentRegistry.class);
	private final DetainmentCostsContract costs = mock(DetainmentCostsContract.class);
	private final TransitService     service   = new TransitService(plugin, mock(DetainmentService.class), registry,
	                                                                costs);
	private MockedStatic<Bukkit> bukkit;

	@BeforeEach
	void setUp() {
		Map<UUID, DetainedPlayer> map = new HashMap<>();
		map.put(playerId, new DetainedPlayer(playerId, null, DetainmentState.HANDCUFFED));
		when(player.getUniqueId()).thenReturn(playerId);
		when(registry.getDetainedPlayers()).thenReturn(map);
		when(costs.getTransitDelayTicks()).thenReturn(400);
		when(scheduler.runTaskLater(eq(plugin), any(Runnable.class), anyLong())).thenReturn(mock(BukkitTask.class));
		service.setTransport(transport);
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@Test
	@DisplayName("start() answering fallback 'already' schedules no timer")
	void alreadyHasLeg_noTimer() {
		when(transport.start(player)).thenReturn(TransportService.Outcome.fallback(TransportService.FALLBACK_ALREADY));

		service.schedule(player);

		verify(scheduler, never()).runTaskLater(any(), any(Runnable.class), anyLong());
	}
}
