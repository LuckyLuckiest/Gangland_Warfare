package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.mockito.InOrder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Owner ruling C-81 (SPEC-0.23.0 P-MNT-2 and P-MNT-8, D-23-37): a rider who leaves the chase gets off and his horse
 * stays on that spot and waits; when he chases again, or heads home, he walks back and mounts it. Rules R1-R11 of the
 * brief (R12, the {@code Remount_Radius} key, is in {@code YamlCopConfigProviderHeavyUnitsTest}).
 *
 * <p>Geometry in the fixture: the horse is made at the rider's feet (0, 64, 0) and never moves unless a test moves it;
 * the rider stands at {@code copPos} (x, 64, 0) and the target at {@code targetPos} (x, 64, 0, default 30).
 */
@DisplayName("MountedUnits - the horse waits where its cop got off, he mounts it again (C-81)")
class MountedStayTest {

	/** Every state that is neither a chase (PURSUING, COMBAT) nor going home (RETURNING, IDLE). */
	private static final CopState[] OFF_STATES = {CopState.CUFFING, CopState.GUARDING, CopState.POSTED, CopState.PATROL,
	                                              CopState.WARNING, CopState.OVERWATCH, CopState.TRANSPORTING};

	private MountedFixture fx;
	private MountedLog     log;

	@BeforeEach
	void setUp() {
		fx  = new MountedFixture();
		log = new MountedLog();
	}

	@AfterEach
	void tearDown() {
		log.close();
	}

	// ── helpers ──────────────────────────────────────────────────────────────

	/** Mounts the first cop, then he leaves the chase for {@code state}: one tick puts him on foot, the horse waits at (0, 64, 0). */
	private CopHorse getOff(CopState state) {
		CopHorse horse = fx.mounted();
		fx.setState(fx.rider(), state);
		fx.tick();
		return horse;
	}

	/** Got off for CUFFING; now he stands at {@code riderX}, the target at {@code targetX}, and he is PURSUING again. */
	private CopHorse waitingChase(double riderX, double targetX) {
		CopHorse horse = getOff(CopState.CUFFING);
		fx.copPos.get(fx.rider())[0] = riderX;
		fx.targetPos[0]              = targetX;
		fx.setState(fx.rider(), CopState.PURSUING);
		return horse;
	}

	/** Ticks until the rider is back on his horse (at most 5 ticks); fails the test when he never is. */
	private void tickUntilRemounted() {
		for (int i = 0; i < 5 && !fx.rider().isMounted(); i++) {
			fx.tick();
		}
		assertTrue(fx.rider().isMounted(), "the rider is on his horse again: " + log.lines);
	}

	private int logged(String state) {
		return log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=" + state + " at=-?\\d+,-?\\d+,-?\\d+").size();
	}

	private int loggedAtAll() {
		return log.matching("MOUNTED .*").size();
	}

	/** {@code rider.navigateTo} aimed at the horse's spot (0, 64, 0). */
	private static Location horseSpot() {
		return argThat((Location at) -> at != null && at.getX() == 0 && at.getY() == 64 && at.getZ() == 0);
	}

	private void noRemountHappened(CopHorse horse) {
		assertEquals(1, fx.mountCalls.size(), "the mounter was called for the first mount only");
		assertFalse(fx.rider().isMounted());
		assertEquals(0, logged("remounted"), log.lines.toString());
		verify(horse, never()).destroy();
	}

	// ── R1: getting off ──────────────────────────────────────────────────────

