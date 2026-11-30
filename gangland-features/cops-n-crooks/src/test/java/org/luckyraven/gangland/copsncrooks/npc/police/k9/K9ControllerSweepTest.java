package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * P-K9-9 (clean-up on every removal path), r1 B1 (the 1 Hz task survives {@code endAll}), P-K9-10 (a reload that
 * disables K9), and the scent the 1 Hz body records for P-K9-3.
 */
@DisplayName("K9Controller - 1 Hz sweep, scent recording, endAll, start, disable")
class K9ControllerSweepTest {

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

	// ── orphan sweep ─────────────────────────────────────────────────────────

	enum Orphan {
		GROUP_REPLACED, GROUP_GONE, TARGET_OFFLINE
	}

	@ParameterizedTest
	@EnumSource(Orphan.class)
	@DisplayName("P-K9-9 sweep_cleansOrphans: the target's group replaced or gone, or the target offline -> the dog is destroyed and the pair dropped at the next second")
	void sweep_cleansOrphans(Orphan orphan) {
		fx.spawnPair();
		K9Dog dog = fx.dog();
		switch (orphan) {
			case GROUP_REPLACED -> fx.currentGroup.set(mock(CopGroup.class));
			case GROUP_GONE -> fx.currentGroup.set(null);
			case TARGET_OFFLINE -> fx.targetOnline.set(false);
		}

		fx.controller.second();

		verify(dog).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertFalse(fx.controller.isActive(fx.targetId));
	}

	@Test
	@DisplayName("P-K9-9 a dog that is no longer valid with no death event (ATTACK) is an unseen death: destroyed, pair stays down, WORRIED at the due check")
	void dogInvalid_attack_isUnseenDeath() {
		K9Unit unit = fx.sendAttack();
		K9Dog  dog  = fx.dog();
		fx.dogInvalid();

		fx.controller.second();

		assertTrue(unit.dogDown());
		verify(dog).destroy(any());
		fx.said("K9_Down", 0);
		assertSame(unit, fx.controller.unitFor(fx.targetId));

		fx.seconds(19);
		fx.said("K9_Overdue", 0);
		fx.seconds(1);

		fx.said("K9_Overdue", 1);
		assertNull(fx.controller.unitFor(fx.targetId));
		verify(dog, times(1)).destroy(any());
	}

	@Test
	@DisplayName("P-K9-9 a dog that vanished at HEEL closes the pair silently: no K9_Down, no K9_Overdue, no fan-out")
	void dogInvalid_atHeel_closesSilently() {
		fx.spawnPair();
		fx.dogInvalid();

		fx.controller.second();
		fx.seconds(30);

		assertNull(fx.controller.unitFor(fx.targetId));
		fx.said("K9_Down", 0);
		fx.said("K9_Overdue", 0);
		verify(fx.copManager, never()).fanOutToAttack(any(), any());
	}

	@Test
	@DisplayName("P-K9-9 a dog that vanished after the party already fanned out closes the pair at once")
	void dogInvalid_whileWorried_closes() {
		K9Unit unit = fx.sendAttack();
		fx.moveDog(100);
		fx.seconds(20);
		assertTrue(unit.worried());
		fx.dogInvalid();

		fx.controller.second();

		assertNull(fx.controller.unitFor(fx.targetId));
		assertEquals(1, log.matching("K9 Bandit state=closed handler=\\d+ dog=\\d+ at=0,64,0").size(),
		             "the dog has no body any more: the line names the handler's place");
	}

