package org.luckyraven.gangland.copsncrooks.detainment.sentence;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.transit.CuffedLine;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportLeg;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.MockedStatic;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 post-merge gate item 2 (ADMIN-1): an admin cuff starts the shipped transit timer (no transport leg) or an
 * escorted walk (a started leg). The cuffed tick must show the countdown for the timer and the escorted wording for the
 * leg, through the real {@link TransitService} and {@link CuffedLine}.
 */
@DisplayName("SentenceService - the cuffed line after an admin cuff: countdown for a timer, escorted for a leg")
class SentenceServiceAdminCuffTickTest {

	private static final UUID   PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private static final String COUNTDOWN = "COUNTDOWN";
	private static final String ESCORTED  = "ESCORTED";

	private final AtomicLong now = new AtomicLong(1_000_000_000L);

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private DetainmentRegistry             registry;
	private DetainmentService              detainment;
	private DetainmentCostsContract        costs;
	private TransportService               transport;
	private TransitService                 transit;
	private SentenceService                sentence;
	private JailMessages                   jailMessages;
	private Player                         player;

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class);

		BukkitScheduler scheduler = bukkit.scheduler();
		when(scheduler.runTaskLater(any(JavaPlugin.class), any(Runnable.class), anyLong()))
				.thenReturn(mock(BukkitTask.class));

		registry   = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		detainment = mock(DetainmentService.class);
		costs      = mock(DetainmentCostsContract.class);
		when(costs.getTransitDelayTicks()).thenReturn(400); // 20 s
		transport  = mock(TransportService.class);

		JavaPlugin plugin = mock(JavaPlugin.class);
		transit = new TransitService(plugin, detainment, registry, costs);
		transit.setTransport(transport);

		jailMessages = mock(JailMessages.class);
		when(jailMessages.format(eq(JailMessages.Key.CUFFED_COUNTDOWN), any())).thenReturn(COUNTDOWN);
		when(jailMessages.format(eq(JailMessages.Key.CUFFED_ESCORTED), any())).thenReturn(ESCORTED);

		sentence = new SentenceService(plugin, registry, detainment, mock(ReleasePipeline.class),
		                               mock(DetainmentMessageContract.class), mock(DetainmentSoundContract.class),
		                               now::get);
		sentence.setCuffedLine(p -> CuffedLine.text(jailMessages, transit.timerSecondsLeft(p.getUniqueId())));
		sentence.setBreakFreeAttempt(id -> false);

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.isOnline()).thenReturn(true);
		when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
		when(detainment.isHandcuffed(player)).thenReturn(true);
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);
	}

	@AfterEach
	void tearDown() {
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	@Test
	@DisplayName("a timer admin cuff (no leg started): the tick shows the countdown line")
	void timerAdminCuff_tickShowsCountdown() {
		when(transport.start(player)).thenReturn(TransportService.Outcome.fallback("no_station"));
		transit.schedule(player);

		sentence.tick(player);

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), eq(COUNTDOWN), eq(25L)), times(1));
		verify(jailMessages, times(1)).format(eq(JailMessages.Key.CUFFED_COUNTDOWN), any());
	}

	@Test
	@DisplayName("an escorted admin cuff (a leg started, no timer task): the tick shows the escorted line, never a countdown")
	void escortedAdminCuff_tickShowsEscortedLine() {
		when(transport.start(player)).thenReturn(TransportService.Outcome.started(mock(TransportLeg.class)));
		transit.schedule(player);

		sentence.tick(player);

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), eq(ESCORTED), eq(25L)), times(1));
		verify(jailMessages, times(0)).format(eq(JailMessages.Key.CUFFED_COUNTDOWN), any());
	}
}
