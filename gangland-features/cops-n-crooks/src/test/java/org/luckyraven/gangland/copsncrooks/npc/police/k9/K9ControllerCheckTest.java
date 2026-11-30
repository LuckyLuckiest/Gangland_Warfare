package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-K9-5 (OB-1 e), P-K9-6 (OB-1 f), P-K9-7, P-K9-8: the recurring check, the worried fan-out, a hurt or dead dog and a
 * handler who leaves. The 1 Hz body is driven by {@code fx.seconds(n)}; the dog far from its handler (x=100, beyond
 * Answer_Radius 32) is the silent one.
 */
@DisplayName("K9Controller - recurring check, worried fan-out, dog hit or dead, handler gone")
class K9ControllerCheckTest {

	private static final Pattern CHECK = Pattern.compile("K9 Bandit check out=(\\d+) silent=(\\d+) result=(\\w+)");

	private K9Fixture fx;
	private K9Log     log;

	@BeforeEach
	void setUp() {
		fx  = new K9Fixture();
		log = new K9Log();
	}

	@AfterEach
	void tearDown() {
		log.close();
	}

	/** An attack whose dog then goes far away and silent. */
	private K9Unit silentAttack() {
		K9Unit unit = fx.sendAttack();
		fx.moveDog(100);
		return unit;
	}

	private List<Long> checkOuts() {
		List<Long> outs = new ArrayList<>();
		for (String line : log.matching(CHECK.pattern())) {
			Matcher m = CHECK.matcher(line);
			if (m.matches()) outs.add(Long.parseLong(m.group(1)));
		}
		return outs;
	}

	// ── P-K9-5 recurring check ───────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-5 check_recurringEveryInterval: second() over 20 s with Check_Interval 5 -> 4 check lines at out=5000..20000, nextCheckAt advances")
	void check_recurringEveryInterval() {
		K9Unit unit = fx.sendAttack();

		fx.seconds(20);

		assertEquals(List.of(5_000L, 10_000L, 15_000L, 20_000L), checkOuts());
		assertEquals(4, log.matching("K9 Bandit check out=\\d+ silent=0 result=NONE").size(),
		             "a dog near its handler is heard at every check");
		assertEquals(K9Fixture.T0 + 25_000L, unit.nextCheckAt());
	}

	@ParameterizedTest
	@ValueSource(ints = {5, 20})
	@DisplayName("P-K9-5 check times do not depend on AI_Tick_Rate: the same scenario at rate 5 (4 AI ticks per second) and 20 (1 per second) checks at the same moments")
	void checkTimes_independentOfAiTickRate(int rate) {
		when(fx.provider.getAiTickRate()).thenReturn(rate);
		fx.sendAttack();

		for (int s = 0; s < 20; s++) {
			for (int i = 0; i < 20 / rate; i++) fx.tick();
			fx.advance(1_000L);
			fx.controller.second();
		}

		assertEquals(List.of(5_000L, 10_000L, 15_000L, 20_000L), checkOuts());
	}

	@Test
	@DisplayName("P-K9-5 out for Return_Seconds while still answering: RECALL at 40 s -> RETURN and K9_Recall")
	void check_recall_returnsDog() {
		K9Unit unit = fx.sendAttack();

		fx.seconds(39);
		fx.said("K9_Recall", 0);
		fx.seconds(1);

		assertEquals(K9Unit.State.RETURN, unit.state());
		fx.said("K9_Recall", 1);
		assertEquals(1, log.matching("K9 Bandit check out=40000 silent=0 result=RECALL").size());
		verify(fx.copManager, never()).fanOutToAttack(any(), any());
	}

	// ── P-K9-6 worried ───────────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-6 worried_fansOutOnce: silent past Overdue_Seconds -> K9_Overdue once, fanOutToAttack(group, lastAnswerSpot) once, dog recalled; never again this errand")
	void worried_fansOutOnce() {
		K9Unit unit = silentAttack();

		fx.seconds(19);
		fx.said("K9_Overdue", 0);
		fx.seconds(1);

		fx.said("K9_Overdue", 1);
		verify(fx.copManager, times(1)).fanOutToAttack(eq(fx.group), argThat((Location l) -> l.getX() == 10.0));
		assertTrue(unit.worried());
		assertEquals(K9Unit.State.RETURN, unit.state(), "a live dog is recalled");
		assertEquals(1, log.matching("K9 Bandit check out=20000 silent=20000 result=WORRIED").size());
		assertEquals(1, log.matching("K9 Bandit fanout spot=\\S+ mode=fight").size());

		fx.seconds(30);

		fx.said("K9_Overdue", 1);
		verify(fx.copManager, times(1)).fanOutToAttack(any(), any());
	}