	// ── two chases ───────────────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-9 twoChases_isolated: two chases keep their own pair, dog map and check; ending one destroys only its dog")
	void twoChases_isolated() {
		K9Unit a    = fx.spawnPair();
		K9Dog  dogA = fx.dog();
		K9Fixture.Chase other = fx.chase("Outlaw", 500);
		K9Unit b    = fx.spawn(other);
		K9Dog  dogB = fx.dog();

		assertNotSame(dogA, dogB);
		assertSame(a, fx.controller.unitOfDog(fx.dogBody.get(dogA)));
		assertSame(b, fx.controller.unitOfDog(fx.dogBody.get(dogB)));
		assertSame(other.group, b.group());
		other.allowAttack();
		fx.controller.tick(other.player, other.group);
		assertEquals(K9Unit.State.ATTACK, b.state());

		fx.currentGroup.set(null);
		fx.seconds(5);

		verify(dogA).destroy(any());
		verify(dogB, never()).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertSame(b, fx.controller.unitFor(other.id));
		assertEquals(1, log.matching("K9 Outlaw check out=5000 silent=\\d+ result=\\w+").size(),
		             "the other chase is still checked");
	}

	@Test
	@DisplayName("P-K9-9 twoChases_spawnFailureIsPerTarget: a failed spawn paces only its own chase; the other chase gets its factory call at once")
	void twoChases_spawnFailureIsPerTarget() {
		fx.factoryQueue.add(Optional.of(fx.newNpc(false)));
		fx.tick();
		assertNull(fx.controller.unitFor(fx.targetId));
		assertEquals(1, fx.factoryCalls.size());

		fx.advance(1L);
		K9Fixture.Chase other = fx.chase("Outlaw", 500);
		fx.controller.tick(other.player, other.group);
		assertEquals(2, fx.factoryCalls.size(), "the other chase is not held back by the first one's failure");
		assertNotNull(fx.controller.unitFor(other.id));

		fx.tick();
		assertEquals(2, fx.factoryCalls.size(), "the failed chase is still paced");

		fx.advance(4_999L);
		fx.tick();
		assertEquals(3, fx.factoryCalls.size());
		assertNotNull(fx.controller.unitFor(fx.targetId));
	}

	enum Closing {
		SWEEP, END_ALL
	}

	@ParameterizedTest
	@EnumSource(Closing.class)
	@DisplayName("P-K9-9 twoChases_bothClosedAtOnce: both pairs closed in one second() (or endAll): both dogs destroyed, no exception while the pair map shrinks")
	void twoChases_bothClosedAtOnce(Closing how) {
		fx.spawnPair();
		K9Dog dogA = fx.dog();
		K9Fixture.Chase other = fx.chase("Outlaw", 500);
		fx.spawn(other);
		K9Dog dogB = fx.dog();

		switch (how) {
			case SWEEP -> {
				fx.currentGroup.set(null);
				other.end();
				assertDoesNotThrow(fx.controller::second);
			}
			case END_ALL -> assertDoesNotThrow(fx.controller::endAll);
		}

		verify(dogA).destroy(any());
		verify(dogB).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertNull(fx.controller.unitFor(other.id));
	}

	// ── scent (P-K9-3) ───────────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-3 second() records one scent sample per second for each online player with a group, none for a player without one")
	void second_recordsScentPerSecondPerGroupPlayer() {
		Player bystander = fx.bystander();

		fx.seconds(3);
		fx.controller.second();

		assertEquals(3, fx.controller.scentSize(fx.targetId), "same millisecond twice is one sample");
		assertEquals(0, fx.controller.scentSize(bystander.getUniqueId()));
	}

	@Test
	@DisplayName("P-K9-3 a player in water breaks the trail: it is empty while he swims and starts again when he is out")
	void second_scentBreaksInWater() {
		fx.seconds(2);
		assertEquals(2, fx.controller.scentSize(fx.targetId));

		fx.targetInWater.set(true);
		fx.seconds(1);
		assertEquals(0, fx.controller.scentSize(fx.targetId));

		fx.targetInWater.set(false);
		fx.seconds(1);
		assertEquals(1, fx.controller.scentSize(fx.targetId));
	}

	@Test
	@DisplayName("second() with nothing to do (no group, no unit) is harmless")
	void second_idle() {
		fx.currentGroup.set(null);

		fx.controller.second();

		assertEquals(0, fx.controller.scentSize(fx.targetId));
	}

