package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * P-K9-4/5/6 (OB-1 d, e, f): the pair's state and check clock, pure, every time injected (DESIGN-k9-carrier 2.2, 2.3).
 * Settings are {@link K9Settings#DEFAULT}: check every 5 s, overdue 20 s, return 40 s, answer radius 32.
 */
@DisplayName("K9Unit - the pair's state machine and recurring check clock")
class K9UnitTest {

	private static final K9Settings S = K9Settings.DEFAULT;

	private World   world;
	private CopNpc  handler;
	private K9Dog   dog;
	private K9Unit  unit;
	private Location goal;

	@BeforeEach
	void setUp() {
		world   = mock(World.class);
		handler = mock(CopNpc.class);
		dog     = mock(K9Dog.class);
		goal    = new Location(world, 30, 64, 0);
		unit    = new K9Unit(mock(CopGroup.class), handler, dog, 0L);
	}

	private Location at(double x) {
		return new Location(world, x, 64, 0);
	}

	@Test
	@DisplayName("a fresh pair is at HEEL, not worried, not down, and may be sent at once")
	void freshPairIsAtHeel() {
		assertEquals(K9Unit.State.HEEL, unit.state());
		assertFalse(unit.worried());
		assertFalse(unit.dogDown());
		assertSame(handler, unit.handler());
		assertSame(dog, unit.dog());
		assertTrue(unit.canSend(0L));
	}

	@Test
	@DisplayName("send(ATTACK) starts the errand: state, sentAt = lastAnswerAt = now, first check one interval on, cannot be sent again")
	void sendStartsTheErrand() {
		unit.send(K9Unit.State.ATTACK, goal, 1_000L, 5);

		assertEquals(K9Unit.State.ATTACK, unit.state());
		assertEquals(1_000L, unit.sentAt());
		assertEquals(1_000L, unit.lastAnswerAt());
		assertEquals(6_000L, unit.nextCheckAt());
		assertFalse(unit.canSend(1_000L), "out on an errand");
	}

	@Test
	@DisplayName("send accepts ATTACK and TRACK only")
	void sendOnlyAttackOrTrack() {
		assertThrows(IllegalArgumentException.class, () -> unit.send(K9Unit.State.HEEL, goal, 0L, 5));
		assertThrows(IllegalArgumentException.class, () -> unit.send(K9Unit.State.RETURN, goal, 0L, 5));
	}

	@Test
	@DisplayName("P-K9-5 HEEL never checks, at any time")
	void heelNeverChecks() {
		assertEquals(K9Unit.Check.NONE, unit.check(1_000_000L, S));
		assertFalse(unit.checkDue(1_000_000L));
	}

	@Test
	@DisplayName("P-K9-5 sent at 0 with a 5 s interval: check(4999) is NONE and not due, 5000 is due")
	void checkBeforeDue_none() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);

		assertFalse(unit.checkDue(4_999L));
		assertEquals(K9Unit.Check.NONE, unit.check(4_999L, S));
		assertTrue(unit.checkDue(5_000L));
	}

	@Test
	@DisplayName("P-K9-6 silent to Overdue_Seconds: WORRIED at 20 s, worried flag set, NONE again at 25 s (once per errand)")
	void silentPastOverdue_worriedOncePerErrand() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);

		assertEquals(K9Unit.Check.WORRIED, unit.check(20_000L, S));
		assertTrue(unit.worried());
		assertEquals(K9Unit.Check.NONE, unit.check(25_000L, S));
	}

	@Test
	@DisplayName("P-K9-5 an answer at 15 s resets the silence: the check at 20 s is not WORRIED")
	void answerResetsSilence() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);
		unit.answer(at(10), 15_000L);

		assertEquals(K9Unit.Check.NONE, unit.check(20_000L, S));
		assertFalse(unit.worried());
	}

	@Test
	@DisplayName("P-K9-5 an errand that is silent and long overdue: WORRIED wins over RECALL when both are due")
	void worriedAndRecallBothDue_worriedWins() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);

		assertEquals(K9Unit.Check.WORRIED, unit.check(60_000L, S));
		assertTrue(unit.worried());
	}

	@ParameterizedTest
	@EnumSource(value = K9Unit.State.class, names = {"ATTACK", "TRACK"})
	@DisplayName("P-K9-5 out to Return_Seconds while answering every 4 s: RECALL at 40 s, from ATTACK and from TRACK")
	void outPastReturn_recall(K9Unit.State task) {
		unit.send(task, goal, 0L, 5);
		for (long t = 4_000L; t <= 36_000L; t += 4_000L) {
			unit.answer(at(10), t);
		}

		assertEquals(K9Unit.Check.RECALL, unit.check(40_000L, S));
		assertFalse(unit.worried());
	}

	@Test
	@DisplayName("P-K9-5 RECALL is for ATTACK/TRACK only: a dog already in RETURN is never recalled again")
	void returnStateNeverRecalls() {
		unit.send(K9Unit.State.TRACK, goal, 0L, 5);
		unit.recall(5_000L);
		unit.answer(at(10), 44_000L);

		assertEquals(K9Unit.Check.NONE, unit.check(45_000L, S));
	}

	@Test
	@DisplayName("P-K9-4 back clears worried, returns to HEEL, and the send cooldown runs 5 s")
	void backClearsWorriedStartsCooldown() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);
		assertEquals(K9Unit.Check.WORRIED, unit.check(20_000L, S));
		unit.recall(20_000L);

		unit.back(30_000L);

		assertFalse(unit.worried());
		assertEquals(K9Unit.State.HEEL, unit.state());
		assertFalse(unit.canSend(34_999L));
		assertTrue(unit.canSend(30_000L + K9Unit.SEND_COOLDOWN_MS));
		assertEquals(5_000L, K9Unit.SEND_COOLDOWN_MS);
	}

	@Test
	@DisplayName("a pair whose dog died unseen cannot be sent")
	void canSendFalseWhenDogDown() {
		unit.dogDownUnseen();

		assertTrue(unit.dogDown());
		assertFalse(unit.canSend(1_000_000L));
	}

	@Test
	@DisplayName("P-K9-6 dogDownUnseen mid-errand: the next due check past Overdue_Seconds is WORRIED")
	void dogDownThenDueCheck_worried() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);
		unit.dogDownUnseen();

		assertEquals(K9Unit.Check.NONE, unit.check(10_000L, S), "still inside the silence window");
		assertEquals(K9Unit.Check.WORRIED, unit.check(20_000L, S));
		assertTrue(unit.worried());
	}

	@Test
	@DisplayName("P-K9-8 handOver gives the pair a new handler and keeps the errand and its clock")
	void handOverKeepsClock() {
		unit.send(K9Unit.State.ATTACK, goal, 1_000L, 5);
		unit.answer(at(10), 3_000L);
		CopNpc other = mock(CopNpc.class);

		unit.handOver(other);

		assertSame(other, unit.handler());
		assertEquals(K9Unit.State.ATTACK, unit.state());
		assertEquals(1_000L, unit.sentAt());
		assertEquals(6_000L, unit.nextCheckAt());
		assertEquals(3_000L, unit.lastAnswerAt());
	}

	@Test
	@DisplayName("P-K9-5 a check after a 60 s gap advances nextCheckAt past now, on the interval grid")
	void catchUpAdvancesNextCheck() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);
		unit.answer(at(10), 59_000L);

		unit.check(60_000L, S);

		assertTrue(unit.nextCheckAt() > 60_000L);
		assertEquals(65_000L, unit.nextCheckAt());
	}

	@Test
	@DisplayName("P-K9-4 recall(7000) puts the pair at RETURN with returnStartedAt 7000")
	void recallSetsReturnStartedAt() {
		unit.send(K9Unit.State.TRACK, goal, 0L, 5);

		unit.recall(7_000L);

		assertEquals(K9Unit.State.RETURN, unit.state());
		assertEquals(7_000L, unit.returnStartedAt());
	}

	@Test
	@DisplayName("P-K9-5 RETURN for Return_Seconds or longer: the hearing answer no longer counts, so the pair goes WORRIED at overdue")
	void longReturnIgnoresHearing_goesWorried() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);
		unit.recall(5_000L);

		assertTrue(unit.hear(at(5), at(0), 10_000L, S), "10 s into the return it is still heard");
		assertEquals(10_000L, unit.lastAnswerAt());

		assertFalse(unit.hear(at(5), at(0), 45_000L, S), "40 s in RETURN: near but cannot get back");
		assertEquals(10_000L, unit.lastAnswerAt(), "the ignored hearing did not refresh the answer");
		assertEquals(K9Unit.Check.WORRIED, unit.check(45_000L, S));
	}

	@Test
	@DisplayName("P-K9-5 hear: a far dog, a dead dog (null location) and another world are not heard; a near one is")
	void hear_radiusAndWorld() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);

		assertFalse(unit.hear(at(40), at(0), 5_000L, S), "40 blocks > Answer_Radius 32");
		assertFalse(unit.hear(null, at(0), 5_000L, S), "dead or invalid dog");
		assertFalse(unit.hear(new Location(mock(World.class), 1, 64, 0), at(0), 5_000L, S), "other world");
		assertEquals(0L, unit.lastAnswerAt());

		Location near = at(31);
		assertTrue(unit.hear(near, at(0), 5_000L, S));
		assertEquals(5_000L, unit.lastAnswerAt());
		assertEquals(near, unit.lastAnswerSpot());
	}

	@Test
	@DisplayName("never heard: lastAnswerSpot is the spot it was sent toward")
	void lastAnswerSpot_defaultsToSendGoal() {
		unit.send(K9Unit.State.TRACK, goal, 0L, 5);

		assertEquals(goal, unit.lastAnswerSpot());
	}

	@Test
	@DisplayName("answer(where, now) refreshes lastAnswerAt and lastAnswerSpot")
	void answerRefreshes() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);
		Location where = at(12);

		unit.answer(where, 8_000L);

		assertEquals(8_000L, unit.lastAnswerAt());
		assertEquals(where, unit.lastAnswerSpot());
	}

	@Test
	@DisplayName("K9 m4: sentSpot is the send goal and no answer ever moves it, unlike lastAnswerSpot")
	void sentSpot_setBySendOnly() {
		unit.send(K9Unit.State.ATTACK, goal, 0L, 5);
		unit.answer(at(12), 8_000L);

		assertSame(goal, unit.sentSpot());
		assertEquals(at(12), unit.lastAnswerSpot());
	}

	@Test
	@DisplayName("K9 m2: resetStuck zeroes the still-tick count and the unstick fires")
	void resetStuck_zeroesBothCounters() {
		unit.observe(at(0));
		unit.observe(at(0));
		assertFalse(unit.stuck(true, 0.1, 2));
		assertTrue(unit.stuck(true, 0.1, 2));
		assertEquals(1, unit.stuckFires());

		unit.resetStuck();

		assertEquals(0, unit.stuckFires());
		assertFalse(unit.stuck(true, 0.1, 2), "the still-tick count restarted from zero");
	}

	@Test
	@DisplayName("advanceTrack moves the scent cursor")
	void advanceTrack_movesCursor() {
		unit.send(K9Unit.State.TRACK, goal, 0L, 5);

		unit.advanceTrack(12_345L);

		assertEquals(12_345L, unit.trackCursor());
	}

	@Test
	@DisplayName("T-1077: the first stuck line is due at once, a second within 5 s is not, one after 5 s is")
	void stuckLogDue_firstCall_true() {
		assertTrue(unit.stuckLogDue(1_000L));
		assertFalse(unit.stuckLogDue(4_000L));
		assertTrue(unit.stuckLogDue(6_000L));
	}
}
