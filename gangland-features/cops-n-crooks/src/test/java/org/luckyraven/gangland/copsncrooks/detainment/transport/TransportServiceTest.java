package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.Location;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture;
import org.luckyraven.gangland.copsncrooks.station.Station;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 lane transport (P-TRANS-1..6): the escorted walk to the station jail. */
@DisplayName("TransportService - escorted prisoner transport")
class TransportServiceTest {

	private TransportFixture fixture;
	private TransportService service;
	private UUID             prisonerId;

	@BeforeEach
	void setUp() {
		fixture    = new TransportFixture();
		service    = fixture.service();
		prisonerId = fixture.prisoner.getUniqueId();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
	}

	/** Starts the leg and returns it; fails the test when the start fell back. */
	private TransportLeg begin() {
		TransportService.Outcome outcome = service.start(fixture.prisoner);
		assertTrue(outcome.isStarted(), "expected a leg, fell back: " + outcome.fallbackReason());
		return outcome.leg();
	}

	private void assertFallback(String reason) {
		TransportService.Outcome outcome = service.start(fixture.prisoner);
		assertFalse(outcome.isStarted(), "a leg started");
		assertEquals(reason, outcome.fallbackReason());
		assertFalse(service.hasLeg(prisonerId), "a fallback must leave no leg behind");
		verify(fixture.spawner, never()).spawnAtLocation(any(), anyInt(), anyBoolean());
	}

	// ── P-TRANS-1: the start ────────────────────────────────────────────

	@Test
	@DisplayName("start spawns a driver and Escort_Size escorts at the unwatched spot, all TRANSPORTING and ungrouped")
	void start_spawnsDriverAndEscortsInTransporting() {
		TransportLeg leg = begin();

		verify(fixture.spawner, times(3)).spawnAtLocation(eq(fixture.spot), eq(3), eq(false));
		assertEquals(3, fixture.spawned.size());
		assertSame(fixture.spawned.get(0), leg.getDriver());
		assertEquals(fixture.spawned.subList(1, 3), leg.getEscorts());
		for (CopNpc cop : fixture.spawned) {
			assertEquals(TransportFixture.transporting(), cop.getCurrentState());
			verify(cop, never()).setGroup(any());
		}
		assertTrue(service.hasLeg(prisonerId));
		assertSame(leg, service.legOf(prisonerId));
		assertEquals(fixture.prisoner.getUniqueId(), leg.getPrisonerId());
		assertSame(fixture.station, leg.getStation());
	}

	@Test
	@DisplayName("the driver guards the prisoner (the hold-click rescue reads it) and the prisoner is told where to")
	void start_driverGuardsPrisoner_andPrisonerIsTold() {
		TransportLeg leg = begin();

		verify(leg.getDriver()).setGuardedPlayerId(prisonerId);
		assertTrue(fixture.sent.stream().anyMatch(line -> line.startsWith(prisonerId + ":") &&
		                                                  line.contains("PRISONER_TITLE") &&
		                                                  line.contains("Northside Station")),
		           "the prisoner got no Prisoner_Title line naming the station: " + fixture.sent);
	}

	@Test
	@DisplayName("start announces the leg to the gang once")
	void start_announcesToGang() {
		TransportLeg leg = begin();

		verify(fixture.alerts, times(1)).announce(leg);
	}

	@Test
	@DisplayName("Escort_Size sets the escort count: 0 is a lone driver, 3 is four cops")
	void start_escortSizeFromSettings() {
		fixture.settings = new TransportSettings(true, 0, 4.0, 300.0, 180, true, 10);
		assertEquals(1, service.start(fixture.prisoner).leg().cops().size());
		service.end(prisonerId, TransportService.End.CANCEL);

		fixture.spawned.clear();
		fixture.settings = new TransportSettings(true, 3, 4.0, 300.0, 180, true, 10);
		assertEquals(4, service.start(fixture.prisoner).leg().cops().size());
	}

