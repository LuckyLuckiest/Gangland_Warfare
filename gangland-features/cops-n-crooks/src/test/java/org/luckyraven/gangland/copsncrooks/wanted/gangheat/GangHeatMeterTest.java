package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@link GangHeatMeter} (0.22.0, P-HEAT-1, P-HEAT-2): per-turf heat that adds, cools by the minute and warns once. */
@DisplayName("GangHeatMeter - per-turf heat, cooling, one warning per climb")
class GangHeatMeterTest {

	private static final long MINUTE = 60_000L;

	private static final GangHeatSettings SPEC = new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 60);

	private static final TurfPlace EASTSIDE = new TurfPlace(1, 7, "Eastside");
	private static final TurfPlace DOCKS    = new TurfPlace(2, 8, "Docks");

	private final AtomicLong                    now      = new AtomicLong(1_000_000L);
	private final AtomicReference<GangHeatSettings> settings = new AtomicReference<>(SPEC);
	private final List<TurfPlace>               warned   = new ArrayList<>();

	private GangHeatMeter meter;

	@BeforeEach
	void setUp() {
		meter = new GangHeatMeter(settings::get, now::get, warned::add);
	}

	@Test
	@DisplayName("add: heat grows by weight x Per_Heat per turf and the new total is returned")
	void addScalesByPerHeat() {
		settings.set(new GangHeatSettings(true, 2.0, 1500, 10, 0.75, 2, 180, 10, 60));

		assertEquals(200.0, meter.add(EASTSIDE, 100), 1e-9);
		assertEquals(300.0, meter.add(EASTSIDE, 50), 1e-9);
		assertEquals(40.0, meter.add(DOCKS, 20), 1e-9);

		assertEquals(300.0, meter.heatOf(1), 1e-9);
		assertEquals(40.0, meter.heatOf(2), 1e-9);
		assertEquals(0.0, meter.heatOf(99), 1e-9);
	}

	@Test
	@DisplayName("coolsPerMinute: 1000 heat, 10 minutes, Cool_Per_Minute 10 -> 900")
	void coolsPerMinute() {
		meter.add(EASTSIDE, 1000);

		now.addAndGet(10 * MINUTE);

		assertEquals(900.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("cooling is lazy and continuous: 30 s is 5 heat, and an add cools the old heat before it adds")
	void coolsOnReadAndOnAdd() {
		meter.add(EASTSIDE, 100);

		now.addAndGet(30_000L);
		assertEquals(95.0, meter.heatOf(1), 1e-9);

		now.addAndGet(4 * MINUTE + 30_000L);
		assertEquals(70.0, meter.add(EASTSIDE, 20), 1e-9);
	}

	@Test
	@DisplayName("heat never goes below zero and a cooled-out turf reads 0")
	void neverBelowZero() {
		meter.add(EASTSIDE, 30);

		now.addAndGet(60 * MINUTE);

		assertEquals(0.0, meter.heatOf(1), 1e-9);
		assertEquals(25.0, meter.add(EASTSIDE, 25), 1e-9);
	}

	@Test
	@DisplayName("warnsOnceAtShare: crossing 75% of Raid_At warns the turf once until it drops below and climbs again")
	void warnsOnceAtShare() {
		meter.add(EASTSIDE, 1000);
		assertEquals(0, warned.size());

		meter.add(EASTSIDE, 125);
		assertEquals(List.of(EASTSIDE), warned);

		meter.add(EASTSIDE, 100);
		meter.add(EASTSIDE, 100);
		assertEquals(1, warned.size());

		now.addAndGet(25 * MINUTE);
		meter.add(EASTSIDE, 10);
		assertEquals(1, warned.size());

		meter.add(EASTSIDE, 300);
		assertEquals(List.of(EASTSIDE, EASTSIDE), warned);
	}

	@Test
	@DisplayName("a single crime that jumps past the share warns once, and each turf has its own warning")
	void jumpWarnsOncePerTurf() {
		meter.add(EASTSIDE, 1400);
		meter.add(DOCKS, 1200);
		meter.add(DOCKS, 10);

		assertEquals(List.of(EASTSIDE, DOCKS), warned);
	}

	@Test
	@DisplayName("reset forgets the heat and the warning: the next climb past the share warns again")
	void resetForgetsHeatAndWarning() {
		meter.add(EASTSIDE, 1200);
		assertEquals(1, warned.size());

		meter.reset(1);
		assertEquals(0.0, meter.heatOf(1), 1e-9);

		meter.add(EASTSIDE, 1200);
		assertEquals(2, warned.size());
	}

	@Test
	@DisplayName("tick cools every turf, so a turf nobody commits crimes on still drops")
	void tickCoolsEveryTurf() {
		meter.add(EASTSIDE, 500);
		meter.add(DOCKS, 5);

		now.addAndGet(MINUTE);
		meter.tick();

		assertEquals(490.0, meter.heatOf(1), 1e-9);
		assertEquals(0.0, meter.heatOf(2), 1e-9);
	}

	@Test
	@DisplayName("clear forgets every turf (a fresh meter, a restart or a reload holds nothing: P-HEAT-6)")
	void clearForgetsEverything() {
		meter.add(EASTSIDE, 500);
		meter.add(DOCKS, 300);

		meter.clear();

		assertEquals(0.0, meter.heatOf(1), 1e-9);
		assertEquals(0.0, meter.heatOf(2), 1e-9);
		assertEquals(0.0, new GangHeatMeter(settings::get, now::get, warned::add).heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("the settings are read on every call, so a reloaded Per_Heat or Cool_Per_Minute applies at once")
	void settingsAreReadLive() {
		meter.add(EASTSIDE, 100);

		settings.set(new GangHeatSettings(true, 3.0, 1500, 30, 0.75, 2, 180, 10, 60));
		assertEquals(400.0, meter.add(EASTSIDE, 100), 1e-9);

		now.addAndGet(MINUTE);
		assertEquals(370.0, meter.heatOf(1), 1e-9);
	}
}
