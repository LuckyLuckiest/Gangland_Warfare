package org.luckyraven.gangland.copsncrooks.npc.police;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager.FanOut;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.0 lane seam, P-K9-6 (DESIGN-k9-carrier 2.3): {@link CopManager#fanOutToAttack} tips the spot unless the squad
 * has a fresh sighting, then (unless post-escape search, cease-fire or standoff) forces every cop after the group's
 * target that is not GUARDING or RETURNING into COMBAT. It never queues the Resisting line.
 */
@DisplayName("CopManager.fanOutToAttack - the worried K9 party fans out and fights")
class CopManagerFanOutTest {

	private CopManagerFixture fx;
	private Player            target;
	private UUID              targetId;
	private CopGroup          group;
	private Location          spot;

	@BeforeEach
	void setUp() {
		fx       = new CopManagerFixture();
		target   = fx.player(0, 0);
		targetId = target.getUniqueId();
		group    = new CopGroup(targetId);
		spot     = new Location(fx.world, 40, 64, 40);
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	/** A valid cop of the group in {@code state}, after {@code after}. */
	private CopNpc cop(CopState state, UUID after) {
		CopNpc cop = fx.cop(state, 5, 5);
		cop.setTargetPlayerId(after);
		group.add(cop);
		return cop;
	}

	/** A valid cop of the group in {@code state}, after the group's target. */
	private CopNpc cop(CopState state) {
		return cop(state, targetId);
	}

	@Test
	@DisplayName("every cop of the target except GUARDING and RETURNING becomes forced COMBAT (a deny-list, IDLE included)")
	void pursuingAndCombat_becomeForcedCombat() {
		CopNpc pursuing  = cop(CopState.PURSUING);
		CopNpc fighting  = cop(CopState.COMBAT);
		CopNpc idle      = cop(CopState.IDLE);
		CopNpc guarding  = cop(CopState.GUARDING);
		CopNpc returning = cop(CopState.RETURNING);

		FanOut mode = fx.manager.fanOutToAttack(group, spot);

		assertEquals(FanOut.FIGHT, mode);
		assertEquals(CopState.COMBAT, pursuing.getCurrentState());
		assertTrue(pursuing.isCombatForced());
		assertEquals(CopState.COMBAT, fighting.getCurrentState());
		assertTrue(fighting.isCombatForced());
		// P-K9-6 is a deny-list (not GUARDING/RETURNING): a cop in any other state, IDLE here, joins the fight
		assertEquals(CopState.COMBAT, idle.getCurrentState());
		assertTrue(idle.isCombatForced());
		assertEquals(CopState.GUARDING, guarding.getCurrentState());
		assertFalse(guarding.isCombatForced());
		assertEquals(CopState.RETURNING, returning.getCurrentState());
		assertFalse(returning.isCombatForced());
		verify(guarding, never()).transitionTo(any());
		verify(returning, never()).transitionTo(any());
	}

	@Test
	@DisplayName("0.22.0 x 0.23.0 item 1: a TRANSPORTING escort or driver is never pulled to COMBAT, even listed in the chase group with the same target")
	void transportingEscort_neverPulledToCombat() {
		CopNpc pursuing = cop(CopState.PURSUING);
		CopNpc escort   = cop(CopState.TRANSPORTING);

		fx.manager.fanOutToAttack(group, spot);

		assertEquals(CopState.COMBAT, pursuing.getCurrentState());
		assertEquals(CopState.TRANSPORTING, escort.getCurrentState());
		assertFalse(escort.isCombatForced());
		verify(escort, never()).transitionTo(any());
	}

	@Test
	@DisplayName("0.22.0 x 0.23.0 item 1: roadblock staff (POSTED, no chase target) and a fresh escort outside the group are never touched")
	void roadblockStaffAndOutsideEscort_untouched() {
		CopNpc pursuing = cop(CopState.PURSUING);
		CopNpc posted   = cop(CopState.POSTED, null);
		CopNpc outside  = fx.cop(CopState.TRANSPORTING, 7, 7);
		outside.setTargetPlayerId(targetId);

		fx.manager.fanOutToAttack(group, spot);

		assertEquals(CopState.COMBAT, pursuing.getCurrentState());
		assertEquals(CopState.POSTED, posted.getCurrentState());
		assertFalse(posted.isCombatForced());
		assertEquals(CopState.TRANSPORTING, outside.getCurrentState());
		assertFalse(outside.isCombatForced());
		verify(posted, never()).transitionTo(any());
		verify(outside, never()).transitionTo(any());
	}

	@Test
	@DisplayName("the target joins the combat alerts, so arrivals spawn combat-forced")
	void setsCombatAlert() {
		cop(CopState.PURSUING);
		assertFalse(fx.manager.hasCombatAlert(targetId));

		fx.manager.fanOutToAttack(group, spot);

		assertTrue(fx.manager.hasCombatAlert(targetId));
	}

	@Test
	@DisplayName("no Resisting line is queued or said: resistingPending stays false")
	void noResistingLine() {
		cop(CopState.PURSUING);

		fx.manager.fanOutToAttack(group, spot);

		assertFalse(group.pollResisting());
		verify(fx.radio, never()).sayFromLeader(any(CopGroup.class), eq("Resisting"));
	}

	@Test
	@DisplayName("without a fresh sighting the spot is tipped: the squad's last known location moves to it")
	void noFreshSighting_tipsTheSpot() {
		cop(CopState.PURSUING);
		assertFalse(group.getSquad().hasFreshSighting());

		fx.manager.fanOutToAttack(group, spot);

		assertEquals(40.0, group.getSquad().lastKnownLocation().getX(), 1e-6);
		assertEquals(40.0, group.getSquad().lastKnownLocation().getZ(), 1e-6);
	}

	@Test
	@DisplayName("a fresh sighting is not overwritten by a tip, and the cops still fight")
	void freshSighting_noTip() {
		CopNpc pursuing = cop(CopState.PURSUING);
		group.getSquad().reportSighting(new Location(fx.world, 7, 64, 7));
		assertTrue(group.getSquad().hasFreshSighting());

		FanOut mode = fx.manager.fanOutToAttack(group, spot);

		assertEquals(FanOut.FIGHT, mode);
		assertEquals(7.0, group.getSquad().lastKnownLocation().getX(), 1e-6);
		assertEquals(CopState.COMBAT, pursuing.getCurrentState());
		assertTrue(pursuing.isCombatForced());
	}

	@Test
	@DisplayName("post-escape search: tip only, no state change, no combat alert (D9)")
	void searching_tipOnly() {
		CopNpc pursuing = cop(CopState.PURSUING);
		when(fx.targeting.isSearching(targetId)).thenReturn(true);

		FanOut mode = fx.manager.fanOutToAttack(group, spot);

		assertEquals(FanOut.TIP, mode);
		assertEquals(40.0, group.getSquad().lastKnownLocation().getX(), 1e-6);
		assertEquals(CopState.PURSUING, pursuing.getCurrentState());
		assertFalse(pursuing.isCombatForced());
		assertFalse(fx.manager.hasCombatAlert(targetId));
	}

	@Test
	@DisplayName("cease-fire: tip only, the cops are not forced into combat (D9)")
	void ceaseFire_tipOnly() {
		CopNpc pursuing = cop(CopState.PURSUING);
		group.setCeaseFire(true);

		FanOut mode = fx.manager.fanOutToAttack(group, spot);

		assertEquals(FanOut.TIP, mode);
		assertEquals(40.0, group.getSquad().lastKnownLocation().getX(), 1e-6);
		assertEquals(CopState.PURSUING, pursuing.getCurrentState());
		assertFalse(pursuing.isCombatForced());
		assertFalse(fx.manager.hasCombatAlert(targetId));
	}

	@Test
	@DisplayName("a running standoff: tip only; once it has ended the party fights")
	void standoff_tipOnly_untilItEnds() {
		CopNpc pursuing = cop(CopState.PURSUING);
		group.setStandoffUntil(fx.clock[0] + 10_000L);

		assertEquals(FanOut.TIP, fx.manager.fanOutToAttack(group, spot));
		assertEquals(CopState.PURSUING, pursuing.getCurrentState());
		assertFalse(fx.manager.hasCombatAlert(targetId));

		group.setStandoffUntil(fx.clock[0] - 1L);

		assertEquals(FanOut.FIGHT, fx.manager.fanOutToAttack(group, spot));
		assertEquals(CopState.COMBAT, pursuing.getCurrentState());
	}

	@Test
	@DisplayName("a group cop whose target is someone else keeps its state, and so does an invalid cop")
	void otherTargetAndInvalidCops_untouched() {
		CopNpc elsewhere = cop(CopState.PURSUING, UUID.randomUUID());
		CopNpc dead      = cop(CopState.PURSUING);
		when(dead.isValid()).thenReturn(false);

		fx.manager.fanOutToAttack(group, spot);

		assertEquals(CopState.PURSUING, elsewhere.getCurrentState());
		assertFalse(elsewhere.isCombatForced());
		verify(elsewhere, never()).transitionTo(any());
		assertEquals(CopState.PURSUING, dead.getCurrentState());
		verify(dead, never()).transitionTo(any());
	}

	@Test
	@DisplayName("C-62: a restrained target (HANDCUFFED or JAILED) is only tipped, no combat is forced")
	void restrainedTarget_tipOnly() {
		CopNpc pursuing = cop(CopState.PURSUING);
		when(fx.detainment.isRestrained(target)).thenReturn(true);

		FanOut mode = fx.manager.fanOutToAttack(group, spot);

		assertEquals(FanOut.TIP, mode);
		assertEquals(CopState.PURSUING, pursuing.getCurrentState());
		assertFalse(pursuing.isCombatForced());
		assertFalse(fx.manager.hasCombatAlert(targetId));
		assertEquals(40.0, group.getSquad().lastKnownLocation().getX(), 1e-6);
	}

	@Test
	@DisplayName("C-62: the fan-out leaves a cop mid-cuff (CUFFING) alone while the rest of the party fights")
	void cuffingCop_notPulledOut() {
		CopNpc cuffing  = cop(CopState.CUFFING);
		CopNpc pursuing = cop(CopState.PURSUING);

		FanOut mode = fx.manager.fanOutToAttack(group, spot);

		assertEquals(FanOut.FIGHT, mode);
		assertEquals(CopState.CUFFING, cuffing.getCurrentState());
		assertFalse(cuffing.isCombatForced());
		verify(cuffing, never()).transitionTo(any());
		assertEquals(CopState.COMBAT, pursuing.getCurrentState());
	}

	@Test
	@DisplayName("B1 guard: a suspect who resists still turns a CUFFING cop to forced combat (only the fan-out spares the cuffs)")
	void resisting_stillTurnsCuffingToCombat() {
		fx.manager.onWantedStart(target, CopManagerFixture.wanted(2));
		CopGroup live    = fx.manager.groupFor(targetId);
		CopNpc   cuffing = fx.cop(CopState.CUFFING, 5, 5);
		cuffing.setTargetPlayerId(targetId);
		live.add(cuffing);

		live.escalate(targetId);
		fx.manager.aiTick(targetId);

		assertEquals(CopState.COMBAT, cuffing.getCurrentState());
		assertTrue(cuffing.isCombatForced());
	}
}