	@Test
	@DisplayName("the tier is the one for the wanted level at the arrest (at least 1)")
	void start_tierFromWantedAtArrest() {
		fixture.row.setWantedAtArrest(0);

		begin();

		verify(fixture.spawner, times(3)).spawnAtLocation(eq(fixture.spot), eq(1), eq(false));
	}

	@Test
	@DisplayName("a second start for a prisoner already on a leg falls back (reason already), no more cops")
	void start_twice_fallsBack() {
		begin();
		fixture.spawned.clear();

		TransportService.Outcome second = service.start(fixture.prisoner);

		assertFalse(second.isStarted());
		assertEquals(TransportService.FALLBACK_ALREADY, second.fallbackReason());
		assertTrue(fixture.spawned.isEmpty());
	}

	// ── P-TRANS-5: the fallbacks ────────────────────────────────────────

	@Test
	@DisplayName("Transport.Enabled false falls back (disabled) before anything spawns")
	void disabled_fallback() {
		fixture.settings = new TransportSettings(false, 2, 4.0, 300.0, 180, true, 10);

		assertFallback(TransportService.FALLBACK_DISABLED);
	}

	@Test
	@DisplayName("Citizens absent falls back (citizens) before anything spawns")
	void citizensMissing_fallback() {
		fixture.citizens = false;

		assertFallback(TransportService.FALLBACK_CITIZENS);
	}

	@Test
	@DisplayName("no station at all falls back (no_station)")
	void noStations_fallback() {
		when(fixture.stations.all()).thenReturn(List.of());

		assertFallback(TransportService.FALLBACK_NO_STATION);
	}

	@Test
	@DisplayName("a station without a jail, or farther than Max_Distance, is no destination (no_station)")
	void noStationWithJail_fallback() {
		Station noJail = fixture.station(8, "Harbour", fixture.at(20, 0), null);
		Station tooFar = fixture.station(9, "Far", fixture.at(400, 0), 5);
		when(fixture.stations.all()).thenReturn(List.of(noJail, tooFar));

		assertFallback(TransportService.FALLBACK_NO_STATION);
	}

	@Test
	@DisplayName("Max_Distance comes from the settings: 50 leaves the station 100 blocks away out (no_station), 100 takes it")
	void maxDistanceFromSettings() {
		fixture.settings = new TransportSettings(true, 2, 4.0, 50.0, 180, true, 10);
		assertFallback(TransportService.FALLBACK_NO_STATION);

		fixture.settings = new TransportSettings(true, 2, 4.0, 100.0, 180, true, 10);
		assertSame(fixture.station, begin().getStation(), "the limit itself is inside");
	}

	@Test
	@DisplayName("the nearest station has no jail: the transport walks to the nearer one that does")
	void stationPick_skipsJaillessStation() {
		Station noJail = fixture.station(8, "Harbour", fixture.at(20, 0), null);
		Station far    = fixture.station(9, "Westside", fixture.at(-250, 0), 5);
		when(fixture.stations.all()).thenReturn(List.of(noJail, far, fixture.station));

		TransportLeg leg = begin();

		assertSame(fixture.station, leg.getStation(), "100 blocks away beats 250, and the jailless one is no choice");
	}

	@Test
	@DisplayName("a station in an unloaded world (no location) is skipped")
	void stationPick_skipsUnloadedWorld() {
		Station unloaded = fixture.station(8, "Gone", null, 4);
		when(fixture.stations.all()).thenReturn(List.of(unloaded, fixture.station));

		assertSame(fixture.station, begin().getStation());
	}

	@Test
	@DisplayName("a hunter capture (origin DEAD_OR_ALIVE) never starts a leg: no rescue of it (D-22-17)")
	void hunterCapture_fallsBackToTimer() {
		fixture.setOrigin(ArrestOrigin.DEAD_OR_ALIVE);

		assertFallback(TransportService.FALLBACK_HUNTER_CAPTURE);
	}

