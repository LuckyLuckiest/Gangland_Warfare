package org.luckyraven.gangland.copsncrooks.record.recognize;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link DeadOrAlive} (0.22.0 lane recognized, P-RECOG-2, D-22-30, D-22-70): while wanted inside a district whose record
 * bounty reaches {@code Record.Dead_Or_Alive}, every cop of {@code getCopsForPlayer(target)} gets
 * {@code setCombatForced(true)} each second, except under the cease-fire / standoff / search / CUFFING guards.
 */
@DisplayName("DeadOrAlive - cops shoot first over the Dead_Or_Alive line")
class DeadOrAliveTest {

	private static final long RADIO_NOW = 5_000L;

	private RecognizeFixture f;
	private CopManager       copManager;
	private DeadOrAlive      doa;
	private CopNpc           cop1;
	private CopNpc           cop2;

	@BeforeEach
	void setUp() {
		f          = new RecognizeFixture();
		copManager = mock(CopManager.class);
		doa        = build(f);
		cop1       = f.cop("Officer Bob", 10.0, f.world);
		cop2       = f.cop("Officer Sue", 12.0, f.world);
		when(copManager.getCopsForPlayer(RecognizeFixture.STEVE)).thenReturn(List.of(cop1, cop2));
		RecognizeFixture.setLevel(f.wanted, 3);
		f.crime("Market", 1000);
	}

	private DeadOrAlive build(RecognizeFixture fixture) {
		return new DeadOrAlive(fixture.plugin, () -> fixture.online, fixture.users, fixture.fx.record,
		                       () -> fixture.fx.settings, fixture.messages, fixture.places, copManager, () -> RADIO_NOW);
	}

	private CopGroup group(boolean ceaseFire, boolean standoff) {
		CopGroup group = mock(CopGroup.class);
		when(group.isCeaseFire()).thenReturn(ceaseFire);
		when(group.isStandoff(RADIO_NOW)).thenReturn(standoff);
		when(copManager.groupOf(RecognizeFixture.STEVE)).thenReturn(group);
		return group;
	}

	@Test
	@DisplayName("wanted, Market bounty 10000 -> every cop of getCopsForPlayer gets setCombatForced(true)")
	void aboveThresholdInDistrict_flagsCops() {
		doa.tick();

		verify(cop1).setCombatForced(true);
		verify(cop2).setCombatForced(true);
		verify(cop1, never()).setCombatForced(false);
	}

	@Test
	@DisplayName("the flag is re-applied on every tick (CopManager resets it on new spawns)")
	void reappliedEveryTick() {
		doa.tick();
		doa.tick();

		verify(cop1, times(2)).setCombatForced(true);
	}

	@Test
	@DisplayName("a bounty one below Dead_Or_Alive (9990) -> no call; exactly 10000 -> flagged")
	void threshold_isInclusive() {
		f.fx.record.serve(RecognizeFixture.STEVE);
		f.crime("Market", 999);

		doa.tick();
		verify(cop1, never()).setCombatForced(anyBoolean());

		f.fx.record.serve(RecognizeFixture.STEVE);
		f.crime("Market", 1000);
		doa.tick();
		verify(cop1).setCombatForced(true);
	}

	@Test
	@DisplayName("not wanted -> no call, no message")
	void notWanted_noCall() {
		RecognizeFixture.setLevel(f.wanted, 0);

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
		verify(f.player, never()).sendMessage(org.mockito.ArgumentMatchers.anyString());
	}

	@Test
	@DisplayName("standing in Docks (bounty 0) while Market holds 10000 -> no call")
	void otherDistrict_noCall() {
		f.places = RecordFixture.placesWith(RecordFixture.district("Docks", 1000));
		doa      = build(f);

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
	}

	@Test
	@DisplayName("only the target's own cops are flagged: another player's chase is untouched")
	void otherPlayersCops_untouched() {
		// Alex is online, wanted and in the same district, but his record holds nothing: his cops are reachable
		Player alex = f.addPlayer(RecognizeFixture.ALEX, "Alex", 1.0, 3);
		f.userOf(alex, 3);
		CopNpc strangers = f.cop("Other", 3.0, f.world);
		when(copManager.getCopsForPlayer(RecognizeFixture.ALEX)).thenReturn(List.of(strangers));

		doa.tick();

		verify(strangers, never()).setCombatForced(anyBoolean());
	}

	@Test
	@DisplayName("the Dead_Or_Alive message goes out once per chase and is logged once; a WantedEnd (endChase) starts a new chase")
	void messageOncePerChase() {
		try (RecordLogCapture log = new RecordLogCapture(DeadOrAlive.class)) {
			doa.tick();
			doa.tick();
			verify(f.player, times(1)).sendMessage("DOA:Market");

			doa.endChase(RecognizeFixture.STEVE);
			doa.tick();

			verify(f.player, times(2)).sendMessage("DOA:Market");
			assertEquals(List.of("RECORD deadoralive Steve district=Market", "RECORD deadoralive Steve district=Market"),
			             log.lines("RECORD deadoralive"));
		}
	}