	@Test
	@DisplayName("while HEEL second() logs 'K9 <player> heel dist=<d.d>' once a second and never checks")
	void second_heelDebugLine() {
		fx.spawnPair();
		fx.moveDog(5);

		fx.seconds(3);

		assertEquals(3, log.matching("K9 Bandit heel dist=5\\.0").size());
		assertTrue(log.matching("K9 Bandit check .*").isEmpty());
	}

	// ── start / endAll (r1 B1) ───────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-9 start schedules the 1 Hz body once (20/20 ticks); a second start is a no-op; the task body is second()")
	void start_isIdempotent() {
		fx.spawnPair();
		fx.moveDog(5);

		fx.controller.start();
		fx.controller.start();

		ArgumentCaptor<Runnable> body = ArgumentCaptor.forClass(Runnable.class);
		verify(fx.scheduler, times(1)).runTaskTimer(eq(fx.plugin), body.capture(), eq(20L), eq(20L));
		body.getValue().run();
		assertEquals(1, log.matching("K9 Bandit heel dist=5\\.0").size());
	}

	@Test
	@DisplayName("P-K9-9 endAll_destroysButTaskSurvives: endAll destroys every dog and drops units and trails but never cancels the task; a new unit afterwards still gets its check and sweep")
	void endAll_destroysButTaskSurvives() {
		fx.controller.start();
		fx.sendAttack();
		K9Dog firstDog = fx.dog();
		fx.seconds(2);
		assertTrue(fx.controller.scentSize(fx.targetId) > 0);

		fx.controller.endAll();

		verify(firstDog).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertFalse(fx.controller.isActive(fx.targetId));
		assertEquals(0, fx.controller.scentSize(fx.targetId));
		verify(fx.task, never()).cancel();

		fx.sendAttack();
		assertEquals(2, fx.factoryCalls.size(), "a reload starts clean: the chase gets its dog again");
		K9Dog secondDog = fx.dog();
		fx.moveDog(100);
		fx.seconds(20);
		fx.said("K9_Overdue", 1);

		fx.currentGroup.set(null);
		fx.controller.second();
		verify(secondDog).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
	}

	// ── P-K9-10 disabled ─────────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-10 disabledByReload_stopsAtNextSecond: Enabled false -> no spawn, no scent; turning it on again records scent again")
	void disabledByReload_stopsAtNextSecond() {
		fx.settings.set(new K9Settings(false, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0));

		fx.tick();
		fx.seconds(3);

		assertTrue(fx.factoryCalls.isEmpty());
		assertEquals(0, fx.controller.scentSize(fx.targetId), "no scent recording while disabled");

		fx.settings.set(K9Settings.DEFAULT);
		fx.seconds(2);

		assertEquals(2, fx.controller.scentSize(fx.targetId));
	}

	@Test
	@DisplayName("P-K9-10 a live pair when K9 is switched off at runtime: the dog is destroyed and the pair dropped at the next second")
	void disabledWithLivePair_removesDog() {
		fx.spawnPair();
		K9Dog dog = fx.dog();
		fx.settings.set(new K9Settings(false, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0));

		fx.seconds(1);

		verify(dog).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		verify(fx.radio, never()).sayAs(any(), any(), eq("K9_Overdue"), any());
	}

	// ── judge-fix r1 ─────────────────────────────────────────────────────────

	private static final String CLOSED = "K9 \\S+ state=closed handler=\\d+ dog=\\d+ at=.*";

	@Test
	@DisplayName("r1 scent trails die with the chase: a later tip-only chase does not TRACK to the previous chase's spots")
	void trail_diesWithChase() {
		fx.spawnPair();
		fx.recordScent(4);
		assertEquals(4, fx.controller.scentSize(fx.targetId));

		fx.currentGroup.set(null);
		fx.seconds(1);
		assertEquals(0, fx.controller.scentSize(fx.targetId), "no group, no trail");

		fx.currentGroup.set(fx.group);
		fx.moveTarget(200);
		fx.seconds(1);
		fx.sightingAge.set(Long.MAX_VALUE);
		K9Unit unit = fx.spawnPair();
		fx.tick();

		assertEquals(K9Unit.State.HEEL, unit.state(), "one fresh sample is not a trail to follow");
	}

