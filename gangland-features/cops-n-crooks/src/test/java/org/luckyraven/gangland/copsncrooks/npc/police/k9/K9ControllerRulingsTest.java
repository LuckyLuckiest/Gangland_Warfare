package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Council C-64 rulings and docket T-1052, owned by k9-bind: K9C-6 (a Medic or a Commander never inherits the dog), the
 * cease-fire / standoff recall of a dog that is out, and the scent trail dropped with a disabled spell or a logout.
 */
@DisplayName("K9Controller - C-64 rulings (handover roles, cease-fire recall) and T-1052 trails")
class K9ControllerRulingsTest {

	private K9Fixture fx;

	@BeforeEach
	void setUp() {
		fx = new K9Fixture();
	}

	// ── K9C-6: the handover never goes to a Medic or a Commander ─────────────

	@Test
	@DisplayName("K9C-6 handover_skipsMedicAndCommander: the nearest pursuing cops are a Medic then a Commander, the dog goes to the farther plain cop")
	void handover_skipsMedicAndCommander() {
		K9Unit  unit      = fx.spawnPair();
		CopNpc  medic     = fx.cop(1, CopState.PURSUING);
		CopNpc  commander = fx.cop(2, CopState.COMBAT);
		CopNpc  plain     = fx.cop(8, CopState.PURSUING);
		fx.setRole(medic, true, false);
		fx.setRole(commander, false, true);
		fx.invalidate(fx.handler());

		fx.seconds(1);

		assertSame(unit, fx.controller.unitFor(fx.targetId));
		assertSame(plain, unit.handler(), "a Medic or a Commander never inherits the dog");
	}

	@Test
	@DisplayName("handover_skipsMountedCop: a nearer mounted PURSUING cop never inherits the dog (dog hits roll knock-off on him), the farther foot cop does (judge r1)")
	void handover_skipsMountedCop() {
		K9Unit unit    = fx.spawnPair();
		CopNpc mounted = fx.cop(1, CopState.PURSUING);
		CopNpc plain   = fx.cop(8, CopState.PURSUING);
		org.mockito.Mockito.when(mounted.isMounted()).thenReturn(true);
		fx.invalidate(fx.handler());

		fx.seconds(1);

		assertSame(unit, fx.controller.unitFor(fx.targetId));
		assertSame(plain, unit.handler());
	}

	@Test
	@DisplayName("firstPick_skipsMountedCop: C-77 the nearest PURSUING cop is mounted, the dog's first handler is the next foot cop")
	void firstPick_skipsMountedCop() {
		org.mockito.Mockito.when(fx.handler().isMounted()).thenReturn(true);
		CopNpc plain = fx.cop(5, CopState.PURSUING);

		K9Unit unit = fx.spawnPair();

		assertSame(plain, unit.handler());
	}

	@Test
	@DisplayName("isHandler: C-77 true for the bonded handler of a live unit only, false for another cop and once the unit is closed")
	void isHandler_trueOnlyForLiveUnitHandler() {
		CopNpc other = fx.cop(5, CopState.PURSUING);
		assertFalse(fx.controller.isHandler(fx.handler()), "no unit yet");
		K9Unit unit = fx.spawnPair();
		CopNpc handler = unit.handler();
		CopNpc spare   = handler == other ? fx.handler() : other;

		assertTrue(fx.controller.isHandler(handler));
		assertFalse(fx.controller.isHandler(spare));

		fx.controller.tick(fx.target, null);

		assertFalse(fx.controller.isHandler(handler), "the unit is closed");
	}

	enum Support {
		MEDIC, COMMANDER
	}

	@ParameterizedTest
	@EnumSource(Support.class)
	@DisplayName("K9C-6 handover_onlySupportLeft_closesUnit: only a Medic or a Commander is left -> the pair is closed and the dog destroyed once")
	void handover_onlySupportLeft_closesUnit(Support support) {
		fx.spawnPair();
		K9Dog  dog   = fx.dog();
		CopNpc other = fx.cop(1, CopState.PURSUING);
		fx.setRole(other, support == Support.MEDIC, support == Support.COMMANDER);
		fx.invalidate(fx.handler());

		fx.seconds(1);

		assertNull(fx.controller.unitFor(fx.targetId));
		verify(dog, times(1)).destroy(any());
	}

