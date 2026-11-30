package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-K9-2 (OB-1 b), P-K9-3 (OB-1 c), P-K9-4 (OB-1 d): the handler sends the dog to bite or to follow the scent, the dog
 * barks the player out, and comes back. Every scenario starts from a spawned pair at HEEL (fixture: handler at x=0,
 * target at x=30, Attack_Range 24, Bark_Radius 6, Heel_Radius 3).
 */
@DisplayName("K9Controller - send to attack, send to track, return to heel")
class K9ControllerSendTest {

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

	// ── P-K9-2 send to attack ────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-2 sendAttack_conditions: target within Attack_Range and in the handler's sight, attack allowed -> ATTACK, angry dog, K9_Attack")
	void sendAttack_conditions() {
		K9Unit unit = fx.spawnPair();
		fx.allowAttack();

		fx.tick();

		assertEquals(K9Unit.State.ATTACK, unit.state());
		verify(fx.dog()).setAngry(true);
		fx.said("K9_Attack", 1);
		assertEquals(fx.clock.get(), unit.sentAt());
		assertEquals(fx.clock.get() + 5_000L, unit.nextCheckAt());
		assertEquals(10.0, unit.lastAnswerSpot().getX(), "never heard: the spot it was sent toward");
		assertEquals(1, log.matching("K9 Bandit state=attack handler=\\d+ dog=\\d+ at=.+").size());
	}

	@Test
	@DisplayName("P-K9-2 the dog's own line of sight is enough when the handler cannot see the target")
	void sendAttack_dogSightSuffices() {
		K9Unit unit = fx.spawnPair();
		fx.moveTarget(10);
		when(fx.dog().hasLineOfSight(fx.target)).thenReturn(true);

		fx.tick();

		assertEquals(K9Unit.State.ATTACK, unit.state());
	}

	enum NotAllowed {
		CUFFING, GUARDING, SEARCHING, CEASE_FIRE, STANDOFF, DOWNED, BELOW_MIN_LEVEL, OUT_OF_RANGE, NO_SIGHT
	}

	@ParameterizedTest
	@EnumSource(NotAllowed.class)
	@DisplayName("P-K9-2 sendAttack_blocked: a cuffing cop, post-escape search, cease-fire, standoff, a downed target, level below Min_Level, out of range, no sight -> stays HEEL")
	void sendAttack_blocked(NotAllowed why) {
		K9Unit unit = fx.spawnPair();
		fx.allowAttack();
		switch (why) {
			case CUFFING -> fx.cop(3, CopState.CUFFING);
			case GUARDING -> fx.cop(3, CopState.GUARDING);
			case SEARCHING -> fx.searching.set(true);
			case CEASE_FIRE -> fx.ceaseFire.set(true);
			case STANDOFF -> fx.standoff.set(true);
			case DOWNED -> fx.downedTarget.set(true);
			case BELOW_MIN_LEVEL -> fx.level.set(1);
			case OUT_OF_RANGE -> fx.moveTarget(40);
			case NO_SIGHT -> when(fx.handler().hasLineOfSight(fx.target)).thenReturn(false);
		}

		fx.tick();

		assertEquals(K9Unit.State.HEEL, unit.state());
		fx.said("K9_Attack", 0);
		verify(fx.dog(), never()).setAngry(true);
	}

	@Test
	@DisplayName("P-K9-2 attack_biteInReach: ATTACK pursues the target with Attack_Range; in bite reach and canAttack -> attackEntity, an answer and a bite line")
	void attack_biteInReach() {
		K9Unit unit = fx.sendAttack();
		K9Dog  dog  = fx.dog();
		fx.moveDog(9);
		clearInvocations(dog);
		org.mockito.Mockito.when(dog.canSee(org.mockito.ArgumentMatchers.any(org.bukkit.entity.LivingEntity.class),
		                                    org.mockito.ArgumentMatchers.anyDouble())).thenReturn(true);
		fx.advance(500L);

		fx.tick();

		verify(dog).pursue(eq(fx.target), isNull(), eq(24.0));
		verify(dog).attackEntity(fx.target);
		assertEquals(fx.clock.get(), unit.lastAnswerAt(), "a bite is an answer");
		assertEquals(1, log.matching("K9 Bandit bite").size());
	}

