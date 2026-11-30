package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The suspect's tyre trail: a ring of sampled car positions, pure (no Bukkit statics, no scheduler, no clock).
 */
public final class CarTrail {

	public record Point(Location at, long time) {

	}

	public static final double STEP = 3.0;

	public static final int SIZE = 128;

	public static final double ARRIVE = 3.0;

	private final List<Point> points = new ArrayList<>();

	private long lastAt;

	public void sample(Location at, long now) {
		lastAt = now;
		if (!points.isEmpty()) {
			Point last = points.get(points.size() - 1);
			if (!sameWorld(last.at(), at)) {
				points.clear();
			} else if (gap(last.at(), at) < STEP) {
				return;
			}
		}
		points.add(new Point(at.clone(), now));
		if (points.size() > SIZE) {
			points.remove(0);
		}
	}

	public long lastAt() {
		return lastAt;
	}

	public List<Location> path(long after, long notAfter, int max) {
		List<Location> out = new ArrayList<>();
		for (Point p : points) {
			if (out.size() >= max) {
				break;
			}
			if (p.time() > after && p.time() <= notAfter) {
				out.add(p.at().clone());
			}
		}
		return out;
	}

	public long progress(long after, Location at, int window) {
		long best = after;
		double bestD = Double.MAX_VALUE;
		int seen = 0;
		for (Point p : points) {
			if (p.time() < after) {
				continue;
			}
			if (p.time() > after && seen++ >= window) {
				break;
			}
			if (!sameWorld(p.at(), at)) {
				continue;
			}
			double d = gapSquared(p.at(), at);
			if (d < bestD) {
				bestD = d;
				best = p.time();
			}
		}
		return best;
	}

	public long nearest(Location at) {
		long best = 0;
		double bestD = Double.MAX_VALUE;
		for (Point p : points) {
			if (!sameWorld(p.at(), at)) {
				continue;
			}
			double d = gapSquared(p.at(), at);
			if (d < bestD) {
				bestD = d;
				best = p.time();
			}
		}
		return best;
	}

	public @Nullable Point behind(Location from, double distance, Predicate<Location> usable) {
		for (int i = points.size() - 1; i >= 0; i--) {
			Point p = points.get(i);
			if (sameWorld(p.at(), from) && gap(p.at(), from) >= distance && usable.test(p.at())) {
				return new Point(p.at().clone(), p.time());
			}
		}
		return null;
	}

	public @Nullable Point head() {
		if (points.isEmpty()) {
			return null;
		}
		Point last = points.get(points.size() - 1);
		return new Point(last.at().clone(), last.time());
	}

	public void clear() {
		points.clear();
		lastAt = 0;
	}

	public static List<Location> ahead(List<Location> path, Location car) {
		int i = 0;
		while (i < path.size() && sameWorld(path.get(i), car) && gap(path.get(i), car) < ARRIVE) {
			i++;
		}
		List<Location> out = new ArrayList<>();
		for (Location l : path.subList(i, path.size())) {
			out.add(l.clone());
		}
		return out;
	}

	private static boolean sameWorld(Location a, Location b) {
		return a.getWorld() == b.getWorld();
	}

	/* Plain arithmetic: Location.distance throws on a null world, and the trail must accept one. */
	private static double gapSquared(Location a, Location b) {
		double dx = a.getX() - b.getX();
		double dy = a.getY() - b.getY();
		double dz = a.getZ() - b.getZ();
		return dx * dx + dy * dy + dz * dz;
	}

	private static double gap(Location a, Location b) {
		return Math.sqrt(gapSquared(a, b));
	}

}