	@Test
	@DisplayName("K9C-6 handover_onTick_skipsSupport: the AI-tick repair path obeys the same filter")
	void handover_onTick_skipsSupport() {
		K9Unit unit   = fx.spawnPair();
		CopNpc medic  = fx.cop(1, CopState.PURSUING);
		CopNpc plain  = fx.cop(9, CopState.PURSUING);
		fx.setRole(medic, true, false);
		fx.invalidate(fx.handler());

		fx.tick();

		assertSame(plain, unit.handler());
	}

	// ── cease-fire / standoff while the dog is out ───────────────────────────

	@ParameterizedTest
	@CsvSource({"ATTACK,CEASE_FIRE", "ATTACK,STANDOFF", "TRACK,CEASE_FIRE", "TRACK,STANDOFF",
	            "TRACK_TRAIL,CEASE_FIRE", "TRACK_TRAIL,STANDOFF"})
	@DisplayName("C-64 a cease-fire or standoff recalls a dog in ATTACK or TRACK (at the find or mid-trail): RETURN, K9_Recall once, no bite, no bark")
	void ceaseFireOrStandoff_recallsDogThatIsOut(String phase, String ruling) {
		K9Unit unit;
		if (phase.equals("ATTACK")) {
			unit = fx.sendAttack();
			fx.moveDog(10);
		} else {
			unit = fx.sendTrack();
			// TRACK = at the find distance (inside Bark_Radius); TRACK_TRAIL = mid-trail, the find path is not reached
			fx.moveDog(phase.equals("TRACK_TRAIL") ? 15 : 29);
		}
		K9Dog dog = fx.dog();
		if (ruling.equals("CEASE_FIRE")) {
			fx.ceaseFire.set(true);
		} else {
			fx.standoff.set(true);
		}
		fx.advance(250L);

		fx.tick();

		assertEquals(K9Unit.State.RETURN, unit.state());
		fx.said("K9_Recall", 1);
		fx.said("K9_Found", 0);
		verify(dog, never()).attackEntity(any());
		verify(dog, never()).bark();
	}

	@Test
	@DisplayName("C-64 the recalled dog stays off: the cease-fire stays on for the next ticks and it still never bites")
	void recalledDog_staysOff() {
		K9Unit unit = fx.sendAttack();
		fx.moveDog(10);
		K9Dog dog = fx.dog();
		fx.ceaseFire.set(true);

		fx.tick();
		fx.advance(500L);
		fx.tick();

		assertEquals(K9Unit.State.RETURN, unit.state());
		verify(dog, never()).attackEntity(any());
	}

	// ── T-1052: the trail dies with a disabled spell and with a logout ───────

	@Test
	@DisplayName("T-1052 second_whileDisabled_dropsTrail: Enabled false for one second drops the trail; Enabled true again starts it empty")
	void second_whileDisabled_dropsTrail() {
		fx.recordScent(2);
		assertEquals(2, fx.controller.scentSize(fx.targetId));
		fx.settings.set(new K9Settings(false, 2, 20.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0));

		fx.seconds(1);
		fx.settings.set(K9Settings.DEFAULT);

		assertEquals(0, fx.controller.scentSize(fx.targetId), "no stale spots from before the disabled spell");
	}

	@Test
	@DisplayName("T-1052 offlineTarget_trailDropped: the target quits (no group, not online) -> the next second() drops his trail")
	void offlineTarget_trailDropped() {
		fx.recordScent(2);
		assertEquals(2, fx.controller.scentSize(fx.targetId));
		fx.currentGroup.set(null);
		fx.targetOnline.set(false);
		fx.online.remove(fx.target);

		fx.seconds(1);

		assertEquals(0, fx.controller.scentSize(fx.targetId), "a quit target is no longer in the online loop, the trail must still go");
	}
}