	@Test
	@DisplayName("P-K9-2 attack_noBite: canAttack false, or out of reach -> still pursues, never attackEntity")
	void attack_noBite() {
		fx.sendAttack();
		K9Dog dog = fx.dog();
		fx.moveDog(9);
		clearInvocations(dog);
		org.mockito.Mockito.when(dog.canSee(org.mockito.ArgumentMatchers.any(org.bukkit.entity.LivingEntity.class),
		                                    org.mockito.ArgumentMatchers.anyDouble())).thenReturn(true);
		fx.dogCanAttack.get(dog).set(false);

		fx.tick();

		verify(dog).pursue(eq(fx.target), isNull(), eq(24.0));
		verify(dog, never()).attackEntity(any());

		fx.dogCanAttack.get(dog).set(true);
		fx.moveDog(0);
		fx.tick();

		verify(dog, never()).attackEntity(any());
		assertTrue(log.matching("K9 Bandit bite").isEmpty());
	}

	enum AttackEnd {
		CUFFING, GUARDING, DOWNED, OFFLINE, VEHICLE, NOT_WANTED
	}

	@ParameterizedTest
	@EnumSource(AttackEnd.class)
	@DisplayName("P-K9-2 attack_endsOnCuffDownedOfflineVehicle: a cuffing cop, a downed target, an offline target, a vehicle, no stars -> RETURN and K9_Recall")
	void attack_endsOnCuffDownedOfflineVehicle(AttackEnd end) {
		K9Unit unit = fx.sendAttack();
		switch (end) {
			case CUFFING -> fx.cop(3, CopState.CUFFING);
			case GUARDING -> fx.cop(3, CopState.GUARDING);
			case DOWNED -> fx.downedTarget.set(true);
			case OFFLINE -> fx.targetOnline.set(false);
			case VEHICLE -> fx.targetInVehicle.set(true);
			case NOT_WANTED -> fx.level.set(0);
		}

		fx.tick();

		assertEquals(K9Unit.State.RETURN, unit.state());
		fx.said("K9_Recall", 1);
		assertEquals(1, log.matching("K9 Bandit state=return handler=\\d+ dog=\\d+ at=.+").size());
	}

	// ── P-K9-3 send to track ─────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-3 sendTrack_onlyWithoutRecentSighting: 4 s since the squad saw him -> no TRACK; 6 s and 3+ samples -> TRACK, K9_Track, cursor = now - 6 s, first goal = first sample")
	void sendTrack_onlyWithoutRecentSighting() {
		K9Unit unit = fx.spawnPair();
		fx.recordScent(4);
		fx.sightingAge.set(4_000L);

		fx.tick();

		assertEquals(K9Unit.State.HEEL, unit.state());
		fx.said("K9_Track", 0);

		fx.sightingAge.set(6_000L);
		fx.tick();

		assertEquals(K9Unit.State.TRACK, unit.state());
		fx.said("K9_Track", 1);
		assertEquals(fx.clock.get() - 6_000L, unit.trackCursor());
		assertEquals(31.0, unit.lastAnswerSpot().getX(), "the first scent sample after the cursor");
		assertEquals(1, log.matching("K9 Bandit state=track handler=\\d+ dog=\\d+ at=.+").size());
	}

	@Test
	@DisplayName("P-K9-3 sendTrack_needsThreeSamples: 2 samples after the cursor -> no TRACK; the third one -> TRACK")
	void sendTrack_needsThreeSamples() {
		K9Unit unit = fx.spawnPair();
		fx.recordScent(2);
		fx.sightingAge.set(6_000L);

		fx.tick();

		assertEquals(K9Unit.State.HEEL, unit.state());

		fx.seconds(1);
		fx.tick();

		assertEquals(K9Unit.State.TRACK, unit.state());
	}

	@Test
	@DisplayName("P-K9-3 sendTrack_duringPostEscapeSearch: searching (attack not allowed), hunt not over -> TRACK + K9_Track; hunt over (cease-fire) -> stays HEEL")
	void sendTrack_duringPostEscapeSearch() {
		K9Unit unit = fx.spawnPair();
		fx.recordScent(4);
		fx.sightingAge.set(6_000L);
		fx.searching.set(true);

		fx.tick();

		assertEquals(K9Unit.State.TRACK, unit.state());
		fx.said("K9_Track", 1);
	}

