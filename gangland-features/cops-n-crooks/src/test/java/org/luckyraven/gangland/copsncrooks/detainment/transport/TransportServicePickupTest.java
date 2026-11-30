package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.1 lane transport-pickup (P-TRN-1): the lead escort walks to the cuffed prisoner first; the prisoner is brought to
 * him only when he cannot get there within 30 s. The prisoner stands at (0, 0), the station at (100, 0), Leash_Distance
 * is 4, Max_Seconds 180 unless a test says otherwise. A spawn spot within Leash_Distance means no phase (D-231-05).
 */
@DisplayName("TransportService - pickup phase (0.23.1 P-TRN-1)")
class TransportServicePickupTest {

	private static final String PICKUP = "TRANSPORT pickup";

	private final List<String> lines = new ArrayList<>();

	// strong reference: Location holds its World weakly in 1.16.5
	private final World otherWorld = mock(World.class);

	private TransportFixture                     fixture;
	private TransportService                     service;
	private UUID                                 prisonerId;
	private org.apache.logging.log4j.core.Logger logger;
	private Level                                savedLevel;
	private AbstractAppender                     capture;

	@BeforeEach
	void setUp() {
		fixture    = new TransportFixture();
		service    = fixture.service();
		prisonerId = fixture.prisoner.getUniqueId();
		when(fixture.prisoner.getName()).thenReturn("Runner");
		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(TransportService.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("transport-pickup-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				lines.add(event.getMessage().getFormattedMessage());
			}
		};
		capture.start();
		Configurator.setLevel(logger.getName(), Level.DEBUG);
		logger.addAppender(capture);
	}

	@AfterEach
	void tearDown() {
		logger.removeAppender(capture);
		Configurator.setLevel(logger.getName(), savedLevel);
		fixture.close();
	}

	/** Starts the leg and returns it; fails the test when the start fell back. */
	private TransportLeg begin() {
		TransportService.Outcome outcome = service.start(fixture.prisoner);
		assertTrue(outcome.isStarted(), "expected a leg, fell back: " + outcome.fallbackReason());
		return outcome.leg();
	}

	/** A leg whose escorts spawned 30 blocks from the prisoner, in the pickup phase. */
	private TransportLeg beginFar() {
		fixture.farSpawn(30, 0);
		TransportLeg leg = begin();
		assertTrue(leg.isPickingUp(), "a spawn spot 30 blocks away must open the pickup phase");
		return leg;
	}

	private void advance(long ms) {
		fixture.fx.clock[0] += ms;
	}

	private List<String> pickupLines() {
		return lines.stream().filter(line -> line.startsWith(PICKUP)).toList();
	}

	private void assertNoTeleport() {
		verify(fixture.prisoner, never()).teleport(any(Location.class));
	}

	/** The prisoner's location with a yaw and pitch, so a teleport can prove it keeps them. */
	private void prisonerLooking(float yaw, float pitch) {
		when(fixture.prisoner.getLocation()).thenAnswer(inv -> {
			Location at = fixture.at(0, 0);
			at.setYaw(yaw);
			at.setPitch(pitch);
			return at;
		});
	}

	// -- start(): when the phase opens --------------------------------------------------------------------------

	@Test
	@DisplayName("a spawn spot 30 blocks from the prisoner opens the pickup phase")
	void farSpawn_beginsPickup() {
		fixture.farSpawn(30, 0);

		TransportLeg leg = begin();

		assertTrue(leg.isPickingUp());
		assertSame(leg, service.legOf(prisonerId));
		assertTrue(pickupLines().isEmpty(), "starting the phase logs nothing: " + lines);
	}

	@Test
	@DisplayName("a spawn spot 2.8 blocks away (inside Leash_Distance 4) opens no phase: the leg is 0.22.0's")
	void nearSpawn_noPhase() {
		TransportLeg leg = begin();

		assertFalse(leg.isPickingUp());
	}

	@Test
	@DisplayName("the phase boundary is Leash_Distance: a spot exactly 4.0 away opens none, 4.1 away opens it")
	void spawnBoundary_leashDistance() {
		fixture.farSpawn(4.0, 0);
		TransportLeg inside = begin();
		assertFalse(inside.isPickingUp(), "exactly Leash_Distance is still within it");

		service.end(prisonerId, TransportService.End.CANCEL);
		fixture.farSpawn(4.1, 0);
		TransportLeg outside = begin();
		assertTrue(outside.isPickingUp(), "4.1 blocks is beyond Leash_Distance 4");
	}