	@Test
	@DisplayName("getOff_horseWaits: in every non-chase state the rider is put on foot once, the Mount is kept, the horse NPC is not destroyed and stands still, one state=dismounted line at the spot")
	void getOff_horseWaits() {
		for (CopState state : OFF_STATES) {
			tearDown();
			setUp();
			CopHorse horse = fx.mounted();
			CopNpc   rider = fx.rider();
			fx.setState(rider, state);
			clearInvocations(horse);
			fx.tick();
			assertEquals(1, fx.dismounted.size(), state + ": dismounter called once");
			assertSame(rider.getNpc(), fx.dismounted.get(0));
			verify(rider).setMounted(false);
			assertFalse(rider.isMounted(), state + ": on foot");
			verify(horse, never()).destroy();
			verify(horse, atLeastOnce()).stopNavigation();
			verify(horse, never()).navigateTo(any(Location.class));
			verify(horse, never()).pursue(any(), any(), anyDouble());
			assertTrue(fx.freed.isEmpty(), state + ": no free horse");
			assertEquals(1, logged("dismounted"), state + " " + log.lines);
			assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=dismounted at=0,64,0").size(),
			             state + " at the horse's spot: " + log.lines);

			fx.tick();
			fx.tick();
			fx.sweep();
			assertEquals(1, fx.dismounted.size(), state + ": once per get-off, not every tick");
			assertEquals(1, logged("dismounted"), state + ": logged once, not every tick: " + log.lines);
			verify(horse, never()).destroy();
			assertEquals(1, fx.factoryCalls, state + ": no second horse");
			tearDown();
		}
	}

	@Test
	@DisplayName("returningOrIdle_staysMounted: a RETURNING or IDLE rider never gets off (existing ride-home rule is unchanged)")
	void returningOrIdle_staysMounted() {
		for (CopState state : new CopState[]{CopState.RETURNING, CopState.IDLE}) {
			tearDown();
			setUp();
			CopHorse horse = fx.mounted();
			fx.setState(fx.rider(), state);
			fx.tick();
			assertTrue(fx.dismounted.isEmpty(), state.name());
			assertTrue(fx.rider().isMounted(), state.name());
			verify(horse, never()).destroy();
			assertEquals(0, logged("dismounted"));
			tearDown();
		}
	}

	// ── R2: the waiting horse ────────────────────────────────────────────────

	@Test
	@DisplayName("waiting_noDriveNoStall: ticks and sweeps while the horse waits never drive it and never report it stalled, whatever the clock says")
	void waiting_noDriveNoStall() {
		CopHorse horse = getOff(CopState.CUFFING);
		verify(horse, never()).destroy();
		clearInvocations(horse);
		fx.sweep();
		fx.runSeconds(30);
		fx.advanceSeconds(600);
		fx.tick();
		fx.sweepTask().run();
		verify(horse, never()).pursue(any(), any(), anyDouble());
		verify(horse, never()).navigateTo(any(Location.class));
		verify(horse, never()).destroy();
		assertEquals(0, logged("stalled"), log.lines.toString());
		assertEquals(1, fx.dismounted.size());
		assertEquals(2, loggedAtAll(), "only the mounted line and the one get-off line: " + log.lines);
	}

	@Test
	@DisplayName("waiting_horseGone: a waiting horse that became invalid or lost its body ends the mount (sweep and tick), no free horse, never remounted")
	void waiting_horseGone_endsTheMount() {
		for (String via : new String[]{"sweep", "tick"}) {
			tearDown();
			setUp();
			CopHorse horse = getOff(CopState.CUFFING);
			verify(horse, never()).destroy();
			fx.horseValid.get(horse).set(false);
			if (via.equals("sweep")) {
				fx.sweep();
			} else {
				fx.tick();
			}
			assertTrue(fx.freed.isEmpty(), via + ": no free horse");
			verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
			fx.setState(fx.rider(), CopState.PURSUING);
			fx.copPos.get(fx.rider())[0] = 2;
			fx.tick();
			fx.tick();
			assertEquals(1, fx.mountCalls.size(), via + ": nothing to mount");
			verify(fx.rider(), never()).navigateTo(any(Location.class));
			assertFalse(fx.rider().isMounted());
			tearDown();
		}
	}

	@Test
	@DisplayName("waiting_horseWorldless: a waiting horse whose body has no world is not in the rider's world: no remount, no crash, still waiting")
	void waiting_horseWorldless_noCrash() {
		CopHorse horse = fx.mounted();
		when(fx.horseBody.get(horse).getLocation()).thenAnswer(inv -> new Location(null, 0, 64, 0));
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		verify(horse, never()).destroy();
		fx.copPos.get(fx.rider())[0] = 2;
		fx.setState(fx.rider(), CopState.PURSUING);
		assertDoesNotThrow(() -> {
			fx.tick();
			fx.tick();
		});
		verify(fx.rider(), never()).navigateTo(any(Location.class));
		noRemountHappened(horse);
	}

	// ── R3: remount during the chase ─────────────────────────────────────────

	@Test
	@DisplayName("remount_inRadius: PURSUING, horse 10 blocks away, target 20 away -> he walks to the horse, within 3 blocks the mounter is called, setMounted(true), one state=remounted line, the next tick drives the horse; the stall baseline was reset")
	void remount_inRadius() {
		CopHorse horse = getOff(CopState.CUFFING);
		CopNpc   rider = fx.rider();
		fx.advanceSeconds(60);
		fx.copPos.get(rider)[0] = 10;
		fx.setState(rider, CopState.PURSUING);
		clearInvocations(rider, horse);

		fx.tick();
		verify(rider).navigateTo(horseSpot());
		assertEquals(1, fx.mountCalls.size(), "10 blocks away: still walking");
		assertFalse(rider.isMounted());
		verify(horse, never()).pursue(any(), any(), anyDouble());
		verify(horse, never()).destroy();

		fx.copPos.get(rider)[0] = 2.5;
		fx.tick();
		assertEquals(2, fx.mountCalls.size(), "mounter.test(rider, horse) once he is within 3 blocks");
		assertSame(rider.getNpc(), fx.mountCalls.get(1)[0]);
		assertSame(horse.getNpc(), fx.mountCalls.get(1)[1]);
		assertTrue(rider.isMounted());
		verify(rider, times(1)).setMounted(true);
		assertEquals(1, logged("remounted"), log.lines.toString());
		verify(horse, never()).destroy();

		clearInvocations(horse, rider);
		fx.tick();
		verify(horse).pursue(eq(fx.target), isNull(), eq(48.0));
		verify(rider).pauseNavigation();

		// the 60 s he waited are not a stall: the baseline (clock and horse position) was reset at the remount
		fx.sweep();
		fx.runSeconds(4);
		assertEquals(1, fx.dismounted.size(), "not dismounted again: " + log.lines);
		verify(horse, never()).destroy();
		assertEquals(0, logged("stalled"));
	}

	@Test
	@DisplayName("remount_mounterFalse: a refused mount leaves him waiting, tries again on the next ticks, logs nothing for a failed try, and mounts when the mounter says yes")
	void remount_mounterFalse_staysWaiting() {
		CopHorse horse = waitingChase(2, 30);
		fx.mountWorks.set(false);
		int before = loggedAtAll();
		fx.tick();
		fx.tick();
		fx.tick();
		assertTrue(fx.mountCalls.size() >= 3, "tries again each tick: " + fx.mountCalls.size());
		assertFalse(fx.rider().isMounted());
		assertEquals(before, loggedAtAll(), "no log spam on a failed try: " + log.lines);
		assertTrue(log.warnings.isEmpty(), log.warnings.toString());
		verify(horse, never()).destroy();
		assertEquals(0, logged("remounted"));

		fx.mountWorks.set(true);
		tickUntilRemounted();
		assertEquals(1, logged("remounted"), log.lines.toString());
	}

	@Test
	@DisplayName("remount_notInAFight: COMBAT with the target 5 blocks from him -> no walk back, no mount; at exactly 8.0 blocks still none, past 8.0 he goes")
	void remount_notInAFight() {
		CopHorse horse = waitingChase(10, 15);
		CopNpc   rider = fx.rider();
		fx.setState(rider, CopState.COMBAT);
		fx.tick();
		fx.tick();
		verify(rider, never()).navigateTo(any(Location.class));
		noRemountHappened(horse);

		fx.setState(rider, CopState.PURSUING);
		fx.targetPos[0] = 18;
		fx.tick();
		verify(rider, never()).navigateTo(any(Location.class));
		assertEquals(1, fx.mountCalls.size(), "exactly 8.0 is not 'farther than 8.0'");

		fx.targetPos[0] = 18.5;
		fx.tick();
		verify(rider).navigateTo(horseSpot());
	}

	@Test
	@DisplayName("remount_combat_farTarget: COMBAT with the target 28 blocks from him is a chase too: he walks back, mounts, one state=remounted line")
	void remount_combat_farTarget() {
		CopHorse horse = waitingChase(2, 30);
		fx.setState(fx.rider(), CopState.COMBAT);
		tickUntilRemounted();
		assertEquals(1, logged("remounted"), log.lines.toString());
		assertEquals(2, fx.mountCalls.size());
		verify(horse, never()).destroy();
	}

	@Test
	@DisplayName("remount_mountBoundary: the mounter is called at exactly 3.0 blocks from the horse (not farther than 3.0), at 3.5 he only walks")
	void remount_mountBoundary() {
		CopHorse horse = waitingChase(3.5, 30);
		fx.tick();
		verify(fx.rider()).navigateTo(horseSpot());
		assertEquals(1, fx.mountCalls.size(), "3.5 blocks: still walking");
		fx.copPos.get(fx.rider())[0] = 3.0;
		fx.tick();
		assertEquals(2, fx.mountCalls.size(), "3.0 blocks: the mounter is called");
		assertTrue(fx.rider().isMounted());
		verify(horse, never()).destroy();
	}

	@Test
	@DisplayName("remount_targetInOtherWorld: the target stands in another world -> the fight check is passed even at 5 blocks, he walks back (no distance across worlds, no crash)")
	void remount_targetInOtherWorld() {
		waitingChase(10, 15);
		World far = mock(World.class);
		when(fx.target.getWorld()).thenReturn(far);
		when(fx.target.getLocation()).thenAnswer(inv -> new Location(far, 15, 64, 0));
		assertDoesNotThrow(fx::tick);
		verify(fx.rider()).navigateTo(horseSpot());
	}

	@Test
	@DisplayName("remount_outOfRadius: horse 30 blocks away (radius 24) -> it keeps waiting during the whole chase, nothing is logged per tick, never stalled; at exactly 24.0 he goes, at 24.5 he does not")
	void remount_outOfRadius_keepsWaiting() {
		CopHorse horse = waitingChase(30, 100);
		CopNpc   rider = fx.rider();
		int      lines = loggedAtAll();
		fx.sweep();
		fx.runSeconds(20);
		verify(rider, never()).navigateTo(any(Location.class));
		verify(horse, never()).pursue(any(), any(), anyDouble());
		noRemountHappened(horse);
		assertEquals(lines, loggedAtAll(), "R5: nothing logged per tick: " + log.lines);
		assertEquals(0, logged("stalled"));
		assertEquals(0, logged("abandoned"));

		fx.copPos.get(rider)[0] = 24.5;
		fx.tick();
		verify(rider, never()).navigateTo(any(Location.class));
		fx.copPos.get(rider)[0] = 24.0;
		fx.tick();
		verify(rider).navigateTo(horseSpot());
	}

	@Test
	@DisplayName("remount_radiusZero: Remount_Radius 0 -> never remounts, the horse still waits during the chase")
	void remount_radiusZero_neverRemounts() {
		fx.settings.set(new MountedSettings(true, 2, 1.6, 0.25, 120, 0.0));
		CopHorse horse = waitingChase(1, 30);
		CopNpc   rider = fx.rider();
		fx.sweep();
		fx.runSeconds(10);
		verify(rider, never()).navigateTo(any(Location.class));
		noRemountHappened(horse);
	}

	@Test
	@DisplayName("remount_otherWorld: the rider and the horse in different worlds -> no remount and no crash, the horse keeps waiting")
	void remount_riderInOtherWorld() {
		CopHorse horse = waitingChase(2, 30);
		CopNpc   rider = fx.rider();
		World    far   = mock(World.class);
		LivingEntity body = fx.copBody.get(rider);
		when(body.getWorld()).thenReturn(far);
		when(body.getLocation()).thenAnswer(inv -> new Location(far, 2, 64, 0));
		assertDoesNotThrow(() -> {
			fx.tick();
			fx.tick();
		});
		verify(rider, never()).navigateTo(any(Location.class));
		noRemountHappened(horse);
	}

	@Test
	@DisplayName("remount_handlerSkipped: a cop who is a dog handler is never remounted (C-77), the horse keeps waiting")
	void remount_handlerSkipped() {
		CopHorse horse = waitingChase(2, 30);
		fx.handlers.add(fx.rider());
		fx.tick();
		fx.tick();
		verify(fx.rider(), never()).navigateTo(any(Location.class));
		noRemountHappened(horse);
	}

	@Test
	@DisplayName("remount_handlerHeadingHome: a dog handler who is RETURNING or IDLE, horse in range, is never remounted either (C-77): no walk back, no mount, the horse keeps waiting")
	void remount_handlerHeadingHome_noRemount() {
		for (CopState state : new CopState[]{CopState.RETURNING, CopState.IDLE}) {
			tearDown();
			setUp();
			CopHorse horse = getOff(CopState.CUFFING);
			fx.copPos.get(fx.rider())[0] = 10;
			fx.handlers.add(fx.rider());
			fx.setState(fx.rider(), state);
			fx.tick();
			verify(fx.rider(), never()).navigateTo(any(Location.class));
			fx.copPos.get(fx.rider())[0] = 2;
			fx.tick();
			fx.tick();
			verify(fx.rider(), never()).navigateTo(any(Location.class));
			assertEquals(1, fx.mountCalls.size(), state + ": the mounter was called for the first mount only");
			assertFalse(fx.rider().isMounted(), state.name());
			assertEquals(0, logged("remounted"), state + " " + log.lines);
			verify(horse, never()).destroy();
			tearDown();
		}
	}

	@Test
	@DisplayName("remount_invalidRider: a rider whose body is gone (not a death) ends the mount: horse destroyed, no free horse, nothing remounted")
	void remount_invalidRider_endsTheMount() {
		CopHorse horse = waitingChase(2, 30);
		verify(horse, never()).destroy();
		fx.invalidate(fx.rider());
		fx.tick();
		verify(horse, times(1)).destroy();
		assertTrue(fx.freed.isEmpty());
		assertEquals(1, fx.mountCalls.size());
	}

	// ── R4: heading home ─────────────────────────────────────────────────────

	@Test
	@DisplayName("headingHome_remountsThenRidesHome: RETURNING or IDLE within the radius -> walks back (no fight condition: the target may be 3 blocks away), mounts, then the horse walks to the beat anchor")
	void headingHome_remountsThenRidesHome() {
		for (CopState state : new CopState[]{CopState.RETURNING, CopState.IDLE}) {
			tearDown();
			setUp();
			CopHorse horse = getOff(CopState.CUFFING);
			CopNpc   rider = fx.rider();
			Location beat  = new Location(fx.world, -40, 64, 0);
			when(rider.getBeatAnchor()).thenReturn(beat);
			fx.copPos.get(rider)[0] = 10;
			fx.targetPos[0]         = 13;
			fx.setState(rider, state);
			clearInvocations(horse, rider);

			fx.tick();
			verify(rider).navigateTo(horseSpot());
			assertEquals(1, fx.mountCalls.size(), state + ": still walking");

			fx.copPos.get(rider)[0] = 2.5;
			tickUntilRemounted();
			assertEquals(2, fx.mountCalls.size(), state.name());
			assertEquals(1, logged("remounted"), log.lines.toString());
			verify(horse, never()).destroy();

			clearInvocations(horse, rider);
			fx.tick();
			InOrder order = inOrder(horse, rider);
			order.verify(horse).navigateTo(argThat((Location at) -> at.getX() == -40 && at.getY() == 64));
			order.verify(rider).pauseNavigation();
			verify(horse, never()).pursue(any(), any(), anyDouble());
			tearDown();
		}
	}

	@Test
	@DisplayName("headingHome_outOfRadius: RETURNING or IDLE and the horse 30 blocks away (radius 24) -> the horse is given up: destroyed once, state=abandoned, no free horse, never remounted")
	void headingHome_outOfRadius_abandoned() {
		for (CopState state : new CopState[]{CopState.RETURNING, CopState.IDLE}) {
			tearDown();
			setUp();
			CopHorse horse = getOff(CopState.CUFFING);
			CopNpc   rider = fx.rider();
			verify(horse, never()).destroy();
			fx.copPos.get(rider)[0] = 30;
			fx.setState(rider, state);
			fx.tick();
			verify(horse, times(1)).destroy();
			assertEquals(1, logged("abandoned"), state + " " + log.lines);
			assertTrue(fx.freed.isEmpty(), state + ": no free horse");
			verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
			fx.tick();
			fx.sweep();
			fx.units.endAll();
			verify(horse, times(1)).destroy();
			assertEquals(1, logged("abandoned"), "once: " + log.lines);
			assertEquals(1, fx.mountCalls.size());
			assertFalse(rider.isMounted());
			tearDown();
		}
	}

	@Test
	@DisplayName("headingHome_handlerOutOfRadius: a dog handler who is RETURNING or IDLE with the horse 30 blocks away is not remounted but the horse is still given up (R4): destroyed once, state=abandoned, no free horse")
	void headingHome_handlerOutOfRadius_abandoned() {
		for (CopState state : new CopState[]{CopState.RETURNING, CopState.IDLE}) {
			tearDown();
			setUp();
			CopHorse horse = getOff(CopState.CUFFING);
			CopNpc   rider = fx.rider();
			fx.handlers.add(rider);
			fx.copPos.get(rider)[0] = 30;
			fx.setState(rider, state);
			fx.tick();
			verify(horse, times(1)).destroy();
			assertEquals(1, logged("abandoned"), state + " " + log.lines);
			assertTrue(fx.freed.isEmpty(), state + ": no free horse");
			verify(rider, never()).navigateTo(any(Location.class));
			assertEquals(1, fx.mountCalls.size(), state.name());
			assertFalse(rider.isMounted(), state.name());
			tearDown();
		}
	}

	@Test
	@DisplayName("headingHome_radiusZero: Remount_Radius 0 and the rider right beside the horse, RETURNING -> the horse is given up (abandoned), no remount")
	void headingHome_radiusZero_abandoned() {
		fx.settings.set(new MountedSettings(true, 2, 1.6, 0.25, 120, 0.0));
		CopHorse horse = getOff(CopState.CUFFING);
		fx.copPos.get(fx.rider())[0] = 1;
		fx.setState(fx.rider(), CopState.RETURNING);
		fx.tick();
		verify(horse, times(1)).destroy();
		assertEquals(1, logged("abandoned"), log.lines.toString());
		assertTrue(fx.freed.isEmpty());
		assertEquals(1, fx.mountCalls.size());
	}

	@Test
	@DisplayName("headingHome_otherWorld: the rider went to another world while the horse waited and he is RETURNING -> abandoned, no crash")
	void headingHome_otherWorld_abandoned() {
		CopHorse     horse = getOff(CopState.CUFFING);
		CopNpc       rider = fx.rider();
		World        far   = mock(World.class);
		LivingEntity body  = fx.copBody.get(rider);
		when(body.getWorld()).thenReturn(far);
		when(body.getLocation()).thenAnswer(inv -> new Location(far, 2, 64, 0));
		fx.setState(rider, CopState.RETURNING);
		assertDoesNotThrow(fx::tick);
		verify(horse, times(1)).destroy();
		assertEquals(1, logged("abandoned"), log.lines.toString());
		assertTrue(fx.freed.isEmpty());
	}

	// ── R6: the rider dies while the horse waits ─────────────────────────────

	@Test
	@DisplayName("riderDeathWhileWaiting: onRiderDeath -> the horse NPC destroyed and a vanilla tamed saddled non-persistent horse spawned at the horse's spot, tracked, state=freed only (never state=knocked)")
	void riderDeathWhileWaiting_horseFreedAtItsSpot() {
		CopHorse horse = getOff(CopState.CUFFING);
		CopNpc   rider = fx.rider();
		fx.moveHorse(horse, 7);
		verify(horse, never()).destroy();
		fx.units.onRiderDeath(rider);
		fx.invalidate(rider);
		verify(horse, times(1)).destroy();
		assertEquals(1, fx.freed.size(), log.lines.toString());
		Horse free = fx.freed.get(0);
		verify(fx.world).spawnEntity(argThat((Location at) -> at.getX() == 7 && at.getY() == 64), eq(EntityType.HORSE));
		verify(free).setTamed(true);
		verify(fx.freedInv.get(free)).setSaddle(argThat(item -> item != null && item.getType() == Material.SADDLE));
		verify(free).setPersistent(false);
		verify(free, never()).setPersistent(true);
		assertEquals(1, logged("freed"), log.lines.toString());
		assertEquals(0, logged("knocked"), "a waiting horse is freed, nobody is knocked off: " + log.lines);

		fx.units.onRiderDeath(rider);
		fx.sweep();
		fx.tick();
		assertEquals(1, fx.freed.size(), "a second signal frees nothing more");
		verify(horse, times(1)).destroy();
		assertEquals(1, logged("freed"));
	}

	@Test
	@DisplayName("riderDeathWhileWaiting_theft: the freed horse is a Horse_Theft for the player who rides it, as in P-MNT-4")
	void riderDeathWhileWaiting_theft() {
		getOff(CopState.CUFFING);
		fx.units.onRiderDeath(fx.rider());
		fx.invalidate(fx.rider());
		assertEquals(1, fx.freed.size(), "the waiting horse was freed: " + log.lines);
		Horse  free  = fx.freed.get(0);
		Player thief = fx.player("Thief");
		when(free.getPassengers()).thenReturn(List.<Entity>of(thief));
		fx.sweep();
		verify(fx.crimes, times(1)).commit(eq(thief), eq("Horse_Theft"), any(Location.class));
		verify(free).setPersistent(true);
		assertEquals(1, log.matching("MOUNTED Thief cop=\\d+ horse=\\d+ state=stolen at=\\d+,\\d+,\\d+").size(), log.lines.toString());
	}

	@Test
	@DisplayName("riderDeathWhileWaiting_expiry: an untaken freed horse is removed after Free_Horse_Seconds, as in P-MNT-5")
	void riderDeathWhileWaiting_expiry() {
		getOff(CopState.CUFFING);
		fx.units.onRiderDeath(fx.rider());
		fx.invalidate(fx.rider());
		assertEquals(1, fx.freed.size(), "the waiting horse was freed: " + log.lines);
		Horse free = fx.freed.get(0);
		fx.sweep();
		fx.advanceSeconds(119);
		fx.sweepTask().run();
		verify(free, never()).remove();
		fx.advanceSeconds(1);
		fx.sweepTask().run();
		verify(free, times(1)).remove();
		assertEquals(1, logged("expired"), log.lines.toString());
	}

	// ── R7: a hit on a cop who is off his horse ──────────────────────────────

	@Test
	@DisplayName("hitWhileWaiting: onRiderHit with the cop off his horse draws no knock-off roll and changes nothing; once he is mounted again the roll is drawn")
	void hitWhileWaiting_noRngConsumed() {
		CopHorse horse = waitingChase(2, 30);
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.roll.set(0.0);
		int rollsBefore = fx.rolls.get();
		fx.units.onRiderHit(fx.rider(), fx.target);
		assertEquals(rollsBefore, fx.rolls.get(), "the RNG is not consumed");
		assertTrue(fx.freed.isEmpty());
		verify(horse, never()).destroy();
		assertEquals(0, logged("knocked"));

		fx.setState(fx.rider(), CopState.PURSUING);
		tickUntilRemounted();
		fx.units.onRiderHit(fx.rider(), fx.target);
		assertEquals(rollsBefore + 1, fx.rolls.get(), "a rider on his horse rolls again");
		assertEquals(1, fx.freed.size(), "roll 0.0 knocks him off");
		assertEquals(1, logged("knocked"), log.lines.toString());
	}

	// ── R8: every end path removes a waiting horse, no free horse ────────────

	@Test
	@DisplayName("endPaths: group null or changed, rider released, target offline, rider invalid, sweep of an ended chase, endAll -> the waiting horse is destroyed once, no free horse, nothing left tracked")
	void endPaths_waitingHorseRemoved() {
		String[] paths = {"groupNull", "groupChanged", "riderReleased", "targetOffline", "riderInvalid", "sweepGroupGone",
		                  "sweepTargetOffline", "endAll"};
		for (String path : paths) {
			tearDown();
			setUp();
			CopHorse horse = getOff(CopState.CUFFING);
			verify(horse, never()).destroy();
			switch (path) {
				case "groupNull" -> fx.units.tick(fx.target, null);
				case "groupChanged" -> fx.units.tick(fx.target, mock(CopGroup.class));
				case "riderReleased" -> {
					fx.copGroup.get(fx.rider()).set(null);
					fx.tick();
				}
				case "targetOffline" -> {
					fx.targetOnline.set(false);
					fx.tick();
				}
				case "riderInvalid" -> {
					fx.invalidate(fx.rider());
					fx.tick();
				}
				case "sweepGroupGone" -> {
					fx.currentGroup.set(null);
					fx.sweep();
				}
				case "sweepTargetOffline" -> {
					fx.targetOnline.set(false);
					fx.sweep();
				}
				default -> fx.units.endAll();
			}
			verify(horse, times(1)).destroy();
			assertTrue(fx.freed.isEmpty(), path + ": no free horse");
			verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
			// nothing left tracked: a later sweep, endAll or chase tick does not touch it again or remount
			fx.units.endAll();
			fx.sweep();
			verify(horse, times(1)).destroy();
			assertEquals(1, fx.mountCalls.size(), path);
			tearDown();
		}
	}

	// ── R9: the stall rule is unchanged ──────────────────────────────────────

	@Test
	@DisplayName("stall_afterRemount: a remounted horse that stands still for 5 s stalls like any ridden horse: destroyed, state=stalled once, no free horse, the cop is not remounted again")
	void stall_afterRemount() {
		CopHorse horse = waitingChase(2, 30);
		CopNpc   rider = fx.rider();
		tickUntilRemounted();
		fx.sweep();
		fx.runSeconds(4);
		assertEquals(1, fx.dismounted.size(), "4 s without progress is a pause: " + log.lines);
		verify(horse, never()).destroy();
		fx.runSeconds(2);
		assertEquals(2, fx.dismounted.size(), "stalled: the rider is put on foot");
		verify(horse, times(1)).destroy();
		assertEquals(1, logged("stalled"), log.lines.toString());
		assertTrue(fx.freed.isEmpty());
		fx.runSeconds(3);
		assertEquals(2, fx.mountCalls.size(), "a stalled horse is gone, the cop is not remounted");
		assertEquals(1, fx.factoryCalls, "and gets no second horse");
		verify(horse, times(1)).destroy();
		assertFalse(rider.isMounted());
	}

	@Test
	@DisplayName("getOffAgain_afterRemount: the owner's loop - remounted, gets off again, the horse waits again, he remounts again: 2 get-offs, 2 remounts, the horse is never destroyed, no second horse")
	void getOffAgain_afterRemount() {
		CopHorse horse = waitingChase(2, 30);
		CopNpc   rider = fx.rider();
		tickUntilRemounted();
		assertEquals(1, logged("remounted"), log.lines.toString());

		fx.setState(rider, CopState.CUFFING);
		fx.tick();
		assertEquals(2, fx.dismounted.size(), "got off again: " + log.lines);
		assertFalse(rider.isMounted());
		verify(horse, never()).destroy();
		assertEquals(2, logged("dismounted"), log.lines.toString());

		fx.tick();
		fx.tick();
		assertEquals(2, fx.dismounted.size(), "once per get-off, not every tick");

		fx.setState(rider, CopState.PURSUING);
		tickUntilRemounted();
		assertEquals(2, logged("remounted"), log.lines.toString());
		assertEquals(3, fx.mountCalls.size());
		verify(horse, never()).destroy();
		assertEquals(1, fx.factoryCalls, "one horse per cop per life");
		assertTrue(fx.freed.isEmpty());
	}

	// ── R10: one horse per cop per life ──────────────────────────────────────

	@Test
	@DisplayName("waitingHorse_neverGetsASecondHorse: a cop with a waiting horse is in tried and in mounts; tryMount never gives him another")
	void waitingHorse_neverGetsASecondHorse() {
		CopHorse horse = waitingChase(40, 100);
		fx.spawnedAgo(fx.rider(), 200);
		fx.tick();
		fx.tick();
		fx.tick();
		assertEquals(1, fx.factoryCalls, "no second horse NPC is asked for");
		assertEquals(1, fx.horses.size());
		noRemountHappened(horse);
	}

	// ── R11: isolation ───────────────────────────────────────────────────────

	@Test
	@DisplayName("otherTarget_leavesWaitingMountsAlone: another wanted player's tick never destroys, drives or remounts a waiting horse (B3)")
	void otherTarget_leavesWaitingMountsAlone() {
		CopHorse horse      = waitingChase(2, 30);
		CopNpc   rider      = fx.rider();
		Player   other      = fx.player("Other");
		CopGroup otherGroup = mock(CopGroup.class);
		UUID     otherId    = other.getUniqueId();
		when(otherGroup.getTargetPlayerId()).thenReturn(otherId);
		clearInvocations(horse, rider);
		fx.units.tick(other, otherGroup);
		fx.units.tick(other, null);
		verify(horse, never()).destroy();
		verify(horse, never()).navigateTo(any(Location.class));
		verify(rider, never()).navigateTo(any(Location.class));
		assertEquals(1, fx.mountCalls.size(), "not his chase: no remount");
		assertFalse(rider.isMounted());

		tickUntilRemounted();
		assertEquals(1, logged("remounted"));
	}

	// ── nothing is persisted ─────────────────────────────────────────────────

	@Test
	@DisplayName("waitingHorse_neverPersisted: the waiting horse NPC is never saved (no SHOULD_SAVE true), also after the remount")
	void waitingHorse_neverPersisted() {
		waitingChase(2, 30);
		tickUntilRemounted();
		NPC horseNpc = fx.horseNpcs.get(0);
		verify(fx.stores.get(horseNpc), never()).setPersistent(any(NPC.Metadata.class), eq(true));
		assertEquals(2, fx.mountCalls.size());
	}
}
