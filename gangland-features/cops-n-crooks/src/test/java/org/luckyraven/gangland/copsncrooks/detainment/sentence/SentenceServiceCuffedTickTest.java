package org.luckyraven.gangland.copsncrooks.detainment.sentence;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-CR04-1 / P-CR04-4: the once-a-second tick also serves a cuffed player the countdown line (never over a live
 * break-free attempt), and a served sentence ends with the Sentence served title after the release.
 */
@DisplayName("SentenceService - the cuffed tick and the served title")
class SentenceServiceCuffedTickTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000d1");
	private static final String LINE = "CUFFED-LINE";

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private DetainmentRegistry             registry;
	private DetainmentService              detainment;
	private ReleasePipeline                pipeline;
	private DetainmentMessageContract      messages;
	private SentenceService                service;
	private Player                         player;
	private final AtomicLong               now         = new AtomicLong(1_000_000_000L);
	private final AtomicBoolean            attempting  = new AtomicBoolean(false);

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class);
		registry   = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		detainment = mock(DetainmentService.class);
		pipeline   = mock(ReleasePipeline.class);
		messages   = mock(DetainmentMessageContract.class);
		when(messages.sentenceCompleteTitle()).thenReturn("SERVED");
		when(messages.sentenceCompleteSubtitle()).thenReturn("served-sub");
		when(messages.sentenceTickActionBar(anyLong())).thenReturn("SENTENCE-TICK");
		service = new SentenceService(mock(JavaPlugin.class), registry, detainment, pipeline, messages,
		                              mock(DetainmentSoundContract.class), now::get);
		service.setCuffedLine(p -> LINE);
		service.setBreakFreeAttempt(id -> attempting.get());
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.isOnline()).thenReturn(true);
		when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
		DownedPlayerRegistry.remove(PLAYER_ID);
	}

	@AfterEach
	void tearDown() {
		DownedPlayerRegistry.remove(PLAYER_ID);
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	private void cuffed() {
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);
		when(detainment.isHandcuffed(player)).thenReturn(true);
	}

	private void jailed(long remainingSeconds) {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);
		DetainedPlayer detained = registry.getDetainedPlayers().get(PLAYER_ID);
		detained.setSentenceExpiresAt(now.get() + remainingSeconds * 1000L);
		when(detainment.isJailed(player)).thenReturn(true);
	}

	private void verifyLines(int times) {
		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), eq(LINE), eq(25L)), times(times));
	}

	@Test
	@DisplayName("a cuffed online player gets the cuffed line, 25 ticks long, once per tick")
	void cuffedOnline_getsTheLineEverySecond() {
		cuffed();

		service.tick(player);
		verifyLines(1);

		service.tick(player);
		verifyLines(2);
	}

	@Test
	@DisplayName("no line while dead")
	void cuffedDead_noLine() {
		cuffed();
		service.tick(player);
		verifyLines(1); // control: the line does go out for a live cuffed player

		when(player.isDead()).thenReturn(true);
		service.tick(player);

		verifyLines(1);
	}

	@Test
	@DisplayName("no line while downed")
	void cuffedDowned_noLine() {
		cuffed();
		service.tick(player);
		verifyLines(1);

		DownedPlayerRegistry.add(PLAYER_ID);
		service.tick(player);

		verifyLines(1);
	}

	@Test
	@DisplayName("no line in spectator mode")
	void cuffedSpectator_noLine() {
		cuffed();
		service.tick(player);
		verifyLines(1);

		when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
		service.tick(player);

		verifyLines(1);
	}

	@Test
	@DisplayName("no line while a break-free attempt is live: the progress bar is not overwritten")
	void cuffedBreakingFree_noLine() {
		cuffed();
		service.tick(player);
		verifyLines(1);

		attempting.set(true);
		service.tick(player);

		verifyLines(1);
	}

	@Test
	@DisplayName("no line for a player who is offline")
	void cuffedOffline_noLine() {
		cuffed();
		service.tick(player);
		verifyLines(1);

		when(player.isOnline()).thenReturn(false);
		service.tick(player);

		verifyLines(1);
	}

	@Test
	@DisplayName("a player who is not cuffed (NORMAL) gets no cuffed line")
	void notCuffed_noLine() {
		cuffed();
		service.tick(player);
		verifyLines(1);

		registry.setState(PLAYER_ID, DetainmentState.NORMAL);
		when(detainment.isHandcuffed(player)).thenReturn(false);
		service.tick(player);

		verifyLines(1);
	}

	@Test
	@DisplayName("the once-a-second task visits cuffed rows as well as jailed ones")
	void tickAll_visitsCuffedRows() {
		cuffed();
		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);
		bukkit.statics().when(() -> Bukkit.getPlayer(PLAYER_ID)).thenReturn(player);
		service.onInitialize(true);
		ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskTimer(any(Plugin.class), task.capture(), anyLong(), anyLong());

		task.getValue().run();

		verifyLines(1);
	}

	@Test
	@DisplayName("an expired sentence releases first, then sends the Sentence served title (the last title)")
	void sentenceServed_titleAfterRelease() {
		jailed(-5);
		AtomicBoolean released          = new AtomicBoolean(false);
		AtomicBoolean titleAfterRelease = new AtomicBoolean(false);
		AtomicBoolean titleSent         = new AtomicBoolean(false);
		doAnswer(invocation -> {
			released.set(true);
			return null;
		}).when(pipeline).release(player, ReleaseReason.SENTENCE_COMPLETE);
		chat.when(() -> ChatUtil.sendTitle(eq(player), eq("SERVED"), eq("served-sub"))).thenAnswer(invocation -> {
			titleSent.set(true);
			titleAfterRelease.set(released.get());
			return null;
		});

		service.tick(player);

		assertTrue(titleSent.get(), "the Sentence served title is sent");
		assertTrue(titleAfterRelease.get(), "after the release, so the Released title does not replace it");
	}

	@Test
	@DisplayName("a service nobody wired a cuffed line into sends nothing to a cuffed player and never throws")
	void unwired_cuffedTickIsSilent() {
		SentenceService unwired = new SentenceService(mock(JavaPlugin.class), registry, detainment, pipeline, messages,
		                                              mock(DetainmentSoundContract.class), now::get);
		cuffed();

		unwired.tick(player);

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), any(), anyLong()), never());
	}

	@Test
	@DisplayName("a wired line that answers null (the countdown yields) sends nothing")
	void nullLine_sendsNothing() {
		service.setCuffedLine(p -> null);
		cuffed();

		service.tick(player);

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), any(), anyLong()), never());
	}

	@Test
	@DisplayName("a sentence with time left sends no title and no release, only the sentence tick bar as before")
	void jailedTick_unchanged() {
		jailed(120);

		service.tick(player);

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), eq("SENTENCE-TICK"), eq(25L)), times(1));
		verify(pipeline, never()).release(any(), any());
		chat.verify(() -> ChatUtil.sendTitle(any(Player.class), any(), any()), never());
		verifyLines(0);
	}
}