	@Test
	@DisplayName("Leash_Distance comes from the settings: a spot 6 blocks away opens the phase at 4 but not at 8")
	void spawnBoundary_readsSettings() {
		fixture.farSpawn(6, 0);
		assertTrue(begin().isPickingUp());

		service.end(prisonerId, TransportService.End.CANCEL);
		fixture.settings = new TransportSettings(true, 2, 8.0, 300.0, 180, true, 10);
		assertFalse(begin().isPickingUp());
	}

	@Test
	@DisplayName("a spawn spot in another world than the prisoner opens the phase, however close its x and z")
	void spawnInOtherWorld_beginsPickup() {
		fixture.spawnAt(new Location(otherWorld, 2, 64, 2));

		assertTrue(begin().isPickingUp());
	}

	@Test
	@DisplayName("a spawn spot whose world is null opens the phase and does not throw")
	void spawnWithNullWorld_beginsPickup() {
		fixture.spawnAt(new Location(null, 2, 64, 2));

		assertTrue(begin().isPickingUp());
	}

	@Test
	@DisplayName("a far spawn still announces the leg to the gang and tells the prisoner where to (the gang can rescue)")
	void pickup_stillAnnouncesAndTellsPrisoner() {
		TransportLeg leg = beginFar();

		verify(fixture.alerts).announce(leg);
		assertTrue(fixture.sent.stream().anyMatch(line -> line.startsWith(prisonerId + ":") &&
		                                                  line.contains("PRISONER_TITLE") &&
		                                                  line.contains("Northside Station")),
		           "the prisoner got no Prisoner_Title line: " + fixture.sent);
	}

	@Test
	@DisplayName("Citizens absent: the start still falls back to the shipped timer, no leg and no phase")
	void citizensAbsent_noLegNoPhase() {
		fixture.citizens = false;
		fixture.farSpawn(30, 0);

		TransportService.Outcome outcome = service.start(fixture.prisoner);

		assertFalse(outcome.isStarted());
		assertEquals(TransportService.FALLBACK_CITIZENS, outcome.fallbackReason());
		assertFalse(service.hasLeg(prisonerId));
	}

	// -- tick(): during the phase -------------------------------------------------------------------------------

	@Test
	@DisplayName("in the phase the prisoner is never teleported: the lead walks to him, the escorts follow the lead")
	void pickup_noTeleport_leadWalksToPrisoner() {
		TransportLeg leg    = beginFar();
		CopNpc       driver = leg.getDriver();

		service.tick();
		service.tick();
		service.tick();

		assertNoTeleport();
		verify(driver, atLeastOnce()).navigateTo(eq(fixture.at(0, 0)));
		verify(driver, never()).navigateTo(fixture.stationAt);
		for (CopNpc escort : leg.getEscorts()) {
			verify(escort, atLeastOnce()).navigateTo(eq(fixture.at(30, 0)));
			verify(escort, never()).navigateTo(fixture.stationAt);
		}
		for (CopNpc cop : leg.cops()) {
			verify(cop, times(3)).tick(null);
		}
		assertTrue(leg.isPickingUp());
		assertTrue(pickupLines().isEmpty(), "still walking, so no pickup line yet: " + lines);
	}

	@Test
	@DisplayName("every phase tick runs the gang alert tick as a 0.22.0 tick does")
	void pickup_alertsTickEveryTick() {
		TransportLeg leg = beginFar();

		service.tick();
		service.tick();

		verify(fixture.alerts, times(2)).tick(leg);
	}

	@Test
	@DisplayName("the lead within Leash_Distance of the prisoner ends the phase: one 'reached' line, and the same tick walks to the station")
	void pickup_reached_thenWalksToStation() {
		TransportLeg leg    = beginFar();
		CopNpc       driver = leg.getDriver();
		advance(12_345L);
		fixture.place(driver, 3.5, 0);

		service.tick();

		assertEquals(List.of("TRANSPORT pickup Runner result=reached after=12345"), pickupLines());
		assertFalse(leg.isPickingUp());
		verify(driver).navigateTo(fixture.stationAt);
		verify(driver, never()).navigateTo(eq(fixture.at(0, 0)));
		assertNoTeleport();

		service.tick();
		service.tick();
		assertEquals(1, pickupLines().size(), "the pickup line is logged once per leg");
	}

