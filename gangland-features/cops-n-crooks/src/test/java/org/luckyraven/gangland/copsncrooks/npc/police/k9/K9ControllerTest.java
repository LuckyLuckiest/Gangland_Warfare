package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.mockito.InOrder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * P-K9-1 (OB-1 a), P-K9-9 and P-K9-10: the pair spawns beside an unwatched chasing cop, stays at his heel, never spawns
 * for a blocked chase, and a body that fails to spawn costs nothing (D-23-28). The AI tick runs the dog's own tick first.
 */
@DisplayName("K9Controller - pair spawn, heel, degradation")
class K9ControllerTest {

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

	// ── spawn (P-K9-1) ───────────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-1 spawn_firstEligibleUnwatchedHandler: invalid, GUARDING and watched cops are skipped; the factory is called at the first good one's location")
	void spawn_firstEligibleUnwatchedHandler() {
		CopNpc gone = fx.cop(-4, CopState.PURSUING);
		fx.invalidate(gone);
		CopNpc guarding = fx.cop(-3, CopState.GUARDING);
		CopNpc watched  = fx.handler();
		fx.watchedX.add(0.0);
		CopNpc good = fx.cop(5, CopState.COMBAT);
		fx.cop(9, CopState.PURSUING);

		fx.tick();

		assertEquals(1, fx.factoryCalls.size());
		assertEquals(5.0, fx.factoryCalls.get(0).getX());
		K9Unit unit = fx.controller.unitFor(fx.targetId);
		assertNotNull(unit);
		assertSame(good, unit.handler());
		assertSame(fx.group, unit.group());
		assertEquals(K9Unit.State.HEEL, unit.state());
		assertTrue(fx.controller.isActive(fx.targetId));
		assertFalse(gone == unit.handler() || guarding == unit.handler() || watched == unit.handler());
		assertEquals(1, log.matching("K9 Bandit state=heel handler=\\d+ dog=\\d+ at=.+").size(),
		             "one transition line for the spawn");
	}

	enum Blocked {
		BELOW_MIN_LEVEL, IN_VEHICLE, DISABLED, ONLY_MEDIC_OR_COMMANDER, ALL_WATCHED
	}

	@ParameterizedTest
	@EnumSource(Blocked.class)
	@DisplayName("P-K9-1 spawn_blockedCases: below Min_Level, in a vehicle, disabled, only Medic/Commander, all watched -> no factory call, no unit")
	void spawn_blockedCases(Blocked blocked) {
		switch (blocked) {
			case BELOW_MIN_LEVEL -> fx.level.set(1);
			case IN_VEHICLE -> fx.targetInVehicle.set(true);
			case DISABLED -> fx.settings.set(new K9Settings(false, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0));
			case ONLY_MEDIC_OR_COMMANDER -> {
				fx.setRole(fx.handler(), true, false);
				CopNpc commander = fx.cop(4, CopState.PURSUING);
				fx.setRole(commander, false, true);
			}
			case ALL_WATCHED -> {
				fx.cop(4, CopState.PURSUING);
				fx.watchedX.add(0.0);
				fx.watchedX.add(4.0);
			}
		}

		fx.tick();

		assertTrue(fx.factoryCalls.isEmpty(), "no body is made for a blocked chase");
		assertNull(fx.controller.unitFor(fx.targetId));
		assertFalse(fx.controller.isActive(fx.targetId));
	}

	@Test
	@DisplayName("P-K9-1 spawn_oneDogPerEpisode: after the pair closed, the same group gets no second dog")
	void spawn_oneDogPerEpisode() {
		K9Unit unit = fx.spawnPair();
		when_handlerSeesDogDie();
		fx.controller.onDogDeath(unit, null);
		assertNull(fx.controller.unitFor(fx.targetId), "the pair closed");

		fx.tick();
		fx.advance(60_000L);
		fx.tick();

		assertEquals(1, fx.factoryCalls.size(), "one dog per chase");
		assertNull(fx.controller.unitFor(fx.targetId));
	}

