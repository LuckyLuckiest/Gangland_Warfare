package org.luckyraven.gangland.gadget.database;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.ParkedCar;

import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * GC-3: the repository builds a row on a Bukkit async task while the main thread changes the parked car's hidden
 * parts, so the row reads an immutable snapshot the main thread replaces, never the live set.
 */
@DisplayName("ParkedCar hidden parts - the row reads a snapshot, not the live set")
class ParkedCarHiddenPartsSnapshotTest {

	private static Object column(ParkedCar car) {
		Object[] row = new ParkedCarTable().getData(car);
		return row[row.length - 1];
	}

	@Test
	@DisplayName("getData_neverIteratesTheLiveSet: a live set that fails on every read still gives the row")
	void getData_neverIteratesTheLiveSet() {
		ParkedCar car = new ParkedCar("db", "sports_car", "world", 0, 0, 0, 0f, 0, 0, 500, null, null) {
			@Override
			public Set<String> getHiddenParts() {
				throw new AssertionError("the async row read the live set");
			}
		};
		car.setHiddenParts(List.of("Rear_Tyre_Right", "Front_Tyre_Left"));

		assertEquals("Front_Tyre_Left,Rear_Tyre_Right", column(car));
	}

	@Test
	@DisplayName("everyChange_replacesTheSnapshot: add, iterator remove and clear through the live set reach the row")
	void everyChange_replacesTheSnapshot() {
		ParkedCar car = new ParkedCar("db", "sports_car", "world", 0, 0, 0, 0f, 0, 0, 500, null, null);
		assertNull(column(car));

		car.getHiddenParts().add("Rear_Tyre_Right");
		car.getHiddenParts().add("Front_Tyre_Left");
		assertEquals("Front_Tyre_Left,Rear_Tyre_Right", column(car));
		assertEquals(List.of("Rear_Tyre_Right", "Front_Tyre_Left"), List.copyOf(car.getHiddenParts()));

		Iterator<String> it = car.getHiddenParts().iterator();
		it.next();
		it.remove();
		assertEquals("Front_Tyre_Left", column(car));

		car.getHiddenParts().clear();
		assertNull(column(car));
	}
}