	@Test
	@DisplayName("reached is Leash_Distance inclusive: 4.1 blocks keeps walking, exactly 4.0 ends the phase")
	void pickup_reachedBoundary() {
		TransportLeg leg    = beginFar();
		CopNpc       driver = leg.getDriver();

		fixture.place(driver, 4.1, 0);
		service.tick();
		assertTrue(leg.isPickingUp(), "4.1 blocks is not reached");
		assertTrue(pickupLines().isEmpty());

		fixture.place(driver, 4.0, 0);
		service.tick();
		assertFalse(leg.isPickingUp());
		assertEquals(1, pickupLines().size());
		assertNoTeleport();
	}

	@Test
	@DisplayName("only the lead's distance counts: an escort beside the prisoner while the driver is far does not end the phase")
	void pickup_reachedMeasuredFromTheLeadOnly() {
		TransportLeg leg = beginFar();
		fixture.place(leg.getEscorts().get(0), 1, 0);

		service.tick();

		assertTrue(leg.isPickingUp());
		assertTrue(pickupLines().isEmpty());
		assertNoTeleport();
	}

	@Test
	@DisplayName("after 'reached' a prisoner 6 blocks from the lead is teleported next to him (the 0.22.0 leash)")
	void existingLeash_unchangedAfterPickup() {
		TransportLeg leg    = beginFar();
		CopNpc       driver = leg.getDriver();
		fixture.place(driver, 3.5, 0);
		service.tick();
		assertFalse(leg.isPickingUp());
		assertNoTeleport();

		fixture.place(driver, 6, 0);
		service.tick();

		verify(fixture.prisoner).teleport(argThat((Location to) -> to.distance(fixture.at(6, 0)) <= 2.0));
		verify(driver, times(2)).navigateTo(fixture.stationAt);
		verify(driver, never()).navigateTo(eq(fixture.at(0, 0)));
	}

	@Test
	@DisplayName("a lead 30 away for 29 999 ms: no teleport, no line; at 30 000 ms 'timeout' is logged and the prisoner is brought to the lead")
	void pickup_timeout_teleports() {
		TransportLeg leg    = beginFar();
		CopNpc       driver = leg.getDriver();
		prisonerLooking(90f, 10f);

		advance(29_999L);
		service.tick();
		assertNoTeleport();
		assertTrue(leg.isPickingUp());
		assertTrue(pickupLines().isEmpty());

		advance(1L);
		service.tick();

		assertEquals(List.of("TRANSPORT pickup Runner result=timeout after=30000"), pickupLines());
		assertFalse(leg.isPickingUp());
		verify(fixture.prisoner).teleport(argThat((Location to) -> to.distance(fixture.at(30, 0)) <= 2.0 &&
		                                                           to.getYaw() == 90f && to.getPitch() == 10f));
		verify(driver).navigateTo(fixture.stationAt);

		service.tick();
		assertEquals(1, pickupLines().size(), "one pickup line per leg");
	}

	@Test
	@DisplayName("the pickup timeout counts from the leg's start, not from the first tick")
	void pickup_timeoutFromStart() {
		TransportLeg leg = beginFar();

		advance(31_000L);
		service.tick();

		assertEquals(List.of("TRANSPORT pickup Runner result=timeout after=31000"), pickupLines());
		assertFalse(leg.isPickingUp());
	}

	@Test
	@DisplayName("ARRIVE is not checked in the phase: a lead beside the station with the prisoner 30 away commits nothing")
	void pickup_noArriveCheck() {
		TransportLeg leg = beginFar();
		fixture.place(leg.getDriver(), 99, 0);

		service.tick();
		service.tick();

		assertTrue(fixture.committed.isEmpty(), "no ARRIVE while picking up");
		assertTrue(service.hasLeg(prisonerId));
		assertTrue(leg.isPickingUp());
		assertNoTeleport();
	}

