package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

/** 0.22.0 D-22-61: the shared UUID to (Location, time) map the posse tip is read from. */
@DisplayName("LastReported")
class LastReportedTest {

	private final AtomicLong clock = new AtomicLong(1_000);
	private final World      world = mock(World.class);
	private final LastReported reported = new LastReported(clock::get);

	@Test
	@DisplayName("an unknown player has no reported spot")
	void unknownPlayerHasNone() {
		assertNull(reported.get(UUID.randomUUID()));
	}

	@Test
	@DisplayName("a report stores the location and the clock reading")
	void reportStoresLocationAndTime() {
		UUID id = UUID.randomUUID();

		reported.report(id, new Location(world, 10, 64, -20));

		LastReported.Entry entry = reported.get(id);
		assertEquals(new Location(world, 10, 64, -20), entry.location());
		assertEquals(1_000, entry.at());
	}

	@Test
	@DisplayName("the stored location is a copy: moving the caller's Location afterwards does not move the tip")
	void storedLocationIsACopy() {
		UUID     id    = UUID.randomUUID();
		Location where = new Location(world, 1, 64, 1);

		reported.report(id, where);
		where.setX(500);

		assertNotSame(where, reported.get(id).location());
		assertEquals(1, reported.get(id).location().getX());
	}

	@Test
	@DisplayName("a later report replaces the earlier one, per player")
	void laterReportReplaces() {
		UUID a = UUID.randomUUID();
		UUID b = UUID.randomUUID();

		reported.report(a, new Location(world, 1, 64, 1));
		clock.set(5_000);
		reported.report(a, new Location(world, 2, 64, 2));
		reported.report(b, new Location(world, 9, 64, 9));

		assertEquals(2, reported.get(a).location().getX());
		assertEquals(5_000, reported.get(a).at());
		assertEquals(9, reported.get(b).location().getX());
	}
}