	@Test
	@DisplayName("every other origin walks (CUFFED, SURRENDERED, BUSTED_DOWNED, no row origin)")
	void otherOrigins_walk() {
		for (ArrestOrigin origin : new ArrestOrigin[] {ArrestOrigin.CUFFED, ArrestOrigin.SURRENDERED,
		                                               ArrestOrigin.BUSTED_DOWNED, null}) {
			fixture.setOrigin(origin);
			assertTrue(service.start(fixture.prisoner).isStarted(), "origin " + origin);
			service.end(prisonerId, TransportService.End.CANCEL);
		}
	}

	@Test
	@DisplayName("no spot out of every player's view falls back (no_spawn_spot)")
	void noUnwatchedSpot_fallback() {
		when(fixture.spawner.unwatchedNear(any(Location.class))).thenReturn(null);

		assertFallback(TransportService.FALLBACK_NO_SPAWN_SPOT);
	}

	@Test
	@DisplayName("a spawn that fails midway destroys the cops already spawned and falls back (spawn_failed)")
	void spawnFailsMidway_destroysSpawned_fallback() {
		int[] calls = {0};
		doAnswer(inv -> {
			if (++calls[0] == 3) {
				return null;
			}
			Location at  = inv.getArgument(0);
			CopNpc   cop = fixture.fx.cop(org.luckyraven.gangland.copsncrooks.npc.police.state.CopState.IDLE,
			                              at.getX(), at.getZ(), at);
			fixture.spawned.add(cop);
			return cop;
		}).when(fixture.spawner).spawnAtLocation(any(), anyInt(), anyBoolean());

		TransportService.Outcome outcome = service.start(fixture.prisoner);

		assertFalse(outcome.isStarted());
		assertEquals(TransportService.FALLBACK_SPAWN_FAILED, outcome.fallbackReason());
		assertEquals(2, fixture.spawned.size());
		for (CopNpc cop : fixture.spawned) {
			fixture.verifyDestroyedWithMark(cop);
		}
		assertFalse(service.hasLeg(prisonerId));
		verify(fixture.alerts, never()).announce(any());
	}

	// ── P-TRANS-2: arrival ──────────────────────────────────────────────

	@Test
	@DisplayName("each tick walks the driver to the station and the escorts after the driver, and ticks every leg cop")
	void tick_walksDriverToStation_escortsFollow() {
		TransportLeg leg = begin();
		fixture.place(leg.getDriver(), 30, 2);

		service.tick();

		verify(leg.getDriver()).navigateTo(fixture.stationAt);
		verify(leg.getDriver()).tick(null);
		for (CopNpc escort : leg.getEscorts()) {
			verify(escort).navigateTo(leg.getDriver().getEntity().getLocation());
			verify(escort).tick(null);
		}
		assertTrue(fixture.committed.isEmpty());
	}

	@Test
	@DisplayName("a driver within 3 blocks of the station ends the leg ARRIVE: commit exactly once, cops despawned")
	void arrivalCommitsOnce() {
		TransportLeg leg = begin();
		fixture.place(leg.getDriver(), 99, 0);

		service.tick();
		service.tick();

		assertEquals(List.of(fixture.prisoner), fixture.committed);
		assertTrue(fixture.released.isEmpty());
		assertFalse(service.hasLeg(prisonerId));
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
		assertTrue(fixture.sent.stream().anyMatch(line -> line.contains("ARRIVED")), "no Arrived line: " + fixture.sent);
	}

	@Test
	@DisplayName("a driver 10 blocks from the station is not there yet: nothing commits")
	void notYetArrived_noCommit() {
		TransportLeg leg = begin();
		fixture.place(leg.getDriver(), 90, 0);

		service.tick();

		assertTrue(fixture.committed.isEmpty());
		assertTrue(service.hasLeg(prisonerId));
		verify(leg.getDriver()).tick(null);
	}