	@Test
	@DisplayName("P-K9-1 spawn_newChaseSamePlayer_getsDog: the one dog is per chase, not per player: a new group of the same player gets a dog of its own")
	void spawn_newChaseSamePlayer_getsDog() {
		K9Unit first = fx.spawnPair();
		fx.controller.tick(fx.target, null);
		assertNull(fx.controller.unitFor(fx.targetId), "the chase ended");

		fx.tick();
		assertEquals(1, fx.factoryCalls.size(), "the same group never gets a second dog");
		assertNull(fx.controller.unitFor(fx.targetId));

		CopGroup next = fx.newGroupOfTarget();
		fx.currentGroup.set(next);
		fx.advance(1_000L);
		fx.controller.tick(fx.target, next);

		assertEquals(2, fx.factoryCalls.size(), "a new chase of the same player gets its dog");
		K9Unit second = fx.controller.unitFor(fx.targetId);
		assertNotNull(second);
		assertSame(next, second.group());
		assertNotSame(first, second);
	}

	private void when_handlerSeesDogDie() {
		org.mockito.Mockito.when(fx.handler().canSee(any(org.bukkit.entity.LivingEntity.class),
		                                             org.mockito.ArgumentMatchers.anyDouble())).thenReturn(true);
	}

	@Test
	@DisplayName("P-K9-10 factoryEmpty_warnsOnceDisables: an empty body (no Citizens, no WOLF controller) -> one warning, the factory is never called again")
	void factoryEmpty_warnsOnceDisables() {
		fx.factoryQueue.add(Optional.empty());

		fx.tick();
		fx.advance(60_000L);
		fx.tick();
		fx.tick();

		assertEquals(1, fx.factoryCalls.size(), "disabled for the run after the first empty answer");
		assertEquals(1, log.warnings.size(), "exactly one module warning");
		assertNull(fx.controller.unitFor(fx.targetId));
	}

	@Test
	@DisplayName("P-K9-1 spawn_atHandlerFeet: the controller spawns the created NPC at the handler's location, before the K9Dog is built")
	void spawn_atHandlerFeet() {
		fx.cop(7, CopState.PURSUING);
		fx.watchedX.add(0.0);

		fx.tick();

		assertEquals(1, fx.dogNpcs.size());
		NPC npc = fx.dogNpcs.get(0);
		verify(npc).spawn(argThat((Location at) -> at.getX() == 7.0));
		assertEquals(1, fx.spawnedAtBuild.size());
		assertTrue(fx.spawnedAtBuild.get(0), "already spawned when the K9Dog wraps it");
		assertSame(npc, fx.dog().getNpc());
		verify(fx.dog()).setTargetFilter(fx.downed);
	}

	@Test
	@DisplayName("P-K9-1 the AI tick re-applies the dog's body every tick (refreshBody), so an entity swap keeps the mark and health")
	void dogRefreshBodyEveryAiTick() {
		fx.spawnPair();
		K9Dog dog = fx.dog();
		clearInvocations(dog);

		fx.tick();

		verify(dog, atLeastOnce()).refreshBody();
	}

	@Test
	@DisplayName("P-K9-1 spawnFails_destroyedNoUnitStillEnabled: !isSpawned -> npc.destroy() once, no unit, no dog built, no warning; the next try still works (D-23-28)")
	void spawnFails_destroyedNoUnitStillEnabled() {
		fx.spawnWorks = false;

		fx.tick();

		assertEquals(1, fx.factoryCalls.size());
		NPC failed = fx.dogNpcs.get(0);
		verify(failed, times(1)).destroy();
		assertNull(fx.controller.unitFor(fx.targetId));
		assertTrue(fx.dogs.isEmpty(), "no K9Dog around a body that never spawned");
		assertTrue(log.warnings.isEmpty(), "a failed spawn is not the warn-and-disable path");

		fx.spawnWorks = true;
		fx.advance(5_000L);
		fx.tick();

		assertEquals(2, fx.factoryCalls.size());
		assertNotNull(fx.controller.unitFor(fx.targetId), "the chase's one dog was not used up");
	}

