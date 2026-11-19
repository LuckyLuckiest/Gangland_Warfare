package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.mockito.InOrder;

import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

/**
 * T-1127 (cnc231 acc-fix r3, PCAR-2): a cop converted while already PURSUING on foot keeps his own Citizens route, and
 * the cart then moves 0.6 blocks per tick (12 b/s) with a position sync every tick instead of the 0.8 the car task
 * applies. The rider's own navigation must be stopped before he is seated, on conversion and on re-seat.
 */
@DisplayName("PoliceCarUnits (T-1127: the rider's own navigation stops before he is seated)")
class PoliceCarUnitsStopNavigationTest {

	private PoliceCarFixture fx;

	@BeforeEach
	void setUp() {
		fx = new PoliceCarFixture();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	@Test
	@DisplayName("convert_stopsRiderNavigation_beforeSeat: stopNavigation() on the pursuing cop, then seat(car, body)")
	void convert_stopsRiderNavigation_beforeSeat() {
		fx.chase();
		fx.tick();
		Entity       car   = fx.car();
		CopNpc       rider = fx.rider();
		LivingEntity body  = fx.body(rider);

		InOrder order = inOrder(rider, fx.cars);
		order.verify(rider).stopNavigation();
		order.verify(fx.cars).seat(car, body);
	}

	@Test
	@DisplayName("remount_stopsRiderNavigation_beforeSeat: the walk back to the car ends with stopNavigation() before seat(car, body)")
	void remount_stopsRiderNavigation_beforeSeat() {
		Entity car = fx.convert();
		CopNpc rider = fx.rider();
		fx.setState(rider, CopState.CUFFING);
		fx.tick();
		fx.setState(rider, CopState.PURSUING);
		clearInvocations(rider, fx.cars);
		fx.copLoc.get(rider)[0] = new Location(fx.world, 29.5, 64, 0);
		fx.advance(50);
		fx.tick();

		InOrder order = inOrder(rider, fx.cars);
		order.verify(rider).stopNavigation();
		order.verify(fx.cars).seat(car, fx.body(rider));
	}
}