	@Test
	@DisplayName("P-K9-3 sendTrack_huntOverDuringSearch: searching with cease-fire -> no TRACK, no K9_Track")
	void sendTrack_huntOverDuringSearch() {
		K9Unit unit = fx.spawnPair();
		fx.recordScent(4);
		fx.sightingAge.set(6_000L);
		fx.searching.set(true);
		fx.ceaseFire.set(true);

		fx.tick();

		assertEquals(K9Unit.State.HEEL, unit.state());
		fx.said("K9_Track", 0);
	}

	@Test
	@DisplayName("P-K9-2 sendAttack_neverDuringSearch: searching, target in range and in sight -> never ATTACK")
	void sendAttack_neverDuringSearch() {
		K9Unit unit = fx.spawnPair();
		fx.allowAttack();
		fx.searching.set(true);

		fx.tick();

		assertNotEquals(K9Unit.State.ATTACK, unit.state());
		fx.said("K9_Attack", 0);
		verify(fx.dog(), never()).setAngry(true);
	}

	@Test
	@DisplayName("P-K9-3 neverSighted_cursorZero: millisSinceSighting = Long.MAX_VALUE -> the whole trail, trackCursor 0")
	void neverSighted_cursorZero() {
		K9Unit unit = fx.spawnPair();
		fx.recordScent(4);
		fx.sightingAge.set(Long.MAX_VALUE);

		fx.tick();

		assertEquals(K9Unit.State.TRACK, unit.state());
		assertEquals(0L, unit.trackCursor());
	}

	@Test
	@DisplayName("P-K9-3 track_followsScent: navigateTo the next sample; within 2 blocks the cursor skips every sample within 3 blocks and the dog heads for the next one")
	void track_followsScent() {
		K9Unit unit = fx.sendTrack();
		K9Dog  dog  = fx.dog();
		fx.moveTarget(80);
		clearInvocations(dog);

		fx.tick();
		verify(dog, atLeastOnce()).navigateTo(argThat((Location l) -> l.getX() == 31.0));

		fx.moveDog(30.5);
		fx.tick();
		assertEquals(K9Fixture.T0 + 3_000L, unit.trackCursor(), "samples at 31, 32, 33 are within 3 blocks of 30.5");

		fx.tick();
		verify(dog, atLeastOnce()).navigateTo(argThat((Location l) -> l.getX() == 34.0));
	}

	@Test
	@DisplayName("P-K9-3 track_barkWithin6_reportsSighting: dog 5 from the target behind a wall -> bark, a silent squad sighting, K9_Found with distance/direction from the handler, then ATTACK")
	@SuppressWarnings("unchecked")
	void track_barkWithin6_reportsSighting() {
		K9Unit unit = fx.sendTrack();
		K9Dog  dog  = fx.dog();
		fx.moveDog(29);
		fx.advance(250L);

		fx.tick();

		verify(dog).bark();
		verify(fx.squad).reportSighting(argThat((Location l) -> l.getX() == 34.0));
		ArgumentCaptor<Map<String, String>> extra = ArgumentCaptor.forClass(Map.class);
		verify(fx.radio).sayAs(eq(fx.group), eq(fx.handler()), eq("K9_Found"), extra.capture());
		assertEquals("34", extra.getValue().get("distance"), "handler (x=0) to target (x=34)");
		assertEquals("north", extra.getValue().get("direction"));
		assertEquals(K9Unit.State.ATTACK, unit.state());
		assertEquals(fx.clock.get(), unit.lastAnswerAt(), "the bark is an answer");
		assertEquals(fx.clock.get(), unit.sentAt(), "D-23-39: a find restarts the errand clock");
		assertEquals(fx.clock.get() + 5_000L, unit.nextCheckAt(), "D-23-39: and the check clock");
	}

	@Test
	@DisplayName("P-K9-3 a find while attack is not allowed (post-escape search) still barks and reports, then RETURN")
	void track_found_attackNotAllowed_returns() {
		K9Unit unit = fx.sendTrack();
		fx.moveDog(29);
		fx.searching.set(true);
		fx.advance(250L);

		fx.tick();

		verify(fx.dog()).bark();
		verify(fx.squad).reportSighting(any(Location.class));
		fx.said("K9_Found", 1);
		assertEquals(K9Unit.State.RETURN, unit.state());
		assertEquals(fx.clock.get(), unit.lastAnswerAt(), "the bark is an answer on the RETURN path too");
	}

