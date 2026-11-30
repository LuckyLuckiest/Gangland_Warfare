package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.listener.police.RoadblockListener;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Acceptance round 4, B1: the listener, the real service and the real RoadFinder over a stream of CarMoveEvents as a
 * live gadget car fires them (one every 4 ticks, the first with from == to, the reported speed the commanded 16 b/s
 * while the positions advance at 16 or only about 8 blocks per second). A watched spot (a driver looking at it within
 * the watch range) is skipped, so the barrier lands at the first candidate beyond the range.
 */
@DisplayName("Roadblock - a live stream of car moves")
class RoadblockLiveStreamTest {

	/** The watch range the stub applies (the real one is max(24, Visibility_Check_Distance)). */
	private static final double WATCH = 60.0;
	private static final long   TICKS = 4;

	private RoadblockFixture fx;
	private RoadblockListener listener;
	private Player           driver;
	private Entity           car;
	private double           carX;
	private Location         last;

	@BeforeEach
	void setUp() {
		fx = new RoadblockFixture();
		fx.terrain = new RoadTerrain().fill(0, 400, 64, -4, 4, "GRAY_CONCRETE");
		driver = fx.suspect();
		car = mock(Entity.class);
		when(fx.spawner.watched(any())).thenAnswer(inv -> Math.abs(((Location) inv.getArgument(0)).getX() - carX) < WATCH);
		RoadblockSettings.Loader loader = mock(RoadblockSettings.Loader.class);
		when(loader.get()).thenAnswer(inv -> fx.settings);
		listener = new RoadblockListener(fx.service, loader);
		carX = 20.0;
		last = null;
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	/** One CarMoveEvent: the car moved {@code step} blocks, the event reports 16 b/s. */
	private void tick(double step) {
		carX += step;
		Location to = fx.at(carX, 0.5);
		listener.onCarMove(new CarMoveEvent(driver, car, last != null ? last : to, to, 16.0));
		last = to;
		fx.advance(TICKS * 50L);
	}

	@SuppressWarnings("unchecked")
	private int placedColumnX(String owner, int index) {
		ArgumentCaptor<Map<Location, BlockData>> captor = ArgumentCaptor.forClass(Map.class);
		verify(fx.tempBlocks, times(index + 1)).place(eq(owner), captor.capture(), anyLong());
		return captor.getAllValues().get(index).keySet().iterator().next().getBlockX();
	}

	private void runStream(double step, String owner) {
		for (int i = 0; i < 40; i++) {
			tick(step);
		}
		verify(fx.tempBlocks, times(1)).place(eq(owner), anyMap(), anyLong());
		int x = placedColumnX(owner, 0);
		assertTrue(x >= 20 + WATCH, "laid beyond the watch range from the start, x=" + x);

		// the cooldown holds, then the next move after it lays a second set
		fx.advance(30_000L);
		tick(step);
		verify(fx.tempBlocks, times(1)).place(eq(owner), anyMap(), anyLong());
		fx.advance(30_000L);
		tick(step);
		verify(fx.tempBlocks, times(2)).place(eq(owner), anyMap(), anyLong());
		assertEquals(2, fx.sets.size());
	}

	@Test
	@DisplayName("3 stars, positions advance at the commanded 16 b/s: a barrier beyond the watch range, then the cooldown")
	void barrier_commandedSpeed() {
		fx.stars = 3;
		runStream(3.2, "roadblock");
	}

	@Test
	@DisplayName("3 stars, positions advance at about 8 b/s as on a live server: the same barrier")
	void barrier_liveSpeed() {
		fx.stars = 3;
		runStream(1.6, "roadblock");
	}

	@Test
	@DisplayName("4 stars, commanded speed: a spike strip beyond the watch range, then the cooldown")
	void spike_commandedSpeed() {
		fx.stars = 4;
		runStream(3.2, "spike");
	}

	@Test
	@DisplayName("4 stars, live speed: the same spike strip")
	void spike_liveSpeed() {
		fx.stars = 4;
		runStream(1.6, "spike");
	}
}
