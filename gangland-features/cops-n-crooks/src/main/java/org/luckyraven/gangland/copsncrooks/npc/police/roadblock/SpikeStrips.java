package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;

import java.util.UUID;

/**
 * 0.22.0 lane roadblocks: the spike strips laid for each suspect and the "did this car just cross one" test.
 * Main thread only.
 *
 * @since 0.22.0
 */
public final class SpikeStrips {

	/** Registers the strip made of {@code set}'s blocks; it is live until the set's restore time. */
	public void add(TempBlockSet set) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * Whether the segment {@code from -> to} of {@code vehicleId} crosses (passes within 1 block of the centre of) a
	 * block of a strip that is still live at {@code now} and has not hit this car yet; any car counts, not only the
	 * suspect's (P-ROAD-4). A true answer spends every crossed strip for this car: the same car again is false,
	 * another car is true.
	 */
	public boolean hit(UUID vehicleId, Location from, Location to, long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Forgets every strip whose restore time is at or before {@code now}. */
	public void prune(long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** How many strips are registered (live or not yet pruned). */
	public int size() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
