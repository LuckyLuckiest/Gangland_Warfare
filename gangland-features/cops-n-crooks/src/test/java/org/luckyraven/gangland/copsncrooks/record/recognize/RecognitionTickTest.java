package org.luckyraven.gangland.copsncrooks.record.recognize;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link RecognitionTick} (0.22.0 lane recognized, P-RECOG-1, D-22-28/29): a zero-star record holder is started at one
 * star by a live cop that sees him inside the district whose record bounty reaches {@code Record.Recognized}.
 */
@DisplayName("RecognitionTick - recognized on sight")
class RecognitionTickTest {

	private static final long SECOND = 1000L;

	private RecognizeFixture f;
	private WantedStars      stars;
	private final Set<UUID>  held = new HashSet<>();
	private RecognitionTick  tick;

	@BeforeEach
	void setUp() {
		f     = new RecognizeFixture();
		stars = mock(WantedStars.class);
		when(stars.raise(any(), anyInt(), any())).thenReturn(1);
		tick = build(f);
	}

	private RecognitionTick build(RecognizeFixture fixture) {
		return new RecognitionTick(fixture.plugin, () -> fixture.online, fixture.users, stars, fixture.fx.record,
		                           () -> fixture.fx.settings, fixture.messages, fixture.places, () -> fixture.cops,
		                           held::contains, fixture.clock::get);
	}

	private CopNpc sightedCop() {
		CopNpc cop = f.cop("Officer Bob", 10.0, f.world);
		f.cops.add(cop);
		return cop;
	}