	@Test
	@DisplayName("forget (quit) drops the chase: the player gets the message again on the next chase")
	void forget_dropsChase() {
		doa.tick();

		doa.forget(RecognizeFixture.STEVE);
		doa.tick();

		verify(f.player, times(2)).sendMessage("DOA:Market");
	}

	@Test
	@DisplayName("cease-fire (surrender): setCombatForced is never called")
	void ceaseFire_noReapply() {
		group(true, false);

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
		verify(cop2, never()).setCombatForced(anyBoolean());
	}

	@Test
	@DisplayName("standoff (group.isStandoff on the radio clock) -> setCombatForced never called")
	void standoff_noReapply() {
		group(false, true);

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
		verify(cop2, never()).setCombatForced(anyBoolean());
	}

	@Test
	@DisplayName("a standoff that begins after DoA raised the flags lowers exactly those flags, once")
	void standoff_releasesTheFlagsItRaised() {
		AtomicBoolean flag1 = RecognizeFixture.statefulFlag(cop1);
		AtomicBoolean flag2 = RecognizeFixture.statefulFlag(cop2);
		doa.tick();
		assertTrue(flag1.get() && flag2.get(), "the rule raised both flags");

		group(false, true);
		doa.tick();
		doa.tick();

		assertFalse(flag1.get());
		assertFalse(flag2.get());
		verify(cop1, times(1)).setCombatForced(false);
		verify(cop1, times(1)).setCombatForced(true);
	}

	@Test
	@DisplayName("a flag another system raised (already true before DoA's first tick) is never lowered by a standoff")
	void standoff_neverLowersAFlagItDidNotRaise() {
		AtomicBoolean flag = RecognizeFixture.statefulFlag(cop1);
		flag.set(true);
		doa.tick();

		group(false, true);
		doa.tick();

		assertTrue(flag.get());
		verify(cop1, never()).setCombatForced(false);
	}

	@Test
	@DisplayName("when the standoff ends the flags are raised again on the next tick")
	void standoffEnds_reflags() {
		AtomicBoolean flag  = RecognizeFixture.statefulFlag(cop1);
		CopGroup      group = group(false, false);
		doa.tick();
		when(group.isStandoff(RADIO_NOW)).thenReturn(true);
		doa.tick();
		assertFalse(flag.get(), "released during the standoff");

		when(group.isStandoff(RADIO_NOW)).thenReturn(false);
		doa.tick();

		assertTrue(flag.get());
		verify(cop1, times(2)).setCombatForced(true);
	}

	@Test
	@DisplayName("judge r2: a standoff after the suspect left the DoA district still lowers the flags DoA raised")
	void standoffOutsideDistrict_lowersRaisedFlags() {
		AtomicBoolean flag = RecognizeFixture.statefulFlag(cop1);
		org.luckyraven.gangland.data.region.PlaceRegion[] here = {RecordFixture.district("Market", 1000)};
		f.places = RecordFixture.placesWith(here);
		doa      = build(f);
		doa.tick();
		assertTrue(flag.get(), "raised inside the district");

		here[0] = RecordFixture.district("Docks", 1000);
		group(false, true);
		doa.tick();

		assertFalse(flag.get());
		verify(cop1, times(1)).setCombatForced(false);
	}

	@Test
	@DisplayName("judge r2: a cease-fire after the suspect left the DoA district still lowers the flags DoA raised")
	void ceaseFireOutsideDistrict_lowersRaisedFlags() {
		AtomicBoolean flag = RecognizeFixture.statefulFlag(cop1);
		org.luckyraven.gangland.data.region.PlaceRegion[] here = {RecordFixture.district("Market", 1000)};
		f.places = RecordFixture.placesWith(here);
		doa      = build(f);
		doa.tick();

		here[0] = RecordFixture.district("Docks", 1000);
		group(true, false);
		doa.tick();

		assertFalse(flag.get());
		verify(cop1, times(1)).setCombatForced(false);
	}

	@Test
	@DisplayName("judge r2: a group cop already hunting another player is never flagged for this suspect")
	void groupCopOnOtherTarget_notFlagged() {
		when(cop2.getTargetPlayerId()).thenReturn(RecognizeFixture.ALEX);

		doa.tick();

		verify(cop1).setCombatForced(true);
		verify(cop2, never()).setCombatForced(anyBoolean());
	}

	@Test
	@DisplayName("judge r2: no Dead_Or_Alive message while a cease-fire skips the flag")
	void ceaseFire_noMessage() {
		group(true, false);

		doa.tick();

		verify(f.player, never()).sendMessage(org.mockito.ArgumentMatchers.anyString());
	}

	@Test
	@DisplayName("C-66 Q1: a cease-fire after DoA lowers exactly the flags DoA raised, once")
	void ceaseFire_lowersRaisedFlags() {
		AtomicBoolean flag = RecognizeFixture.statefulFlag(cop1);
		doa.tick();
		group(true, false);
		doa.tick();
		assertFalse(flag.get());
		verify(cop1, times(1)).setCombatForced(true);
		verify(cop1, times(1)).setCombatForced(false);
	}