	@Test
	@DisplayName("the arrival radius is 3 blocks from the station: 3.1 is not there, exactly 3.0 is")
	void arrivalBoundary_threeBlocks() {
		TransportLeg leg = begin();

		fixture.place(leg.getDriver(), 96.9, 0);
		service.tick();
		assertTrue(fixture.committed.isEmpty(), "3.1 blocks away is not arrived");
		assertTrue(service.hasLeg(prisonerId));

		fixture.place(leg.getDriver(), 97, 0);
		service.tick();
		assertEquals(List.of(fixture.prisoner), fixture.committed);
		assertFalse(service.hasLeg(prisonerId));
	}

	@Test
	@DisplayName("arrival is the leading cop's: an escort standing at the station while the driver is far commits nothing")
	void arrival_measuredFromTheLeadOnly() {
		TransportLeg leg = begin();
		fixture.place(leg.getDriver(), 50, 0);
		fixture.place(leg.getEscorts().get(0), 99, 0);

		service.tick();

		assertTrue(fixture.committed.isEmpty());
		assertTrue(service.hasLeg(prisonerId));
	}

	// ── P-TRANS-1: the leash ────────────────────────────────────────────

	@Test
	@DisplayName("a prisoner 6 blocks from the driver (Leash_Distance 4) is teleported next to him")
	void leashPullsPrisoner() {
		TransportLeg leg = begin();
		fixture.place(fixture.prisoner, 8, 2);

		service.tick();

		verify(fixture.prisoner).teleport(argThat((Location to) -> to.distance(fixture.spot) <= 2.0));
	}

