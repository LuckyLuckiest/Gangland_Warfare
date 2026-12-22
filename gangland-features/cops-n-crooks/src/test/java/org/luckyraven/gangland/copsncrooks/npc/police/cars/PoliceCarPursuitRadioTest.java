package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.ChaseCalls;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.RadioRig;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.testkit.BukkitStatics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.24.0: a police car that joins the chase says so, and the suspect hears it. */
@DisplayName("PoliceCarUnits - Vehicle_Pursuit is heard")
class PoliceCarPursuitRadioTest {

	private BukkitStatics    bukkit;
	private PoliceCarFixture fx;
	private RadioRig         rig;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		fx     = new PoliceCarFixture();
		bukkit.statics().when(() -> Bukkit.getPlayer(fx.targetId)).thenReturn(fx.target);
		when(fx.group.getTierName()).thenReturn("SWAT");
		rig = new RadioRig(fx.world, fx.target);
		fx.units.setCalls(new ChaseCalls(rig.radio, id -> fx.group, p -> "red Sports Car", (cop, p) -> true));
	}

	@AfterEach
	void tearDown() {
		fx.close();
		bukkit.close();
	}

	@Test
	@DisplayName("said by the police driver a tick after he joins, with the car and the way the suspect went, though the squad is talking")
	void joins_isHeard() {
		fx.chase();
		rig.busy(fx.group, fx.target);
		fx.units.tick(fx.target, fx.group);
		assertEquals(1, fx.carsMade.size(), "the police car joined");
		rig.pass(1);

		assertTrue(rig.heard("Vehicle_Pursuit"), rig.heard.toString());
		assertEquals(1, rig.count("a red Sports Car, heading east"), rig.heard.toString());

		fx.units.tick(fx.target, fx.group);
		rig.pass(1);
		assertEquals(1, rig.count("a red Sports Car"), "once per car, not once per tick");
	}

	@Test
	@DisplayName("a driver who is out of his car again before the line is due says nothing")
	void outAgain_silent() {
		fx.chase();
		fx.units.tick(fx.target, fx.group);
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.units.tick(fx.target, fx.group);
		rig.pass(1);

		assertFalse(rig.heard("Vehicle_Pursuit"), rig.heard.toString());
	}

	@Test
	@DisplayName("R1: a suspect who gets out before the line is due is not said to be driving")
	void suspectGotOutBeforeItIsDue_silent() {
		fx.chase();
		fx.units.tick(fx.target, fx.group);
		assertEquals(1, fx.carsMade.size(), "the police car joined");
		fx.targetSeat.set(null);
		rig.pass(1);

		assertFalse(rig.heard("Vehicle_Pursuit"), rig.heard.toString());
	}

	@Test
	@DisplayName("R1: a suspect who got out right after his last move gets no police car and no line; back in a car he does")
	void suspectAlreadyOut_noCarNoLine() {
		fx.chase();
		Entity his = fx.targetSeat.getAndSet(null);
		fx.units.tick(fx.target, fx.group);
		fx.targetSeat.set(mock(Entity.class));
		fx.units.tick(fx.target, fx.group);
		rig.pass(1);
		assertEquals(0, fx.carsMade.size(), "nothing to chase by car: on foot, then in a boat");
		assertFalse(rig.heard("Vehicle_Pursuit"), rig.heard.toString());

		fx.targetSeat.set(his);
		fx.units.tick(fx.target, fx.group);
		rig.pass(1);
		assertEquals(1, fx.carsMade.size(), "no cop's one attempt was spent on it");
		assertTrue(rig.heard("Vehicle_Pursuit"), rig.heard.toString());
	}
}
