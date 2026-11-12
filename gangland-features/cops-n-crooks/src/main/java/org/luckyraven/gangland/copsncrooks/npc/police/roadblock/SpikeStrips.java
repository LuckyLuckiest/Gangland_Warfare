package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.bukkit.World;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 0.22.0 lane roadblocks: the spike strips laid for each suspect and the "did this car just cross one" test.
 * Main thread only.
 *
 * @since 0.22.0
 */
public final class SpikeStrips {

	private final List<Strip> strips = new ArrayList<>();

	/** Registers the strip made of {@code set}'s blocks; it is live until the set's restore time. */
	public void add(TempBlockSet set) {
		strips.add(new Strip(set, new HashSet<>()));
	}

	/**
	 * Whether the segment {@code from -> to} of {@code vehicleId} crosses (passes within 1 block of the centre of) a
	 * block of a strip that is still live at {@code now} and has not hit this car yet; any car counts, not only the
	 * suspect's (P-ROAD-4). A true answer spends every crossed strip for this car: the same car again is false,
	 * another car is true.
	 */
	public boolean hit(UUID vehicleId, Location from, Location to, long now) {
		return hit(vehicleId, from, to, now, block -> true);
	}

	/**
	 * As {@link #hit(UUID, Location, Location, long)}, but a strip block counts only while {@code intact} accepts it;
	 * a block that is no longer a temporary spike strip block (already restored or replaced) is skipped.
	 */
	public boolean hit(UUID vehicleId, Location from, Location to, long now, Predicate<Location> intact) {
		boolean result = false;
		for (Strip strip : strips) {
			if (now < strip.set().restoreAtMillis() && !strip.hitBy().contains(vehicleId)
			    && crosses(strip.set(), from, to, intact)) {
				strip.hitBy().add(vehicleId);
				result = true;
			}
		}
		return result;
	}

	/** Forgets every strip whose restore time is at or before {@code now}. */
	public void prune(long now) {
		strips.removeIf(strip -> now >= strip.set().restoreAtMillis());
	}

	/** How many strips are registered (live or not yet pruned). */
	public int size() {
		return strips.size();
	}

	private static boolean crosses(TempBlockSet set, Location from, Location to, Predicate<Location> intact) {
		World world = from.getWorld();
		for (Location block : set.blocks()) {
			World blockWorld = block.getWorld();
			if (blockWorld == null || !blockWorld.equals(world) || !blockWorld.equals(to.getWorld())
			    || !intact.test(block)) {
				continue;
			}
			double distanceSquared = distanceSquaredToSegment(block.getX() + 0.5, block.getY() + 0.5,
			                                                  block.getZ() + 0.5, from, to);
			if (distanceSquared <= 1.0) {
				return true;
			}
		}
		return false;
	}

	/** Squared 3D distance from the point to the segment {@code from -> to}; a zero-length segment is its start. */
	private static double distanceSquaredToSegment(double px, double py, double pz, Location from, Location to) {
		double dx = to.getX() - from.getX();
		double dy = to.getY() - from.getY();
		double dz = to.getZ() - from.getZ();
		double lengthSquared = dx * dx + dy * dy + dz * dz;
		double t = 0.0;
		if (lengthSquared > 0.0) {
			t = ((px - from.getX()) * dx + (py - from.getY()) * dy + (pz - from.getZ()) * dz) / lengthSquared;
			t = Math.max(0.0, Math.min(1.0, t));
		}
		double cx = from.getX() + t * dx - px;
		double cy = from.getY() + t * dy - py;
		double cz = from.getZ() + t * dz - pz;
		return cx * cx + cy * cy + cz * cz;
	}

	/** One laid strip and the cars it has already spent itself on. */
	private record Strip(TempBlockSet set, Set<UUID> hitBy) {
	}
}
