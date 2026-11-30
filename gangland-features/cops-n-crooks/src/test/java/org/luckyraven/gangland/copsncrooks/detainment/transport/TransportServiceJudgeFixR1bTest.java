package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.logging.Logger;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 transport judge-fix r1, second pass: log lines before the exits, leg-cop cease-fire and attacker release,
 * leash yaw, spawn-failure cleanup, the deferred destroy, per-key placeholder comments. Members the fix adds are
 * reached by name so this file compiles before they exist.
 */
@DisplayName("TransportService - judge-fix r1 second pass")
class TransportServiceJudgeFixR1bTest {

	private final List<String> lines = new ArrayList<>();

	private TransportFixture                     fixture;
	private UUID                                 prisonerId;
	private org.apache.logging.log4j.core.Logger logger;
	private Level                                savedLevel;
	private AbstractAppender                     capture;

	@BeforeEach
	void setUp() {
		fixture    = new TransportFixture();
		prisonerId = fixture.prisoner.getUniqueId();
		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(TransportService.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("transport-capture-b", null, null, true) {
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

	private TransportLeg begin(TransportService service) {
		TransportService.Outcome outcome = service.start(fixture.prisoner);
		assertTrue(outcome.isStarted(), "expected a leg, fell back: " + outcome.fallbackReason());
		return outcome.leg();
	}

	private Object call(Object target, String name, Class<?>[] types, Object... args) {
		try {
			Method method = target.getClass().getMethod(name, types);
			return method.invoke(target, args);
		} catch (NoSuchMethodException e) {
			throw new AssertionError(target.getClass().getSimpleName() + "." + name + " is missing");
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private void punched(CopNpc cop, UUID target) {
		cop.transitionTo(CopState.COMBAT);
		cop.setCombatForced(true);
		cop.setTargetPlayerId(target);
	}

	/** A service whose commit and release exits snapshot the log lines present at the moment they run. */
	private TransportService snapshotting(List<List<String>> atCommit, List<List<String>> atRelease) {
		TransportService.Exits exits = new TransportService.Exits(p -> atCommit.add(new ArrayList<>(lines)),
		                                                          (p, reason) -> atRelease.add(new ArrayList<>(lines)),
		                                                          p -> {
		                                                          });
		return new TransportService(fixture.plugin, () -> fixture.settings, fixture.stations, fixture.spawner,
		                            fixture.marks, fixture.registry, fixture.detainment, fixture.alerts,
		                            fixture.messages, fixture.online::get, () -> fixture.citizens,
		                            () -> fixture.fx.clock[0], exits);
	}

	// ── J1: the log line precedes the exit ──────────────────────────────

	@Test
	@DisplayName("arrival logs 'TRANSPORT arrive' BEFORE the commit exit runs (intake logs first otherwise)")
	void arriveLogged_beforeCommit() {
		List<List<String>> atCommit  = new ArrayList<>();
		TransportService   service   = snapshotting(atCommit, new ArrayList<>());
		TransportLeg       leg       = begin(service);
		fixture.place(leg.getDriver(), 99, 0);

		service.tick();

		assertEquals(1, atCommit.size(), "commit ran once");
		assertTrue(atCommit.get(0).stream().anyMatch(l -> l.startsWith("TRANSPORT arrive")),
		           "no arrive line yet when the commit ran: " + atCommit.get(0));
	}

	@Test
	@DisplayName("a wipe logs 'TRANSPORT rescued' BEFORE the release exit runs")
	void rescuedLogged_beforeRelease() {
		List<List<String>> atRelease = new ArrayList<>();
		TransportService   service   = snapshotting(new ArrayList<>(), atRelease);
		TransportLeg       leg       = begin(service);
		leg.cops().forEach(leg::markDead);

		service.tick();

		assertEquals(1, atRelease.size(), "release ran once");
		assertTrue(atRelease.get(0).stream().anyMatch(l -> l.startsWith("TRANSPORT rescued")),
		           "no rescued line yet when the release ran: " + atRelease.get(0));
	}

	// ── J2: cease-fire for leg cops ─────────────────────────────────────

	@Test
	@DisplayName("an escort fighting a surrendered attacker (squad cease-fire) stands down to TRANSPORTING")
	void ceaseFire_standsDownEscort() {
		TransportService service  = fixture.service();
		TransportLeg     leg      = begin(service);
		Player           attacker = fixture.player(10, 10);
		CopGroup         squad    = mock(CopGroup.class);
		when(squad.isCeaseFire()).thenReturn(true);
		call(service, "setGroupLookup", new Class<?>[] {Function.class},
		     (Function<UUID, CopGroup>) id -> id.equals(attacker.getUniqueId()) ? squad : null);
		CopNpc escort = leg.getEscorts().get(0);
		punched(escort, attacker.getUniqueId());

		service.tick();

		verify(escort, never()).tick(attacker);
		assertEquals(CopState.TRANSPORTING, escort.getCurrentState());
		assertNull(escort.getTargetPlayerId());
	}

	// ── J3 (M14): attacker release ──────────────────────────────────────

	@Test
	@DisplayName("M14: releaseAttacker(id) sends a leg cop fighting that player back to TRANSPORTING's clean state")
	void releaseAttacker_clearsLegCops() {
		TransportService service  = fixture.service();
		TransportLeg     leg      = begin(service);
		Player           attacker = fixture.player(10, 10);
		CopNpc           escort   = leg.getEscorts().get(0);
		CopNpc           bystander = leg.getEscorts().get(1);
		punched(escort, attacker.getUniqueId());
		punched(bystander, UUID.randomUUID());

		call(service, "releaseAttacker", new Class<?>[] {UUID.class}, attacker.getUniqueId());

		assertNull(escort.getTargetPlayerId(), "target kept");
		verify(escort).setCombatForced(false);
		assertNotNull(bystander.getTargetPlayerId(), "another attacker's fight is untouched");
	}

	// ── J4 (M9): the leash keeps the prisoner's own facing ──────────────

	@Test
	@DisplayName("M9: the leash teleport keeps the prisoner's yaw and pitch, not the NPC's")
	void leash_keepsPrisonerFacing() {
		TransportService service = fixture.service();
		TransportLeg     leg     = begin(service);
		org.bukkit.World world   = fixture.at(0, 0).getWorld();
		when(leg.getDriver().getEntity().getLocation()).thenReturn(new Location(world, 30, 64, 2, 90f, 5f));
		when(fixture.prisoner.getLocation()).thenReturn(new Location(world, 0, 64, 0, 10f, -20f));

		service.tick();

		ArgumentCaptor<Location> to = ArgumentCaptor.forClass(Location.class);
		verify(fixture.prisoner).teleport(to.capture());
		assertEquals(10f, to.getValue().getYaw(), 0.001f);
		assertEquals(-20f, to.getValue().getPitch(), 0.001f);
	}

	// ── J5 (M11): a throw mid-spawn leaks nothing ───────────────────────

	@Test
	@DisplayName("M11: an exception while spawning the escort destroys the cops already spawned, then propagates")
	void spawnThrows_destroysSpawned() {
		org.mockito.Mockito.doAnswer(inv -> {
			if (fixture.spawned.size() >= 1) {
				throw new IllegalStateException("boom");
			}
			Location at  = inv.getArgument(0);
			CopNpc   cop = fixture.fx.cop(CopState.IDLE, at.getX(), at.getZ(), at);
			fixture.spawned.add(cop);
			return cop;
		}).when(fixture.spawner).spawnAtLocation(any(), anyInt(), anyBoolean());
		TransportService service = fixture.service();

		assertThrows(IllegalStateException.class, () -> service.start(fixture.prisoner));

		verify(fixture.spawned.get(0)).destroy(any());
		assertFalse(service.hasLeg(prisonerId));
	}

	// ── J6 (M12): the deferred destroy of the wiping cop runs ───────────

	@Test
	@DisplayName("M12: the wiping death schedules a 1-tick destroy of the dying cop, and running it destroys it once")
	void wipingDeath_deferredDestroyRuns() {
		TransportService service = fixture.service();
		TransportLeg     leg     = begin(service);
		CopNpc           dying   = leg.getEscorts().get(1);
		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		when(fixture.fx.bukkit.scheduler().runTaskLater(any(Plugin.class), any(Runnable.class), anyLong()))
				.thenReturn(mock(BukkitTask.class));

		service.onCopDeath(leg.getDriver());
		service.onCopDeath(leg.getEscorts().get(0));
		service.onCopDeath(dying);

		verify(fixture.fx.bukkit.scheduler()).runTaskLater(any(Plugin.class), later.capture(), eq(1L));
		verify(dying, never()).destroy(any());
		later.getValue().run();
		verify(dying).destroy(any());
	}

	// ── J7 (M15): a hold-click rescue is logged as a rescue ─────────────

	@Test
	@DisplayName("M15: ending a leg for a hold-click rescue logs 'TRANSPORT rescued', not an 'end reason=' line, and runs no exit")
	void clickRescue_loggedAsRescued() {
		TransportService service = fixture.service();
		TransportLeg     leg     = begin(service);
		TransportService.End click = null;
		for (TransportService.End end : TransportService.End.values()) {
			if (end.name().equals("RESCUE_CLICK")) {
				click = end;
			}
		}
		assertNotNull(click, "TransportService.End.RESCUE_CLICK is missing");

		service.end(prisonerId, click);

		assertFalse(service.hasLeg(prisonerId));
		assertTrue(lines.stream().anyMatch(l -> l.startsWith("TRANSPORT rescued")), "lines: " + lines);
		assertTrue(lines.stream().noneMatch(l -> l.contains("reason=")), "lines: " + lines);
		assertTrue(fixture.committed.isEmpty() && fixture.released.isEmpty(), "the rescuer's pipeline does the release");
		leg.cops().forEach(cop -> verify(cop).destroy(any()));
	}

	// ── J8 (M13): per-key placeholder comments ──────────────────────────

	@Test
	@DisplayName("M13: every key of both transport message files has a comment directly above naming each of its %placeholders%")
	void messageKeys_haveInlinePlaceholderComments() throws IOException {
		Pattern key = Pattern.compile("^([A-Za-z_]+):\\s*\"(.*)\"\\s*$");
		for (String name : List.of("transport_messages", "transport_messages_es")) {
			String text;
			try (InputStream in = getClass().getResourceAsStream("/copsncrooks/" + name + ".yml")) {
				assertNotNull(in, name + " is not bundled");
				text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
			String[] rows = text.split("\\R");
			int      seen = 0;
			for (int i = 0; i < rows.length; i++) {
				Matcher match = key.matcher(rows[i]);
				if (!match.matches()) {
					continue;
				}
				seen++;
				assertTrue(i > 0 && rows[i - 1].startsWith("#"), name + ": no comment directly above " + match.group(1));
				Matcher holder = Pattern.compile("%\\w+%").matcher(match.group(2));
				while (holder.find()) {
					assertTrue(rows[i - 1].contains(holder.group()),
					           name + ": comment above " + match.group(1) + " does not name " + holder.group());
				}
			}
			assertEquals(4, seen, name + " key count");
		}
	}
}
