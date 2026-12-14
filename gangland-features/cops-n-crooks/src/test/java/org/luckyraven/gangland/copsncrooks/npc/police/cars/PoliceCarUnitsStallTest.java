package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 0.23.2 T-1142 guard (F3): a police car stuck for any reason other than a WAITING car of its own chase right ahead
 * keeps the shipped 5 s stall release at the trail end too: never a getOut. Scene: see {@link PoliceCarFixture}; the
 * suspect stops at x=60 and the clock runs on in 1 s steps without creeping.
 */
@DisplayName("PoliceCarUnits stall release at the trail end (T-1142 guard: only a waiting car ahead parks the follower)")
class PoliceCarUnitsStallTest {

	private PoliceCarFixture fx;

	@BeforeEach
	void setUp() {
		fx = new PoliceCarFixture();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private void trailEndTicks(int seconds) {
		for (int i = 0; i < seconds; i++) {
			fx.advance(1000);
			fx.tick();
		}
	}

	@Test
	@DisplayName("stuckAgainstAWall_stillStallReleases: no car ahead, no progress for 5 s at the trail end: parked-and-removed as stalled, no getOut line")
	void stuckAgainstAWall_stillStallReleases() {
		Entity car = fx.convert();
		trailEndTicks(8);
		assertEquals(1, fx.log.state("stalled").size());
		verify(fx.cars).park(car);
		verify(fx.cars).remove(car);
		verify(fx.rider()).setMounted(false);
		assertEquals(0, fx.log.state("parked").size());
	}

	@Test
	@DisplayName("stuckFarFromWaitingLeader_stillStallReleases: a waiting leader 20 ahead cuts the path but the follower is not within 8 of it: shipped stall release, no getOut")
	void stuckFarFromWaitingLeader_stillStallReleases() {
		fx.cop(11, CopState.PURSUING);
		Entity a = fx.convert();
		fx.carTo(a, 47);
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertEquals(1, fx.log.state("parked").size(), "scene: the leader waits");
		assertEquals(2, fx.carsMade.size(), "scene: the follower was converted on x=27");
		Entity b = fx.car();
		trailEndTicks(8);
		assertEquals(1, fx.log.state("stalled").size());
		verify(fx.cars).remove(b);
		verify(fx.cars, times(1)).park(b);
		assertEquals(1, fx.log.state("parked").size(), "only the leader got out");
		verify(fx.cars, never()).remove(a);
	}
}