	@Test
	@DisplayName("0 stars, Market bounty 1500 >= 1000, a cop 10 blocks away with line of sight -> one star, cause RECOGNIZED, title")
	void recordHolderSeenByCop_getsOneStar() {
		f.crime("Market", 150);
		sightedCop();

		tick.tick();

		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
		verify(f.player).sendTitle(startsWith("TITLE:Market"), anyString(), anyInt(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("logs 'RECORD recognized <p> district=<d> cop=<callsign>' once")
	void recognitionIsLogged() {
		f.crime("Market", 150);
		sightedCop();

		try (RecordLogCapture log = new RecordLogCapture(RecognitionTick.class)) {
			tick.tick();

			assertEquals(java.util.List.of("RECORD recognized Steve district=Market cop=Officer Bob"),
			             log.lines("RECORD recognized"));
		}
	}

	@Test
	@DisplayName("a bounty exactly at Record.Recognized (1000) recognizes; 900 does not")
	void threshold_isInclusive_belowIsNothing() {
		f.crime("Market", 90);
		sightedCop();

		tick.tick();
		verifyNoInteractions(stars);
		verify(f.player, never()).sendTitle(anyString(), anyString(), anyInt(), anyInt(), anyInt());

		f.crime("Market", 10);
		tick.tick();
		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("a wall on the rayTraceBlocks line -> nothing")
	void noLineOfSight_nothing() {
		f.crime("Market", 150);
		sightedCop();
		f.wallBetween();

		tick.tick();

		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("a dead player is never starred")
	void deadPlayer_nothing() {
		f.crime("Market", 150);
		sightedCop();
		when(f.player.isDead()).thenReturn(true);
		tick.tick();
		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("a downed player is never starred")
	void downedPlayer_nothing() {
		f.crime("Market", 150);
		sightedCop();
		org.luckyraven.gangland.core.downed.DownedPlayerRegistry.add(RecognizeFixture.STEVE);
		try {
			tick.tick();
			verifyNoInteractions(stars);
		} finally {
			org.luckyraven.gangland.core.downed.DownedPlayerRegistry.remove(RecognizeFixture.STEVE);
		}
	}

	@Test
	@DisplayName("a spectator or creative player is never starred")
	void spectatorAndCreative_nothing() {
		f.crime("Market", 150);
		sightedCop();
		when(f.player.getGameMode()).thenReturn(org.bukkit.GameMode.SPECTATOR);
		tick.tick();
		when(f.player.getGameMode()).thenReturn(org.bukkit.GameMode.CREATIVE);
		tick.tick();
		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("already wanted (2 stars) -> untouched")
	void alreadyWanted_nothing() {
		f.crime("Market", 150);
		sightedCop();
		RecognizeFixture.setLevel(f.wanted, 2);

		tick.tick();

		verifyNoInteractions(stars);
		verify(f.player, never()).sendTitle(anyString(), anyString(), anyInt(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("no cop at all -> nothing")
	void noCops_nothing() {
		f.crime("Market", 150);

		tick.tick();

		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("a cop beyond Recognize.Sight_Range (24) -> nothing; inside it -> recognized")
	void sightRange_isHonoured() {
		f.crime("Market", 150);
		f.cops.add(f.cop("Far", 25.0, f.world));

		tick.tick();
		verifyNoInteractions(stars);

		f.cops.add(f.cop("Near", 23.0, f.world));
		tick.tick();
		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("Market bounty 5000 but standing in Docks -> nothing")
	void otherDistrictBountyIgnored() {
		f.crime("Market", 500);
		f.places = RecordFixture.placesWith(RecordFixture.district("Docks", 1000));
		tick = build(f);
		sightedCop();

		tick.tick();

		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("standing outside every district counts the No_District bounty ('City')")
	void outsideEveryDistrict_usesNoDistrictBounty() {
		f.crime(null, 150);
		f.places = RecordFixture.placesWith();
		tick = build(f);
		sightedCop();

		tick.tick();

		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
		verify(f.player).sendTitle(startsWith("TITLE:City"), anyString(), anyInt(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("a second check inside Cooldown_Seconds (120) does nothing; after it, the player is recognized again")
	void cooldownAfterRecognition() {
		f.crime("Market", 150);
		sightedCop();

		tick.tick();
		f.clock.addAndGet(60 * SECOND);
		tick.tick();
		verify(stars, times(1)).raise(f.user, 1, WantedCause.RECOGNIZED);

		f.clock.addAndGet(61 * SECOND);
		tick.tick();
		verify(stars, times(2)).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("an arrest starts the cooldown: nothing for 120 s, then recognition works again")
	void cooldownAfterArrest() {
		f.crime("Market", 150);
		sightedCop();

		tick.onArrest(RecognizeFixture.STEVE);
		tick.tick();
		f.clock.addAndGet(119 * SECOND);
		tick.tick();
		verifyNoInteractions(stars);

		f.clock.addAndGet(2 * SECOND);
		tick.tick();
		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("forget (quit) drops the cooldown")
	void forget_dropsCooldown() {
		f.crime("Market", 150);
		sightedCop();
		tick.tick();

		tick.forget(RecognizeFixture.STEVE);
		tick.tick();

		verify(stars, times(2)).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("a raise another plugin cancelled (returns 0): no title, no cooldown, no log; the next second tries again")
	void cancelledRaise_noTitleNoCooldownNoLog() {
		f.crime("Market", 150);
		sightedCop();
		when(stars.raise(any(), anyInt(), any())).thenReturn(0);

		try (RecordLogCapture log = new RecordLogCapture(RecognitionTick.class)) {
			tick.tick();
			tick.tick();

			assertTrue(log.lines("RECORD recognized").isEmpty());
		}

		verify(stars, times(2)).raise(f.user, 1, WantedCause.RECOGNIZED);
		verify(f.player, never()).sendTitle(anyString(), anyString(), anyInt(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("a cuffed, in-transit or jailed player (held) is never recognized")
	void heldPlayer_nothing() {
		f.crime("Market", 150);
		sightedCop();
		held.add(RecognizeFixture.STEVE);

		tick.tick();

		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("a player without a user (offline or not loaded) is skipped without an error; the others are still served")
	void playerWithoutUser_skipped() {
		Player ghost = f.addPlayer(RecognizeFixture.ALEX, "Alex", 1.0, 0);
		when(f.users.getUser(ghost)).thenReturn(null);
		f.crime("Market", 150);
		sightedCop();

		tick.tick();

		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("a player whose location has no world is skipped without an error")
	void nullWorld_skipped() {
		f.crime("Market", 150);
		sightedCop();
		when(f.player.getLocation()).thenReturn(new Location(null, 0, 64, 0));
		when(f.player.getWorld()).thenReturn(null);

		tick.tick();

		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("a cop in another world (Location.distance would throw) and a cop without an entity are ignored")
	void copInOtherWorldOrWithoutEntity_ignored() {
		f.crime("Market", 150);
		World nether = RecordFixture.world("nether");
		f.cops.add(f.cop("Elsewhere", 5.0, nether));
		CopNpc hollow = mock(CopNpc.class);
		when(hollow.getEntity()).thenReturn(null);
		f.cops.add(hollow);

		tick.tick();
		verifyNoInteractions(stars);

		sightedCop();
		tick.tick();
		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("with several cops the one that sees him is named in the log")
	void severalCops_theSeeingOneIsNamed() {
		f.crime("Market", 150);
		f.cops.add(f.cop("Too Far", 40.0, f.world));
		sightedCop();

		try (RecordLogCapture log = new RecordLogCapture(RecognitionTick.class)) {
			tick.tick();

			assertEquals(java.util.List.of("RECORD recognized Steve district=Market cop=Officer Bob"),
			             log.lines("RECORD recognized"));
		}
	}

	// ---- the pure core ----

	@Test
	@DisplayName("decide: RECOGNIZE only when every condition holds")
	void decide_allConditions() {
		RecordSettings spec = RecordFixture.spec();

		assertEquals(RecognitionTick.Decision.RECOGNIZE, RecognitionTick.decide(spec, 0, 1500, false, true));
		assertEquals(RecognitionTick.Decision.RECOGNIZE, RecognitionTick.decide(spec, 0, 1000, false, true));
		assertEquals(RecognitionTick.Decision.NONE, RecognitionTick.decide(spec, 0, 999, false, true));
		assertEquals(RecognitionTick.Decision.NONE, RecognitionTick.decide(spec, 1, 1500, false, true));
		assertEquals(RecognitionTick.Decision.NONE, RecognitionTick.decide(spec, 0, 1500, true, true));
		assertEquals(RecognitionTick.Decision.NONE, RecognitionTick.decide(spec, 0, 1500, false, false));
	}

	@Test
	@DisplayName("decide: Enabled false, Recognized 0 or a negative Recognized never recognize, even at bounty 0")
	void decide_switchedOff() {
		assertEquals(RecognitionTick.Decision.NONE,
		             RecognitionTick.decide(RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0), 0, 5000, false, true));
		assertEquals(RecognitionTick.Decision.NONE,
		             RecognitionTick.decide(RecordFixture.with(true, 10.0, 0, 10000, 0.25, 1.0), 0, 0, false, true));
		assertEquals(RecognitionTick.Decision.NONE,
		             RecognitionTick.decide(RecordFixture.with(true, 10.0, -5, 10000, 0.25, 1.0), 0, 0, false, true));
	}

	// ---- lifecycle: a sync repeating task, started once, cancelled on clear ----

	@Nested
	@DisplayName("lifecycle")
	class Lifecycle {

		private BukkitStatics  bukkit;
		private BukkitScheduler scheduler;
		private BukkitTask      task;

		@BeforeEach
		void install() {
			bukkit    = BukkitStatics.install();
			scheduler = mock(BukkitScheduler.class);
			task      = mock(BukkitTask.class);
			bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);
			when(scheduler.runTaskTimer(any(org.bukkit.plugin.Plugin.class), any(Runnable.class), anyLong(), anyLong()))
					.thenReturn(task);
		}

		@AfterEach
		void uninstall() {
			bukkit.close();
		}

		@Test
		@DisplayName("onInitialize starts one synchronous 20-tick task (never async: the tick touches the world); a reload does not add another")
		void startsOneSyncTask() {
			tick.onInitialize(true);
			tick.onInitialize(false);

			verify(scheduler, times(1)).runTaskTimer(eq(f.plugin), any(Runnable.class), eq(20L), eq(20L));
			verify(scheduler, never()).runTaskTimerAsynchronously(any(org.bukkit.plugin.Plugin.class), any(Runnable.class),
			                                                      anyLong(), anyLong());
		}

		@Test
		@DisplayName("a reload (onClear, then onInitialize(false)) cancels the old task and starts a new one")
		void reloadRestartsTheTask() {
			tick.onInitialize(true);
			tick.onClear();
			tick.onInitialize(false);

			verify(scheduler, times(2)).runTaskTimer(eq(f.plugin), any(Runnable.class), eq(20L), eq(20L));
			verify(task).cancel();
		}

		@Test
		@DisplayName("onClear cancels the task and drops the cooldowns")
		void clearCancelsAndDropsState() {
			f.crime("Market", 150);
			sightedCop();
			tick.onInitialize(true);
			tick.tick();

			tick.onClear();
			tick.tick();

			verify(task).cancel();
			verify(stars, times(2)).raise(f.user, 1, WantedCause.RECOGNIZED);
		}
	}
}
