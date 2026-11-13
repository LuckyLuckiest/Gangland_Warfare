package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 transport judge-fix r1: leg-cop combat, brief log lines, and the lane's minor defects. */
@DisplayName("TransportService - judge-fix r1")
class TransportServiceJudgeFixR1Test {

	private final List<String> lines = new ArrayList<>();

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
		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(TransportService.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("transport-capture", null, null, true) {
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

	private TransportLeg begin() {
		TransportService.Outcome outcome = service.start(fixture.prisoner);
		assertTrue(outcome.isStarted(), "expected a leg, fell back: " + outcome.fallbackReason());
		return outcome.leg();
	}

	/** Puts {@code cop} into COMBAT against {@code target} the way a punch does (state, forced flag, target id). */
	private void punched(CopNpc cop, UUID target) {
		cop.transitionTo(CopState.COMBAT);
		cop.setCombatForced(true);
		cop.setTargetPlayerId(target);
	}

	// ── leg cops in COMBAT ──────────────────────────────────────────────

	@Test
	@DisplayName("an escort in COMBAT against an online attacker keeps fighting: ticked with the attacker, still COMBAT")
	void combatWithLiveTarget_ticksTarget() {
		TransportLeg leg      = begin();
		Player       attacker = fixture.player(10, 10);
		CopNpc       escort   = leg.getEscorts().get(0);
		punched(escort, attacker.getUniqueId());

		service.tick();

		verify(escort).tick(attacker);
		verify(escort, never()).tick(null);
		assertEquals(CopState.COMBAT, escort.getCurrentState());
	}

	@Test
	@DisplayName("a punched escort whose target is gone goes back to TRANSPORTING, force cleared, and walks on")
	void combatWithoutTarget_returnsToTransporting() {
		TransportLeg leg    = begin();
		CopNpc       escort = leg.getEscorts().get(0);
		punched(escort, null);
		fixture.place(leg.getDriver(), 30, 2);

		service.tick();

		assertEquals(TransportFixture.transporting(), escort.getCurrentState());
		assertFalse(escort.isCombatForced());
		assertNull(escort.getTargetPlayerId());
		verify(escort).navigateTo(leg.getDriver().getEntity().getLocation());
		verify(escort).tick(null);
	}

	@Test
	@DisplayName("a punched cop whose attacker went offline returns to TRANSPORTING")
	void combatWithOfflineTarget_returnsToTransporting() {
		TransportLeg leg    = begin();
		CopNpc       escort = leg.getEscorts().get(0);
		punched(escort, UUID.randomUUID());

		service.tick();

		assertEquals(TransportFixture.transporting(), escort.getCurrentState());
		assertFalse(escort.isCombatForced());
		verify(escort).tick(null);
	}

	@Test
	@DisplayName("a punched driver with a dead attacker returns to TRANSPORTING and still walks to the station")
	void combatWithDeadTarget_driverResumes() {
		TransportLeg leg      = begin();
		Player       attacker = fixture.player(10, 10);
		when(attacker.isDead()).thenReturn(true);
		punched(leg.getDriver(), attacker.getUniqueId());
		fixture.place(leg.getDriver(), 30, 2);

		service.tick();

		assertEquals(TransportFixture.transporting(), leg.getDriver().getCurrentState());
		verify(leg.getDriver()).navigateTo(fixture.stationAt);
		verify(leg.getDriver()).tick(null);
	}

	// ── log lines ───────────────────────────────────────────────────────

	@Test
	@DisplayName("arrival logs 'TRANSPORT arrive <name>' (acceptance TRANS-1 greps it)")
	void arrivalLogsArriveLine() {
		TransportLeg leg = begin();
		when(fixture.prisoner.getName()).thenReturn("Runner");
		fixture.place(leg.getDriver(), 99, 0);

		service.tick();

		assertTrue(lines.contains("TRANSPORT arrive Runner"), "no arrive line: " + lines);
	}

	@Test
	@DisplayName("a wipe logs 'TRANSPORT rescued <name>' (acceptance TRANS-2 greps it)")
	void wipeLogsRescuedLine() {
		TransportLeg leg = begin();
		when(fixture.prisoner.getName()).thenReturn("Runner");
		leg.cops().forEach(org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture::kill);

		service.tick();

		assertTrue(lines.contains("TRANSPORT rescued Runner"), "no rescued line: " + lines);
	}

	@Test
	@DisplayName("timeout keeps the generic 'TRANSPORT end <name> reason=TIMEOUT' line")
	void timeoutKeepsEndLine() {
		begin();
		when(fixture.prisoner.getName()).thenReturn("Runner");
		fixture.fx.clock[0] += 181_000L;

		service.tick();

		assertTrue(lines.contains("TRANSPORT end Runner reason=TIMEOUT"), "no end line: " + lines);
	}

	// ── M1 ──────────────────────────────────────────────────────────────

	@Test
	@DisplayName("M1: the wiping death releases at once but does not destroy the dying cop inside CopDeathEvent")
	void wipingDeath_doesNotDestroyDyingCop() {
		TransportLeg leg   = begin();
		CopNpc       dying = leg.getEscorts().get(1);

		service.onCopDeath(leg.getDriver());
		service.onCopDeath(leg.getEscorts().get(0));
		service.onCopDeath(dying);

		assertEquals(1, fixture.released.size(), "the prisoner is freed at once");
		verify(dying, never()).destroy(any());
	}

	// ── M2 ──────────────────────────────────────────────────────────────

	@Test
	@DisplayName("M2: a prisoner in another world than the lead counts as beyond the leash and is teleported back")
	void prisonerInOtherWorld_isLeashed() {
		TransportLeg leg = begin();
		fixture.place(leg.getDriver(), 30, 2);
		World nether = mock(World.class);
		when(fixture.prisoner.getLocation()).thenReturn(new Location(nether, 0, 64, 0));

		service.tick();

		verify(fixture.prisoner).teleport(any(Location.class));
	}

	// ── M4 ──────────────────────────────────────────────────────────────

	@Test
	@DisplayName("M4: onInitialize twice schedules one task, not two orphaned ones")
	void onInitializeTwice_schedulesOnce() {
		when(fixture.fx.bukkit.scheduler().runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong()))
				.thenReturn(mock(BukkitTask.class));

		service.onInitialize(true);
		service.onInitialize(false);

		verify(fixture.fx.bukkit.scheduler(), times(1)).runTaskTimer(any(Plugin.class), any(Runnable.class),
		                                                             anyLong(), anyLong());
	}

	// ── M5 ──────────────────────────────────────────────────────────────

	@Test
	@DisplayName("M5: a lead with no body (entity null) still hits the Max_Seconds timeout")
	void leadWithoutBody_stillTimesOut() {
		TransportLeg leg = begin();
		for (CopNpc cop : leg.cops()) {
			when(cop.getEntity()).thenReturn(null);
		}
		fixture.fx.clock[0] += 181_000L;

		service.tick();

		assertEquals(List.of(fixture.prisoner), fixture.committed);
		assertFalse(service.hasLeg(prisonerId));
	}
}