	@Test
	@DisplayName("P-K9-6 a fan-out that only tips (post-escape search, cease-fire, standoff) is logged as mode=tip")
	void worried_tipMode() {
		when(fx.copManager.fanOutToAttack(any(), any())).thenReturn(CopManager.FanOut.TIP);
		silentAttack();

		fx.seconds(20);

		assertEquals(1, log.matching("K9 Bandit fanout spot=\\S+ mode=tip").size());
	}

	@Test
	@DisplayName("P-K9-6 worried, then the dog reaches the handler: HEEL, K9_Back once, worried cleared")
	void worried_thenBack_saysK9Back() {
		K9Unit unit = silentAttack();
		fx.seconds(20);
		assertTrue(unit.worried());

		fx.moveDog(2);
		fx.tick();

		assertEquals(K9Unit.State.HEEL, unit.state());
		assertFalse(unit.worried());
		fx.said("K9_Back", 1);
	}

	@Test
	@DisplayName("P-K9-6 worried over a dog that is down (died unseen): the party fans out and the unit is closed")
	void worried_dogDown_closesUnit() {
		K9Unit unit = fx.sendAttack();
		fx.controller.onDogDeath(unit, null);

		fx.seconds(20);

		fx.said("K9_Overdue", 1);
		verify(fx.copManager, times(1)).fanOutToAttack(eq(fx.group), any(Location.class));
		assertNull(fx.controller.unitFor(fx.targetId));
		assertEquals(1, log.matching("K9 Bandit state=closed handler=\\d+ dog=\\d+ at=.+").size());
	}

	// ── P-K9-7 hit and death ─────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-7 dogHit_alertsHandler: a hit on the dog counts as assaulting its handler (onCopAttackedAlert)")
	void dogHit_alertsHandler() {
		K9Unit unit     = fx.spawnPair();
		Player attacker = mock(Player.class);

		fx.controller.onDogHit(unit, attacker);

		verify(fx.copManager).onCopAttackedAlert(fx.handler(), attacker);
	}

	@Test
	@DisplayName("P-K9-7 dogDeath_seen: the handler sees it -> K9_Down, the escalation for a player killer, the pair closed and the dog destroyed")
	void dogDeath_seen_closesAndAlerts() {
		K9Unit unit   = fx.sendAttack();
		Player killer = mock(Player.class);
		when(fx.handler().canSee(any(LivingEntity.class), anyDouble())).thenReturn(true);

		fx.controller.onDogDeath(unit, killer);

		fx.said("K9_Down", 1);
		verify(fx.handler()).canSee(fx.dogBody(), 32.0);
		verify(fx.copManager).onCopAttackedAlert(fx.handler(), killer);
		verify(fx.dog()).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertEquals(1, log.matching("K9 Bandit state=closed handler=\\d+ dog=\\d+ at=.+").size());
	}

	@Test
	@DisplayName("P-K9-7 a group cop other than the handler seeing the death counts; a non-player killer raises no alert")
	void dogDeath_seenByGroupCop_noPlayerKiller() {
		K9Unit unit  = fx.sendAttack();
		CopNpc other = fx.cop(8, CopState.PURSUING);
		when(other.canSee(any(LivingEntity.class), anyDouble())).thenReturn(true);

		fx.controller.onDogDeath(unit, null);

		fx.said("K9_Down", 1);
		verify(fx.copManager, never()).onCopAttackedAlert(any(), any());
		assertNull(fx.controller.unitFor(fx.targetId));
	}

	@Test
	@DisplayName("P-K9-7 dogDeath_unseen: nobody saw it -> no K9_Down, no alert, the dog destroyed, the pair stays down; WORRIED at the next due check past overdue, then closed")
	void dogDeath_unseen_destroysThenWorried() {
		K9Unit unit   = fx.sendAttack();
		Player killer = mock(Player.class);

		fx.controller.onDogDeath(unit, killer);

		fx.said("K9_Down", 0);
		verify(fx.copManager, never()).onCopAttackedAlert(any(), any());
		verify(fx.dog()).destroy(any());
		assertTrue(unit.dogDown());
		assertSame(unit, fx.controller.unitFor(fx.targetId));

		fx.seconds(19);
		fx.said("K9_Overdue", 0);
		fx.seconds(1);

		fx.said("K9_Overdue", 1);
		assertNull(fx.controller.unitFor(fx.targetId), "a dog that is down cannot come back: the pair closes");
		verify(fx.dog(), times(1)).destroy(any());
	}