	@Test
	@DisplayName("once the phase has ended ARRIVE is checked again, exactly as in 0.22.0: commit once")
	void afterPickup_arriveCommits() {
		TransportLeg leg = beginFar();
		fixture.place(leg.getDriver(), 3.5, 0);
		service.tick();
		assertFalse(leg.isPickingUp());

		fixture.place(leg.getDriver(), 99, 0);
		service.tick();
		service.tick();

		assertEquals(List.of(fixture.prisoner), fixture.committed);
		assertFalse(service.hasLeg(prisonerId));
		assertEquals(1, pickupLines().size());
	}

	@Test
	@DisplayName("Max_Seconds still counts from the start: at 20 s the leg TIMEOUTs (before the 30 s pickup timeout) with no pickup line")
	void pickup_maxSecondsFromStart() {
		fixture.settings = new TransportSettings(true, 2, 4.0, 300.0, 20, true, 10);
		TransportLeg leg = beginFar();

		advance(19_999L);
		service.tick();
		assertTrue(service.hasLeg(prisonerId));
		assertTrue(fixture.committed.isEmpty());

		advance(1L);
		service.tick();

		assertEquals(List.of(fixture.prisoner), fixture.committed);
		assertFalse(service.hasLeg(prisonerId));
		assertTrue(pickupLines().isEmpty(), "a phased leg that ends by Max_Seconds logs no pickup line: " + lines);
		assertNoTeleport();
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
	}

	@Test
	@DisplayName("the prisoner uncuffed in the phase cancels the leg as today: cops despawned, nothing committed, no pickup line")
	void pickup_cancel_uncuffed() {
		TransportLeg leg = beginFar();
		when(fixture.detainment.isHandcuffed(any(Player.class))).thenReturn(false);

		service.tick();

		assertFalse(service.hasLeg(prisonerId));
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
		assertTrue(pickupLines().isEmpty());
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
	}

	@Test
	@DisplayName("the prisoner offline in the phase cancels the leg: no teleport, no exit, no pickup line")
	void pickup_cancel_offline() {
		TransportLeg leg = beginFar();
		fixture.online.remove(prisonerId);

		service.tick();

		assertFalse(service.hasLeg(prisonerId));
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
		assertTrue(pickupLines().isEmpty());
		assertNoTeleport();
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
	}

	@Test
	@DisplayName("every leg cop dead in the phase: the prisoner is released RESCUED once, no pickup line")
	void pickup_rescued_allDead() {
		TransportLeg leg = beginFar();
		leg.cops().forEach(PatrolFixture::kill);

		service.tick();
		service.tick();

		assertEquals(List.of(ReleaseReason.RESCUED), fixture.releaseReasons());
		assertTrue(fixture.committed.isEmpty());
		assertFalse(service.hasLeg(prisonerId));
		assertTrue(pickupLines().isEmpty(), "a rescue inside the phase logs no pickup line: " + lines);
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
	}

	@Test
	@DisplayName("the driver dies in the phase: the first live escort walks to the prisoner and 'reached' is measured from him")
	void pickup_leadDies_nextLeads() {
		TransportLeg leg     = beginFar();
		CopNpc       driver  = leg.getDriver();
		CopNpc       escortA = leg.getEscorts().get(0);
		CopNpc       escortB = leg.getEscorts().get(1);
		PatrolFixture.kill(driver);
		fixture.place(escortA, 28, 0);
		fixture.place(escortB, 26, 0);

		service.tick();

		verify(escortA).navigateTo(eq(fixture.at(0, 0)));
		verify(escortB).navigateTo(eq(fixture.at(28, 0)));
		verify(driver, never()).navigateTo(any(Location.class));
		verify(driver, never()).tick(any());
		assertNoTeleport();
		assertTrue(leg.isPickingUp());
		assertTrue(fixture.released.isEmpty(), "one dead cop is not a wipe");

		fixture.place(escortA, 2, 0);
		service.tick();

		assertEquals(1, pickupLines().size());
		assertTrue(pickupLines().get(0).startsWith("TRANSPORT pickup Runner result=reached after="), pickupLines().toString());
		verify(escortA).navigateTo(fixture.stationAt);
		assertFalse(leg.isPickingUp());
	}