	@Test
	@DisplayName("endChase (wanted end) lowers the flags DoA raised")
	void endChase_lowersRaisedFlags() {
		AtomicBoolean flag = RecognizeFixture.statefulFlag(cop1);
		doa.tick();
		assertTrue(flag.get());
		doa.endChase(RecognizeFixture.STEVE);
		assertFalse(flag.get());
		verify(cop1).setCombatForced(false);
	}

	@Test
	@DisplayName("reload switching Dead_Or_Alive off lowers the flags DoA raised")
	void reloadOff_lowersRaisedFlags() {
		AtomicBoolean flag = RecognizeFixture.statefulFlag(cop1);
		doa.tick();
		assertTrue(flag.get());
		f.fx.settings = RecordFixture.with(true, 10.0, 1000, 0, 0.25, 1.0);
		doa.tick();
		assertFalse(flag.get());
		verify(cop1).setCombatForced(false);
	}

	@Test
	@DisplayName("a group that is neither in cease-fire nor standoff is flagged as without a group")
	void quietGroup_flagged() {
		group(false, false);

		doa.tick();

		verify(cop1).setCombatForced(true);
	}

	@Test
	@DisplayName("post-escape search (copManager.isSearching(target)) -> no call")
	void searching_noReapply() {
		when(copManager.isSearching(RecognizeFixture.STEVE)).thenReturn(true);

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
	}

	@Test
	@DisplayName("one cop in CUFFING is skipped, the other cops are flagged")
	void cuffingCop_skipped() {
		when(cop1.getCurrentState()).thenReturn(CopState.CUFFING);

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
		verify(cop2).setCombatForced(true);
	}

	@Test
	@DisplayName("a player without a user, or with no cops, is skipped without an error")
	void noUserNoCops_noError() {
		Player ghost = f.addPlayer(RecognizeFixture.ALEX, "Alex", 1.0, 0);
		when(f.users.getUser(ghost)).thenReturn(null);
		when(copManager.getCopsForPlayer(RecognizeFixture.STEVE)).thenReturn(List.of());

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
	}

	@Test
	@DisplayName("a player whose location has no world is skipped")
	void nullWorld_skipped() {
		when(f.player.getLocation()).thenReturn(new org.bukkit.Location(null, 0, 64, 0));

		doa.tick();

		verify(cop1, never()).setCombatForced(anyBoolean());
	}

	// ---- the pure rule ----

	@Test
	@DisplayName("applies: wanted, bounty at the positive threshold, record enabled")
	void applies_rule() {
		assertTrue(DeadOrAlive.applies(RecordFixture.spec(), true, 10_000));
		assertTrue(DeadOrAlive.applies(RecordFixture.spec(), true, 12_000));
		assertFalse(DeadOrAlive.applies(RecordFixture.spec(), true, 9_999));
		assertFalse(DeadOrAlive.applies(RecordFixture.spec(), false, 12_000));
	}

	@Test
	@DisplayName("applies: Enabled false, Dead_Or_Alive 0 or negative never apply, even at bounty 0")
	void applies_switchedOff() {
		assertFalse(DeadOrAlive.applies(RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0), true, 50_000));
		assertFalse(DeadOrAlive.applies(RecordFixture.with(true, 10.0, 1000, 0, 0.25, 1.0), true, 0));
		assertFalse(DeadOrAlive.applies(RecordFixture.with(true, 10.0, 1000, -1, 0.25, 1.0), true, 0));
	}

	// ---- lifecycle ----

	@Nested
	@DisplayName("lifecycle")
	class Lifecycle {

		private BukkitStatics   bukkit;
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
		@DisplayName("onInitialize starts one synchronous 20-tick task, never async; a reload does not add another")
		void startsOneSyncTask() {
			doa.onInitialize(true);
			doa.onInitialize(false);

			verify(scheduler, times(1)).runTaskTimer(eq(f.plugin), any(Runnable.class), eq(20L), eq(20L));
			verify(scheduler, never()).runTaskTimerAsynchronously(any(org.bukkit.plugin.Plugin.class), any(Runnable.class),
			                                                      anyLong(), anyLong());
		}

		@Test
		@DisplayName("a reload (onClear, then onInitialize(false)) cancels the old task and starts a new one")
		void reloadRestartsTheTask() {
			doa.onInitialize(true);
			doa.onClear();
			doa.onInitialize(false);

			verify(scheduler, times(2)).runTaskTimer(eq(f.plugin), any(Runnable.class), eq(20L), eq(20L));
			verify(task).cancel();
		}

		@Test
		@DisplayName("onClear cancels the task and forgets the chases (the message is owed again)")
		void clearCancelsAndForgets() {
			doa.onInitialize(true);
			doa.tick();

			doa.onClear();
			doa.tick();

			verify(task).cancel();
			verify(f.player, times(2)).sendMessage("DOA:Market");
		}
	}
}