	@Test
	@DisplayName("a prisoner inside Leash_Distance is left alone")
	void leashLeavesPrisonerInsideDistance() {
		TransportLeg leg = begin();
		fixture.place(fixture.prisoner, 4, 2);

		service.tick();

		verify(leg.getDriver()).tick(null);
		verify(fixture.prisoner, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("Leash_Distance comes from the settings: at 8 a prisoner 6 blocks away stays, one 10 blocks away is pulled")
	void leashDistanceFromSettings() {
		fixture.settings = new TransportSettings(true, 2, 8.0, 300.0, 180, true, 10);
		begin();

		fixture.place(fixture.prisoner, 8, 2);
		service.tick();
		verify(fixture.prisoner, never()).teleport(any(Location.class));

		fixture.place(fixture.prisoner, 12, 2);
		service.tick();
		verify(fixture.prisoner).teleport(argThat((Location to) -> to.distance(fixture.spot) <= 2.0));
	}

	@Test
	@DisplayName("the driver dead and an escort alive: the escort leads (walks, and the leash reads from him)")
	void driverDead_escortLeads() {
		TransportLeg leg    = begin();
		CopNpc       escort = leg.getEscorts().get(0);
		PatrolFixture.kill(leg.getDriver());
		fixture.place(escort, 30, 2);
		fixture.place(fixture.prisoner, 0, 2);

		service.tick();

		verify(escort).navigateTo(fixture.stationAt);
		verify(fixture.prisoner).teleport(argThat((Location to) -> to.distance(fixture.fx.at(30, 2)) <= 2.0));
		verify(leg.getDriver(), never()).tick(any());
		assertTrue(fixture.released.isEmpty(), "one dead cop is not a wipe");
	}

	// ── P-TRANS-4: the wipe ─────────────────────────────────────────────

	@Test
	@DisplayName("the driver and both escorts dead: the prisoner is released RESCUED exactly once, cops despawned")
	void allEscortDead_rescued() {
		TransportLeg leg = begin();
		leg.cops().forEach(PatrolFixture::kill);

		service.tick();
		service.tick();

		assertEquals(List.of(ReleaseReason.RESCUED), fixture.releaseReasons());
		assertSame(fixture.prisoner, fixture.released.get(0)[0]);
		assertTrue(fixture.committed.isEmpty());
		assertFalse(service.hasLeg(prisonerId));
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
			verify(cop, never()).attemptCuff(any());
		}
		assertTrue(fixture.sent.stream().anyMatch(line -> line.contains("RESCUED")), "no Rescued line: " + fixture.sent);
	}

	@Test
	@DisplayName("the driver and one escort dead, one escort alive: no rescue, the survivor is still ticked")
	void oneEscortAlive_notRescued() {
		TransportLeg leg = begin();
		PatrolFixture.kill(leg.getDriver());
		PatrolFixture.kill(leg.getEscorts().get(0));

		service.tick();

		assertTrue(fixture.released.isEmpty());
		assertTrue(service.hasLeg(prisonerId));
		verify(leg.getEscorts().get(1)).tick(null);
	}

	@Test
	@DisplayName("deaths fed through onCopDeath count at once (the body is still valid when the event fires)")
	void onCopDeath_countsTowardWipe() {
		TransportLeg leg = begin();

		service.onCopDeath(leg.getDriver());
		service.onCopDeath(leg.getEscorts().get(0));
		assertTrue(fixture.released.isEmpty(), "two of three is no wipe");
		service.onCopDeath(leg.getEscorts().get(0));
		assertTrue(fixture.released.isEmpty(), "the same death twice (silent, then noticed) counts once");
		service.onCopDeath(leg.getEscorts().get(1));

		assertEquals(List.of(ReleaseReason.RESCUED), fixture.releaseReasons());
		assertFalse(service.hasLeg(prisonerId));
	}

	@Test
	@DisplayName("onCopDeath of a cop on no leg changes nothing")
	void onCopDeath_strangerIgnored() {
		TransportLeg leg = begin();

		service.onCopDeath(mock(CopNpc.class));

		assertTrue(service.hasLeg(prisonerId));
		assertTrue(fixture.released.isEmpty());
		assertEquals(3, leg.liveCops().size());
	}

	// ── P-TRANS-5: the timeout ──────────────────────────────────────────

	@Test
	@DisplayName("past Max_Seconds the prisoner is committed at once and the cops go")
	void timeoutCommits() {
		TransportLeg leg = begin();

		fixture.fx.clock[0] += 181_000L;
		service.tick();

		assertEquals(List.of(fixture.prisoner), fixture.committed);
		assertFalse(service.hasLeg(prisonerId));
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
	}

	@Test
	@DisplayName("just inside Max_Seconds the leg runs on")
	void beforeTimeout_noCommit() {
		TransportLeg leg = begin();

		fixture.fx.clock[0] += 179_000L;
		service.tick();

		assertTrue(fixture.committed.isEmpty());
		assertTrue(service.hasLeg(prisonerId));
		verify(leg.getDriver()).tick(null);
	}

	@Test
	@DisplayName("Max_Seconds comes from the settings: at 30 the leg runs to 29.999 s and commits at 30 s")
	void maxSecondsFromSettings() {
		fixture.settings = new TransportSettings(true, 2, 4.0, 300.0, 30, true, 10);
		begin();

		fixture.fx.clock[0] += 29_999L;
		service.tick();
		assertTrue(fixture.committed.isEmpty());
		assertTrue(service.hasLeg(prisonerId));

		fixture.fx.clock[0] += 1L;
		service.tick();
		assertEquals(List.of(fixture.prisoner), fixture.committed);
		assertFalse(service.hasLeg(prisonerId));
	}

	// ── the resolver ────────────────────────────────────────────────────

	@Test
	@DisplayName("legCopOf resolves the body of every leg cop while the leg runs and nothing after it ends")
	void legCopsResolvedAsCops() {
		TransportLeg leg = begin();

		for (CopNpc cop : leg.cops()) {
			assertSame(cop, service.legCopOf(cop.getEntity()));
		}
		assertNull(service.legCopOf(fixture.prisoner));
		assertNull(service.legCopOf(null));

		service.end(prisonerId, TransportService.End.CANCEL);

		for (CopNpc cop : leg.cops()) {
			assertNull(service.legCopOf(cop.getEntity()));
		}
	}

	// ── every way a leg ends ────────────────────────────────────────────

	@Test
	@DisplayName("end CANCEL / QUIT: cops despawned, no commit, no release, no hand-back; a second end is a no-op")
	void endWithoutExit_isIdempotent() {
		for (TransportService.End reason : new TransportService.End[] {TransportService.End.CANCEL,
		                                                               TransportService.End.QUIT}) {
			fixture.spawned.clear();
			TransportLeg leg = begin();

			service.end(prisonerId, reason);
			service.end(prisonerId, reason);

			assertFalse(service.hasLeg(prisonerId));
			for (CopNpc cop : leg.cops()) {
				fixture.verifyDestroyedWithMark(cop);
			}
		}
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
		assertTrue(fixture.handedBack.isEmpty());
	}

	@Test
	@DisplayName("end for a prisoner with no leg does nothing")
	void end_withoutLeg_isNoOp() {
		service.end(UUID.randomUUID(), TransportService.End.CANCEL);

		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
	}

	@Test
	@DisplayName("a prisoner who is no longer online ends the leg quietly: shipped quit handling decides (P-TRANS-6)")
	void offlinePrisoner_endsLegWithoutExit() {
		TransportLeg leg = begin();
		fixture.online.remove(prisonerId);

		service.tick();

		assertFalse(service.hasLeg(prisonerId));
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
		assertTrue(fixture.handedBack.isEmpty());
	}

	@Test
	@DisplayName("a prisoner released by someone else (no longer handcuffed) ends the leg without any exit")
	void prisonerNoLongerCuffed_endsLeg() {
		TransportLeg leg = begin();
		when(fixture.detainment.isHandcuffed(fixture.prisoner)).thenReturn(false);

		service.tick();

		assertFalse(service.hasLeg(prisonerId));
		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
	}

	@Test
	@DisplayName("a tick offers the leg to the gang alerts")
	void tick_ticksAlerts() {
		TransportLeg leg = begin();

		service.tick();

		verify(fixture.alerts).tick(leg);
	}

	@Test
	@DisplayName("with no leg a tick does nothing")
	void tick_withoutLegs_isNoOp() {
		service.tick();

		verify(fixture.spawner, never()).spawnAtLocation(any(), anyInt(), anyBoolean());
		assertTrue(fixture.committed.isEmpty());
	}

	// ── lifecycle ───────────────────────────────────────────────────────

	@Test
	@DisplayName("onShutdown despawns the leg cops: no commit, no release, no hand-back (the persisted expiry resumes)")
	void shutdownDespawnsLegCops() {
		TransportLeg leg = begin();

		service.onShutdown();

		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
		assertFalse(service.hasLeg(prisonerId));
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
		assertTrue(fixture.handedBack.isEmpty());
		assertNull(service.legCopOf(leg.getDriver().getEntity()));
	}

	@Test
	@DisplayName("onClear (reload) despawns the leg cops and hands the prisoner back to the shipped timer, once")
	void reloadHandsTimerBack() {
		TransportLeg leg = begin();

		service.onClear();

		for (CopNpc cop : leg.cops()) {
			fixture.verifyDestroyedWithMark(cop);
		}
		assertEquals(List.of(fixture.prisoner), fixture.handedBack);
		assertTrue(fixture.committed.isEmpty());
		assertTrue(fixture.released.isEmpty());
		assertFalse(service.hasLeg(prisonerId));
	}

	@Test
	@DisplayName("onInitialize starts one repeating main-thread task every 10 ticks; onShutdown cancels it")
	void lifecycleTask() {
		BukkitTask task = mock(BukkitTask.class);
		when(fixture.fx.bukkit.scheduler().runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong()))
				.thenReturn(task);

		service.onInitialize(true);

		verify(fixture.fx.bukkit.scheduler()).runTaskTimer(eq(fixture.plugin), any(Runnable.class), eq(10L), eq(10L));

		service.onShutdown();

		verify(task).cancel();
		assertNotNull(task);
	}
}
