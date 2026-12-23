package org.luckyraven.gangland.copsncrooks.npc.police.patrol;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.PullOverSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.ChaseCalls;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.RadioRig;
import org.luckyraven.gangland.crime.CrimeService;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.24.0: a driver who runs a pull-over hears the cops say so, next to the wanted line his crime sets off. */
@DisplayName("PullOverTracker - Pull_Over_Fled is heard")
class PullOverRadioTest {

	private PatrolFixture   fx;
	private CrimeService    crimes;
	private Player          driver;
	private double          x;
	private CopGroup        group;
	private RadioRig        rig;
	/** What he sits in right now, as the cops name it. */
	private String          vehicle = "red Sports Car";
	private PullOverTracker tracker;

	@BeforeEach
	void setUp() {
		fx      = new PatrolFixture();
		crimes  = mock(CrimeService.class);
		driver  = fx.player(0, 0);
		when(driver.getLocation()).thenAnswer(inv -> fx.at(x, 0));
		rig     = new RadioRig(fx.world, driver);
		tracker = new PullOverTracker(mock(JavaPlugin.class), () -> PullOverSettings.DEFAULT, () -> fx.clock[0], crimes,
		                              mock(DetainmentEconomyContract.class), PatrolFixture.messages(), id -> driver,
		                              amount -> Map.of());
		tracker.setOnOrder(new ChaseCalls(rig.radio, id -> group, p -> vehicle, (cop, p) -> true)::toldToStop);
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private void drivesOn() {
		tracker.order(driver, 15.0);
		fx.clock[0] += 6_000;
		x = 90;
		tracker.onSpeed(driver.getUniqueId(), 15.0);
		tracker.tick();
		rig.pass(30);
	}

	@Test
	@DisplayName("his crime makes him wanted in the same tick: he hears the wanted line and then this one, with the way he went since the order")
	void fled_isHeardAfterTheWantedLine() {
		doAnswer(inv -> {
			group = new CopGroup(driver.getUniqueId());
			return rig.radio.dispatch(group, driver, "Dispatch_Wanted", 1, "Officer");
		}).when(crimes).commit(any(), anyString(), any(), anyBoolean(), anyInt());

		drivesOn();

		assertEquals(1, rig.count("is wanted in"), rig.heard.toString());
		assertTrue(rig.heard("Pull_Over_Fled"), rig.heard.toString());
		assertEquals(1, rig.count(", red Sports Car, heading east."), rig.heard.toString());
	}

	@Test
	@DisplayName("R5: he left the car before the time was up: the line still names the car that was told to stop")
	void fledThenGotOut_namesTheCar() {
		tracker.order(driver, 15.0);
		vehicle = "vehicle";
		drivesOn();

		assertEquals(1, rig.count(", red Sports Car, heading east."), rig.heard.toString());
	}

	@Test
	@DisplayName("no chase came of it (the crime gave no star): the cops still say it")
	void fledWithoutAChase_isHeard() {
		drivesOn();

		assertEquals(1, rig.count(", red Sports Car, heading east."), rig.heard.toString());
	}
}
