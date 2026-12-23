package org.luckyraven.gangland.copsncrooks.npc.police.state.behavior;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.events.police.CuffedEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CJ-23: a suspect who keeps breaking out of the cuffs is resisting. After {@code Max_Cuff_Attempts} failed or broken
 * cuffs the cop's group escalates and the cop fights; a lock another cop holds is not a failure.
 */
@DisplayName("CuffingBehavior - cuff escalation")
class CuffingBehaviorTest {

	private static final double CUFF_RADIUS  = 3.0;
	private static final int    MAX_ATTEMPTS = 3;

	private BukkitStatics    bukkit;
	private CopNpc           cop;
	private Player           player;
	private UUID             playerId;
	private CuffLockRegistry locks;
	private CopGroup         group;
	private CuffingBehavior  behavior;

	@BeforeEach
	void setUp() {
		bukkit   = BukkitStatics.install();
		playerId = UUID.randomUUID();
		player   = mock(Player.class);
		when(player.getUniqueId()).thenReturn(playerId);
		when(player.isOnline()).thenReturn(true);
		bukkit.statics().when(() -> Bukkit.getPlayer(playerId)).thenReturn(player);

		cop = mock(CopNpc.class);
		NPC npc = mock(NPC.class);
		when(npc.getUniqueId()).thenReturn(UUID.randomUUID());
		when(cop.getNpc()).thenReturn(npc);
		when(cop.getTargetPlayerId()).thenReturn(playerId);
		group = new CopGroup(playerId);
		when(cop.getGroup()).thenReturn(group);

		locks    = new CuffLockRegistry();
		behavior = new CuffingBehavior(CUFF_RADIUS, MAX_ATTEMPTS, 2, 5, locks, mock(DetainmentService.class), id -> false);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private CuffedEvent cuffAndCapture() {
		when(cop.distanceTo(player)).thenReturn(1.0);
		when(cop.hasLineOfSight(player)).thenReturn(true);
		when(cop.attemptCuff(player)).thenReturn(true);
		behavior.onEnter(cop);
		for (int i = 0; i < 3; i++) behavior.tick(cop);

		ArgumentCaptor<org.bukkit.event.Event> captor = ArgumentCaptor.forClass(org.bukkit.event.Event.class);
		verify(bukkit.pluginManager(), atLeastOnce()).callEvent(captor.capture());
		return captor.getAllValues().stream().filter(CuffedEvent.class::isInstance).map(CuffedEvent.class::cast)
		                            .findFirst().orElseThrow();
	}

	/** What the suspect of {@link #seatedSuspect} sits in; null on foot. */
	private Entity seat;

	/** A cop in reach of a player who sits in a vehicle at the x the test moves. */
	private DetainmentService seatedSuspect(double[] x) {
		DetainmentService detainment = mock(DetainmentService.class);
		behavior = new CuffingBehavior(CUFF_RADIUS, MAX_ATTEMPTS, 6, 5, locks, detainment, id -> false);
		when(cop.distanceTo(player)).thenReturn(1.0);
		when(cop.hasLineOfSight(player)).thenReturn(true);
		seat = mock(Entity.class);
		when(player.getVehicle()).thenAnswer(invocation -> seat);
		World world = mock(World.class);
		when(player.getLocation()).thenAnswer(invocation -> new Location(world, x[0], 64, 0));
		when(detainment.takeOutOfVehicle(player, "cuffing")).thenAnswer(invocation -> {
			seat = null;
			return true;
		});
		behavior.onEnter(cop);
		return detainment;
	}

	@Test
	@DisplayName("P1: a suspect who gets back into his seat after every tick is cuffed within the normal wind-up, taken out once")
	void climbingBackInDoesNotStopTheCuffs() {
		DetainmentService detainment = seatedSuspect(new double[]{0});
		Entity            boat       = seat;
		when(cop.attemptCuff(player)).thenReturn(true);

		for (int i = 0; i < 7; i++) {
			seat = boat;
			behavior.tick(cop);
		}

		verify(cop).transitionTo(CopState.GUARDING);
		verify(cop, never()).transitionTo(CopState.PURSUING);
		verify(detainment).takeOutOfVehicle(player, "cuffing");
	}

	@Test
	@DisplayName("P1: he lands out of the cop's reach and stands there: the cop walks up with the lock, and the wind-up is not longer")
	void takenOutBeyondReach_theCopWalksUp() {
		seatedSuspect(new double[]{0});
		when(cop.attemptCuff(player)).thenReturn(true);
		behavior.tick(cop);
		when(cop.distanceTo(player)).thenReturn(1.0, 4.0);

		behavior.tick(cop);
		behavior.tick(cop);
		verify(cop).navigateTo(player.getLocation());
		assertTrue(locks.isOwner(playerId, cop.getNpc().getUniqueId()), "he keeps the lock, so no car lets the suspect in");
		when(cop.distanceTo(player)).thenReturn(1.0);
		for (int i = 0; i < 4; i++) behavior.tick(cop);

		verify(cop).transitionTo(CopState.GUARDING);
		verify(cop, never()).transitionTo(CopState.PURSUING);
		assertFalse(group.recordCuffFailure(playerId, 2), "the first failure of two, so none was counted before");
	}

	@Test
	@DisplayName("P1: he lands out of reach and runs: the walk up ends after 4 ticks as a failed cuff")
	void takenOutBeyondReach_andRuns_isAFailedCuff() {
		seatedSuspect(new double[]{0});
		behavior.tick(cop);
		when(cop.distanceTo(player)).thenReturn(1.0, 4.0);

		for (int i = 0; i < 5; i++) behavior.tick(cop);
		verify(cop, never()).transitionTo(CopState.PURSUING);
		behavior.tick(cop);

		verify(cop).transitionTo(CopState.PURSUING);
		assertTrue(group.recordCuffFailure(playerId, 2), "the second failure of two");
	}

	@Test
	@DisplayName("0.24.0 F3: a driver who stands is taken out once, then the wind-up goes on and he is cuffed on foot")
	void standingDriverIsTakenOutFirst() {
		DetainmentService detainment = seatedSuspect(new double[]{0});
		when(cop.attemptCuff(player)).thenReturn(true);

		behavior.tick(cop);
		verify(detainment, never()).takeOutOfVehicle(player, "cuffing");
		behavior.tick(cop);
		verify(detainment).takeOutOfVehicle(player, "cuffing");
		assertTrue(locks.isOwner(playerId, cop.getNpc().getUniqueId()), "the cop keeps the cuff");

		for (int i = 0; i < 5; i++) behavior.tick(cop);
		verify(detainment).takeOutOfVehicle(player, "cuffing");
		verify(cop).transitionTo(CopState.GUARDING);
		verify(cop, never()).transitionTo(CopState.PURSUING);
	}

	@Test
	@DisplayName("0.24.0 F3: a cop does not pull a driver out of a car that moves")
	void movingDriverStaysIn() {
		double[]          x          = {0};
		DetainmentService detainment = seatedSuspect(x);

		for (int i = 0; i < 4; i++) {
			behavior.tick(cop);
			x[0] += 2;
		}

		verify(detainment, never()).takeOutOfVehicle(player, "cuffing");
	}


	@Test
	@DisplayName("0.21.0: a cuff while the group holds fire on this target is a SURRENDERED arrest")
	void cuffWhileCeaseFire_firesSurrenderedOrigin() {
		group.setCeaseFire(true);

		assertEquals(ArrestOrigin.SURRENDERED, cuffAndCapture().getOrigin());
	}

	@Test
	@DisplayName("0.21.0: cease-fire on a group whose target is another player is still a CUFFED arrest")
	void cuffWhileCeaseFireOnOtherTarget_firesCuffedOrigin() {
		CopGroup other = new CopGroup(UUID.randomUUID());
		other.setCeaseFire(true);
		when(cop.getGroup()).thenReturn(other);

		assertEquals(ArrestOrigin.CUFFED, cuffAndCapture().getOrigin());
	}

	@Test
	@DisplayName("0.21.0: a cuff without cease-fire is a plain CUFFED arrest")
	void cuffWithoutCeaseFire_firesCuffedOrigin() {
		assertEquals(ArrestOrigin.CUFFED, cuffAndCapture().getOrigin());
	}

	@Test
	@DisplayName("0.21.0: a cop without a group cuffs as CUFFED")
	void cuffWithoutGroup_firesCuffedOrigin() {
		when(cop.getGroup()).thenReturn(null);

		assertEquals(ArrestOrigin.CUFFED, cuffAndCapture().getOrigin());
	}

	@Test
	@DisplayName("three break-outs: the group escalates (Resisting pending) and the cop fights")
	void threeEscapes_escalatesGroupAndEntersCombat() {
		escape();
		escape();
		verify(cop, times(2)).transitionTo(CopState.PURSUING);
		verify(cop, never()).transitionTo(CopState.COMBAT);

		escape();

		verify(cop).setCombatForced(true);
		verify(cop).transitionTo(CopState.COMBAT);
		assertTrue(group.isCombatAlert());
		assertTrue(group.pollResisting());
	}

	@Test
	@DisplayName("a cuff lock held by another cop is not a failed attempt")
	void lockDeniedIsNotAFailure() {
		locks.tryAcquire(playerId, UUID.randomUUID());
		for (int i = 0; i < MAX_ATTEMPTS + 1; i++) behavior.tick(cop);

		verify(cop, never()).transitionTo(CopState.COMBAT);
		assertFalse(group.isCombatAlert());
	}

	@Test
	@DisplayName("a searched player is never cuffed: the cop drops the cuff and goes back to pursuit (0.16.1 T-187)")
	void searchedTarget_isNeverCuffed() {
		behavior = new CuffingBehavior(CUFF_RADIUS, MAX_ATTEMPTS, 2, 5, locks, mock(DetainmentService.class),
		                               playerId::equals);
		when(cop.distanceTo(player)).thenReturn(1.0);
		when(cop.hasLineOfSight(player)).thenReturn(true);
		when(cop.attemptCuff(player)).thenReturn(true);
		behavior.onEnter(cop);

		behavior.tick(cop);

		verify(cop, never()).attemptCuff(player);
		verify(cop, never()).transitionTo(CopState.GUARDING);
		verify(cop).transitionTo(CopState.PURSUING);
	}

	@Test
	@DisplayName("a successful cuff resets the count")
	void successResetsCount() {
		escape();
		escape();

		// in range through the whole wind-up, then the cuff lands
		when(cop.distanceTo(player)).thenReturn(1.0);
		when(cop.hasLineOfSight(player)).thenReturn(true);
		when(cop.attemptCuff(player)).thenReturn(true);
		behavior.onEnter(cop);
		for (int i = 0; i < 3; i++) behavior.tick(cop);
		verify(cop).transitionTo(CopState.GUARDING);
		behavior.onExit(cop);

		escape();
		escape();

		verify(cop, never()).transitionTo(CopState.COMBAT);
	}

	@Test
	@DisplayName("a new target resets the count")
	void newTargetResetsCount() {
		escape();
		escape();

		UUID   otherId = UUID.randomUUID();
		Player other   = mock(Player.class);
		when(other.getUniqueId()).thenReturn(otherId);
		when(other.isOnline()).thenReturn(true);
		bukkit.statics().when(() -> Bukkit.getPlayer(otherId)).thenReturn(other);
		when(cop.getTargetPlayerId()).thenReturn(otherId);
		when(cop.distanceTo(other)).thenReturn(CUFF_RADIUS + 1);

		behavior.onEnter(cop);
		behavior.tick(cop);
		behavior.onExit(cop);

		verify(cop, never()).transitionTo(CopState.COMBAT);
	}

	@Test
	@DisplayName("three break-outs from three different officers: the group escalates on the third")
	void threeEscapesAcrossDifferentOfficers_escalatesOnce() {
		CopNpc          second  = officer();
		CopNpc          third   = officer();
		CuffingBehavior secondCuffing = new CuffingBehavior(CUFF_RADIUS, MAX_ATTEMPTS, 2, 5, locks,
		                                                    mock(DetainmentService.class), id -> false);
		CuffingBehavior thirdCuffing  = new CuffingBehavior(CUFF_RADIUS, MAX_ATTEMPTS, 2, 5, locks,
		                                                    mock(DetainmentService.class), id -> false);

		escape();
		escape(second, secondCuffing);
		verify(cop, never()).transitionTo(CopState.COMBAT);
		verify(second, never()).transitionTo(CopState.COMBAT);
		assertFalse(group.isCombatAlert());

		escape(third, thirdCuffing);

		verify(third).transitionTo(CopState.COMBAT);
		assertTrue(group.isCombatAlert());
		assertTrue(group.pollResisting());
		assertFalse(group.pollResisting());
	}

	private CopNpc officer() {
		CopNpc officer = mock(CopNpc.class);
		NPC    npc     = mock(NPC.class);
		when(npc.getUniqueId()).thenReturn(UUID.randomUUID());
		when(officer.getNpc()).thenReturn(npc);
		when(officer.getTargetPlayerId()).thenReturn(playerId);
		when(officer.getGroup()).thenReturn(group);
		when(officer.distanceTo(player)).thenReturn(CUFF_RADIUS + 1);
		return officer;
	}

	private static void escape(CopNpc officer, CuffingBehavior cuffing) {
		cuffing.onEnter(officer);
		cuffing.tick(officer);
		cuffing.onExit(officer);
	}

	/** The cop claims the lock, and the suspect is already out of reach: one broken cuff. */
	private void escape() {
		when(cop.distanceTo(player)).thenReturn(CUFF_RADIUS + 1);
		behavior.onEnter(cop);
		behavior.tick(cop);
		behavior.onExit(cop);
	}
}