	@Test
	@DisplayName("P-K9-1 spawnFails_retryPaced: no factory call for that chase before t+5000 ms, one at t+5000")
	void spawnFails_retryPaced() {
		fx.spawnWorks = false;
		fx.tick();
		assertEquals(1, fx.factoryCalls.size());

		fx.advance(4_999L);
		fx.tick();
		assertEquals(1, fx.factoryCalls.size(), "too early");

		fx.advance(1L);
		fx.tick();
		assertEquals(2, fx.factoryCalls.size());
	}

	// ── staying together (P-K9-1) ────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-1 heel_followPauseCatchUp: 5 away -> navigateTo(handler); 2 -> pauseNavigation; 50 and neither watched -> teleport; 50 and one watched -> no teleport")
	void heel_followPauseCatchUp() {
		fx.spawnPair();
		K9Dog dog = fx.dog();

		fx.moveDog(5);
		fx.tick();
		verify(dog).navigateTo(argThat((Location l) -> l.getX() == 0.0));

		clearInvocations(dog);
		fx.moveDog(2);
		fx.tick();
		verify(dog).pauseNavigation();
		verify(dog, never()).navigateTo(any(Location.class));

		fx.moveDog(50);
		fx.tick();
		verify(fx.dogBody()).teleport(argThat((Location l) -> l.getX() == 0.0));

		clearInvocations(fx.dogBody());
		fx.watchedX.add(50.0);
		fx.tick();
		verify(fx.dogBody(), never()).teleport(any(Location.class));

		fx.watchedX.clear();
		fx.watchedX.add(0.0);
		fx.tick();
		verify(fx.dogBody(), never()).teleport(any(Location.class));
	}

	enum Mode {
		HEEL, ATTACK, TRACK, RETURN
	}

	@ParameterizedTest
	@EnumSource(Mode.class)
	@DisplayName("P-K9-2 dogTickRunsFirstEveryState: dog.tick() comes before the movement call in HEEL, ATTACK, TRACK and RETURN")
	void dogTickRunsFirstEveryState(Mode mode) {
		switch (mode) {
			case HEEL -> fx.spawnPair();
			case ATTACK -> fx.sendAttack();
			case TRACK -> fx.sendTrack();
			case RETURN -> fx.returning();
		}
		K9Dog dog = fx.dog();
		fx.moveDog(mode == Mode.TRACK ? 0 : 5);
		clearInvocations(dog);
		if (mode == Mode.ATTACK) {
			org.mockito.Mockito.when(dog.canSee(any(org.bukkit.entity.LivingEntity.class),
			                                    org.mockito.ArgumentMatchers.anyDouble())).thenReturn(true);
		}

		fx.tick();

		InOrder order = inOrder(dog);
		order.verify(dog).tick();
		switch (mode) {
			case HEEL, RETURN -> order.verify(dog).navigateTo(argThat((Location l) -> l.getX() == 0.0));
			case ATTACK -> order.verify(dog).pursue(eq(fx.target), isNull(), eq(24.0));
			case TRACK -> order.verify(dog).navigateTo(any(Location.class));
		}
	}

	// ── clean-up on the AI hook (P-K9-9) ─────────────────────────────────────

	@Test
	@DisplayName("P-K9-9 a null group on the AI tick destroys the unit and its dog")
	void nullGroup_destroysUnit() {
		fx.spawnPair();
		K9Dog dog = fx.dog();

		fx.controller.tick(fx.target, null);

		verify(dog).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertFalse(fx.controller.isActive(fx.targetId));
	}

	@Test
	@DisplayName("isDog / unitOfDog know the dog's body and nothing else")
	void isDog_knowsTheBody() {
		K9Unit unit = fx.spawnPair();

		assertTrue(fx.controller.isDog(fx.dogBody()));
		assertSame(unit, fx.controller.unitOfDog(fx.dogBody()));
		assertFalse(fx.controller.isDog(fx.target));
		assertNull(fx.controller.unitOfDog(fx.target));
	}
}