	@Test
	@DisplayName("the prisoner in another world during the phase: no teleport and no 'reached'; the timeout brings him")
	void pickup_otherWorld_noTeleportUntilTimeout() {
		TransportLeg leg   = beginFar();
		Location     there = new Location(otherWorld, 0, 64, 0);
		when(fixture.prisoner.getLocation()).thenAnswer(inv -> there.clone());
		fixture.place(leg.getDriver(), 0, 0);

		service.tick();
		service.tick();

		assertNoTeleport();
		assertTrue(leg.isPickingUp(), "same x and z in another world is not reached");
		assertTrue(pickupLines().isEmpty());

		advance(30_000L);
		service.tick();

		assertEquals(1, pickupLines().size());
		assertTrue(pickupLines().get(0).contains("result=timeout"), pickupLines().toString());
		verify(fixture.prisoner).teleport(argThat((Location to) -> fixture.fx.world.equals(to.getWorld())));
	}

	@Test
	@DisplayName("an escort in COMBAT with a live target still fights in the phase: ticked with the attacker, not walked")
	void pickup_combatEscortsFight() {
		TransportLeg leg      = beginFar();
		Player       attacker = fixture.player(10, 10);
		CopNpc       escort   = leg.getEscorts().get(0);
		escort.transitionTo(CopState.COMBAT);
		escort.setCombatForced(true);
		escort.setTargetPlayerId(attacker.getUniqueId());

		service.tick();

		verify(escort).tick(attacker);
		verify(escort, never()).tick(null);
		verify(leg.getDriver()).navigateTo(eq(fixture.at(0, 0)));
		assertEquals(CopState.COMBAT, escort.getCurrentState());
		assertNoTeleport();
	}

	@Test
	@DisplayName("a lead whose body is gone in the phase: the tick skips him as today, no exception, no teleport")
	void pickup_leadWithoutBody_noCrash() {
		TransportLeg leg = beginFar();
		when(leg.getDriver().getEntity()).thenReturn(null);

		service.tick();

		assertNoTeleport();
		assertTrue(service.hasLeg(prisonerId));
		assertTrue(pickupLines().isEmpty());
	}

	// -- ends inside the phase ----------------------------------------------------------------------------------

	@Test
	@DisplayName("end(RESCUE_CLICK) in the phase drops the leg as today: cops despawned, later ticks log nothing")
	void pickup_endDropsLeg() {
		TransportLeg leg = beginFar();

		service.end(prisonerId, TransportService.End.RESCUE_CLICK);
		advance(60_000L);
		service.tick();

		assertFalse(service.hasLeg(prisonerId));
		assertTrue(pickupLines().isEmpty());
		assertNoTeleport();
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
	}

	@Test
	@DisplayName("onClear in the phase hands the prisoner back to the shipped timer and logs no pickup line")
	void pickup_onClear() {
		beginFar();

		service.onClear();
		advance(60_000L);
		service.tick();

		assertEquals(List.of(fixture.prisoner), fixture.handedBack);
		assertFalse(service.hasLeg(prisonerId));
		assertTrue(pickupLines().isEmpty());
	}

	@Test
	@DisplayName("onShutdown in the phase drops the leg with no commit, no release and no pickup line")
	void pickup_onShutdown() {
		beginFar();

		service.onShutdown();
		service.tick();

		assertFalse(service.hasLeg(prisonerId));
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
		assertTrue(pickupLines().isEmpty());
	}

	// -- legs without a phase -----------------------------------------------------------------------------------

	@Test
	@DisplayName("a leg without a phase never logs 'TRANSPORT pickup', however long it walks")
	void noPhase_neverLogs() {
		TransportLeg leg = begin();
		assertFalse(leg.isPickingUp());

		fixture.place(leg.getDriver(), 3, 0);
		service.tick();
		advance(60_000L);
		fixture.place(leg.getDriver(), 50, 0);
		service.tick();

		assertTrue(pickupLines().isEmpty(), "no phase, no pickup line: " + lines);
	}

	@Test
	@DisplayName("a leg without a phase keeps today's first-tick leash and walks the lead straight to the station")
	void noPhase_leashAsToday() {
		TransportLeg leg = begin();
		fixture.place(fixture.prisoner, 8, 2);

		service.tick();

		verify(fixture.prisoner).teleport(argThat((Location to) -> to.distance(fixture.spot) <= 2.0));
		verify(leg.getDriver()).navigateTo(fixture.stationAt);
		verify(leg.getDriver(), never()).navigateTo(eq(fixture.at(8, 2)));
	}
}