	@Test
	@DisplayName("P-K9-3 track_lostScent_returns: he swims (the trail breaks) -> no next sample -> RETURN and K9_Recall")
	void track_lostScent_returns() {
		K9Unit unit = fx.sendTrack();
		fx.targetInWater.set(true);
		fx.seconds(1);

		fx.tick();

		assertEquals(K9Unit.State.RETURN, unit.state());
		fx.said("K9_Recall", 1);
	}

	// ── P-K9-4 return ────────────────────────────────────────────────────────

	@Test
	@DisplayName("P-K9-4 return_reachesHeel_cooldown: RETURN walks to the handler, not angry; within 3 blocks -> HEEL, no send for 5 s, no K9_Back when not worried")
	void return_reachesHeel_cooldown() {
		K9Unit unit = fx.returning();
		K9Dog  dog  = fx.dog();
		fx.moveDog(10);
		clearInvocations(dog);

		fx.tick();

		verify(dog).navigateTo(argThat((Location l) -> l.getX() == 0.0));
		verify(dog).setAngry(false);
		assertEquals(K9Unit.State.RETURN, unit.state());

		fx.moveDog(2);
		fx.tick();

		assertEquals(K9Unit.State.HEEL, unit.state());
		long now = fx.clock.get();
		assertTrue(!unit.canSend(now) && !unit.canSend(now + 4_999L) && unit.canSend(now + 5_000L));
		fx.said("K9_Back", 0);

		fx.allowAttack();
		fx.tick();
		assertEquals(K9Unit.State.HEEL, unit.state(), "the 5 s send cooldown holds the dog back");

		fx.advance(5_000L);
		fx.tick();
		assertEquals(K9Unit.State.ATTACK, unit.state());
	}

	@Test
	@DisplayName("P-K9-1 return_catchUpTeleport: a returning dog 50 away with neither body watched is teleported to the handler; with either body watched it is not")
	void return_catchUpTeleport() {
		K9Unit unit = fx.returning();
		fx.moveDog(50);

		fx.tick();

		verify(fx.dogBody()).teleport(argThat((Location l) -> l.getX() == 0.0));
		assertEquals(K9Unit.State.RETURN, unit.state());

		clearInvocations(fx.dogBody());
		fx.watchedX.add(50.0);
		fx.tick();
		verify(fx.dogBody(), never()).teleport(any(Location.class));

		fx.watchedX.clear();
		fx.watchedX.add(0.0);
		fx.tick();
		verify(fx.dogBody(), never()).teleport(any(Location.class));
	}

	// ── the target changed world ─────────────────────────────────────────────

	enum Stage {
		HEEL, ATTACK, TRACK
	}

	@ParameterizedTest
	@EnumSource(Stage.class)
	@DisplayName("P-K9-2/3 targetOtherWorld_noThrow: the target in another world (Location.distance throws across worlds) -> no exception on the AI tick or the 1 Hz body, no bite, no bark, nothing sent")
	void targetOtherWorld_noThrow(Stage stage) {
		K9Unit unit = switch (stage) {
			case HEEL -> {
				K9Unit heel = fx.spawnPair();
				fx.recordScent(4);
				fx.sightingAge.set(6_000L);
				fx.allowAttack();
				yield heel;
			}
			case ATTACK -> fx.sendAttack();
			case TRACK -> fx.sendTrack();
		};
		K9Dog dog = fx.dog();
		fx.targetWorld.set(fx.otherWorld);
		clearInvocations(dog);
		clearInvocations(fx.radio);

		assertDoesNotThrow(() -> {
			fx.tick();
			fx.seconds(1);
			fx.tick();
		});

		verify(dog, never()).attackEntity(any());
		verify(dog, never()).bark();
		verify(fx.radio, never()).sayAs(any(), any(), eq("K9_Attack"), any());
		verify(fx.radio, never()).sayAs(any(), any(), eq("K9_Track"), any());
		verify(fx.radio, never()).sayAs(any(), any(), eq("K9_Found"), any());
		verify(fx.squad, never()).reportSighting(any(Location.class));
		if (stage == Stage.HEEL) assertEquals(K9Unit.State.HEEL, unit.state(), "a target in another world is never sent after");
	}
}
