package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * The suspect's tyre trail: a ring of sampled car positions, pure (no Bukkit statics, no scheduler, no clock). TDD skeleton: bodies
 * throw until the green chunks land.
 */
public final class CarTrail {

	public record Point(Location at, long time) {

	}

	public static final double STEP = 3.0;

	public static final int SIZE = 128;

	public static final double ARRIVE = 3.0;

	public void sample(Location at, long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long lastAt() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public List<Location> path(long after, long notAfter, int max) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long progress(long after, Location at, int window) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long nearest(Location at) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public @Nullable Point behind(Location from, double distance, Predicate<Location> usable) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public @Nullable Point head() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void clear() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public static List<Location> ahead(List<Location> path, Location car) {
		throw new UnsupportedOperationException("TDD stub");
	}

}