	enum Path {
		SWEEP_GROUP_GONE, SWEEP_OFFLINE, TICK_NULL_GROUP, DISABLED_SECOND, END_ALL
	}

	private void close(Path path) {
		switch (path) {
			case SWEEP_GROUP_GONE -> {
				fx.currentGroup.set(null);
				fx.controller.second();
			}
			case SWEEP_OFFLINE -> {
				fx.targetOnline.set(false);
				fx.controller.second();
			}
			case TICK_NULL_GROUP -> fx.controller.tick(fx.target, null);
			case DISABLED_SECOND -> {
				fx.settings.set(new K9Settings(false, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0));
				fx.controller.second();
			}
			case END_ALL -> fx.controller.endAll();
		}
	}

	@ParameterizedTest
	@EnumSource(Path.class)
	@DisplayName("r1 every removal path logs the closed line once and destroys the dog once")
	void removal_logsClosed_destroysOnce(Path path) {
		fx.spawnPair();
		K9Dog dog = fx.dog();

		close(path);

		assertEquals(1, log.matching(CLOSED).size());
		verify(dog, times(1)).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
	}

	@ParameterizedTest
	@EnumSource(Path.class)
	@DisplayName("r1 a pair whose dog already died unseen is closed with the line but its dog is not destroyed twice")
	void removal_afterUnseenDeath_destroysOnce(Path path) {
		fx.sendAttack();
		K9Dog dog = fx.dog();
		fx.dogInvalid();
		fx.controller.second();
		assertTrue(fx.controller.unitFor(fx.targetId).dogDown());
		verify(dog, times(1)).destroy(any());

		close(path);

		assertEquals(1, log.matching(CLOSED).size());
		verify(dog, times(1)).destroy(any());
	}

	@Test
	@DisplayName("r1 the POLICE mark and health are applied at spawn, not one AI tick later")
	void spawn_refreshesBodyAtOnce() {
		fx.spawnPair();

		verify(fx.dog()).refreshBody();
	}

	@Test
	@DisplayName("r1 one failed dog factory (K9 off for the run) does not freeze the AI tick of a live pair")
	void disabledLatch_doesNotFreezeLivePair() {
		fx.spawnPair();
		K9Dog dog = fx.dog();
		K9Fixture.Chase other = fx.chase("Outlaw", 500);
		fx.factoryQueue.add(Optional.empty());
		fx.controller.tick(other.player, other.group);

		fx.tick();

		verify(dog).tick();
	}

	@Test
	@DisplayName("r1 K9_Found names a finite distance when the handler stands in another world")
	void found_handlerInOtherWorld_finiteDistance() {
		fx.sendTrack();
		fx.moveDog(34);
		org.bukkit.entity.LivingEntity handlerBody = fx.handler().getEntity();
		org.mockito.Mockito.when(handlerBody.getLocation()).thenReturn(new org.bukkit.Location(fx.otherWorld, 0, 64, 0));

		fx.tick();

		@SuppressWarnings({"unchecked", "rawtypes"})
		ArgumentCaptor<java.util.Map> map = ArgumentCaptor.forClass(java.util.Map.class);
		verify(fx.radio).sayAs(eq(fx.group), any(), eq("K9_Found"), map.capture());
		assertEquals("0", map.getValue().get("distance"), "measured from the dog when the handler is elsewhere");
	}

	@Test
	@DisplayName("r1 a reload that shortens Scent_Seconds shrinks the live trail at the next second")
	void scentSeconds_reloadResizesTrail() {
		fx.seconds(10);
		assertEquals(10, fx.controller.scentSize(fx.targetId));

		fx.settings.set(new K9Settings(true, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 5, 5, 40, 20, 32.0));
		fx.seconds(1);

		assertEquals(5, fx.controller.scentSize(fx.targetId));
	}
}