	@Test
	@DisplayName("P-K9-7 dogDeath_unseenWhileWorried: the party already fanned out this errand -> the pair closes at once")
	void dogDeath_unseenWhileWorried_closes() {
		K9Unit unit = silentAttack();
		fx.seconds(20);
		assertTrue(unit.worried());

		fx.controller.onDogDeath(unit, null);

		assertNull(fx.controller.unitFor(fx.targetId));
		fx.said("K9_Down", 0);
	}

	@Test
	@DisplayName("P-K9-7 a dog that dies at heel always counts as seen (its handler stands within 3 blocks)")
	void dogDeath_atHeel_countsAsSeen() {
		K9Unit unit   = fx.spawnPair();
		Player killer = mock(Player.class);

		fx.controller.onDogDeath(unit, killer);

		fx.said("K9_Down", 1);
		verify(fx.copManager).onCopAttackedAlert(fx.handler(), killer);
		assertNull(fx.controller.unitFor(fx.targetId));
	}

	// ── P-K9-8 handler gone ──────────────────────────────────────────────────

	enum Gone {
		INVALID, REMOVED_FROM_GROUP, RETURNING, MARKED_FOR_REMOVAL
	}

	@ParameterizedTest
	@EnumSource(Gone.class)
	@DisplayName("P-K9-8 handlerGone_repairsOrLeaves: the handler invalid, out of the group, RETURNING or marked -> the nearest valid PURSUING/COMBAT cop takes over, errand and clock kept")
	void handlerGone_repairs(Gone how) {
		K9Unit unit      = fx.sendAttack();
		CopNpc oldOne    = fx.handler();
		CopNpc guarding  = fx.cop(3, CopState.GUARDING);
		CopNpc far       = fx.cop(20, CopState.PURSUING);
		CopNpc nearest   = fx.cop(8, CopState.COMBAT);
		long   sentAt    = unit.sentAt();
		long   nextCheck = unit.nextCheckAt();
		switch (how) {
			case INVALID -> fx.invalidate(oldOne);
			case REMOVED_FROM_GROUP -> fx.cops.remove(oldOne);
			case RETURNING -> fx.setState(oldOne, CopState.RETURNING);
			case MARKED_FOR_REMOVAL -> when(oldOne.isMarkedForRemoval()).thenReturn(true);
		}

		fx.controller.second();

		assertSame(nearest, unit.handler());
		assertEquals(K9Unit.State.ATTACK, unit.state());
		assertEquals(sentAt, unit.sentAt());
		assertEquals(nextCheck, unit.nextCheckAt());
		assertNotNull(fx.controller.unitFor(fx.targetId));
		assertEquals(1, log.matching("K9 Bandit handover handler=" + nearest.getNpc().getId()).size());
		assertFalse(guarding == unit.handler() || far == unit.handler());
	}

	@Test
	@DisplayName("P-K9-8 handlerGone_onAiTick_repairs: the AI tick repairs a vanished handler too (his body is gone): no exception, the nearest PURSUING/COMBAT cop takes over, the dog keeps pursuing")
	void handlerGone_onAiTick_repairs() {
		K9Unit unit    = fx.sendAttack();
		K9Dog  dog     = fx.dog();
		CopNpc oldOne  = fx.handler();
		CopNpc nearest = fx.cop(8, CopState.COMBAT);
		fx.cop(20, CopState.PURSUING);
		fx.invalidate(oldOne);
		assertNull(oldOne.getEntity(), "a despawned Citizens body has no entity");
		clearInvocations(dog);
		when(dog.canSee(any(LivingEntity.class), anyDouble())).thenReturn(true);

		assertDoesNotThrow(() -> fx.tick());

		assertSame(nearest, unit.handler());
		assertEquals(K9Unit.State.ATTACK, unit.state());
		assertNotNull(fx.controller.unitFor(fx.targetId));
		verify(dog, atLeastOnce()).pursue(eq(fx.target), isNull(), eq(24.0));
	}

	@Test
	@DisplayName("P-K9-8 handlerGone_noCandidate: nobody left to take the dog -> the dog is destroyed and the pair dropped, no new dog this chase")
	void handlerGone_noCandidate_destroysDog() {
		K9Unit unit = fx.spawnPair();
		fx.invalidate(fx.handler());

		fx.controller.second();

		verify(fx.dog()).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertSame(unit.dog(), fx.dog());

		fx.cop(5, CopState.PURSUING);
		fx.advance(60_000L);
		fx.tick();
		assertEquals(1, fx.factoryCalls.size(), "one dog per chase");
	}
}
