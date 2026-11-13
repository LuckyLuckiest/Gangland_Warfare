package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 0.22.0 lane roadblocks: where the barrier or spike line goes. Pure over a {@link Terrain} lookup, so it needs no
 * server: from the heading {@code to - from} (xz) it steps {@code distance} blocks ahead of {@code to}, finds the road
 * surface there and lays a line of {@code width} cells across the heading.
 *
 * @since 0.22.0
 */
public final class RoadFinder {

	/** How far above and below the car's y the road surface is searched. */
	private static final int SEARCH_BLOCKS = 2;

	/** The straight run of road ahead that keeps a corridor walk on its heading. */
	private static final int KEEP_AHEAD = 4;

	/** How far a candidate heading is looked down when the walk has to re-pick. */
	private static final int LOOK_AHEAD = 24;

	/** The world as the finder sees it; names are XMaterial names ({@code GRAY_CONCRETE}, {@code AIR}). */
	public interface Terrain {

		/** The material name of the block at the cell. */
		String material(int x, int y, int z);

		/** Whether the block at the cell is solid. */
		boolean solid(int x, int y, int z);

		/** Whether the cell is air (nothing in it, a lamp post or fence is not air). */
		boolean air(int x, int y, int z);
	}

	/** One block cell of the line (y is the cell the barrier block goes in: surface + 1). */
	public record Cell(int x, int y, int z) {
	}

	private RoadFinder() {
	}

	/**
	 * The cells of the line, in order along the perpendicular, or an empty list when there is no road there (a curve, a
	 * zero heading, nothing solid, no road material).
	 *
	 * @param terrain       block lookup
	 * @param fromX         previous x of the car
	 * @param fromZ         previous z of the car
	 * @param toX           current x of the car
	 * @param toY           current y of the car (the surface is searched around it)
	 * @param toZ           current z of the car
	 * @param distance      blocks ahead of {@code to} along the heading
	 * @param width         cells across the road, centred on the heading
	 * @param roadMaterials names that count as road; empty = any solid block
	 */
	public static List<Cell> line(Terrain terrain, double fromX, double fromZ, double toX, double toY, double toZ,
	                              int distance, int width, Collection<String> roadMaterials) {
		double headingX = toX - fromX;
		double headingZ = toZ - fromZ;
		double length = Math.hypot(headingX, headingZ);
		if (length == 0 || width <= 0) {
			return List.of();
		}
		headingX /= length;
		headingZ /= length;
		int centreX = (int) Math.floor(toX + headingX * distance);
		int centreZ = (int) Math.floor(toZ + headingZ * distance);
		return lineAt(terrain, centreX, centreZ, headingX, headingZ, (int) Math.floor(toY), width, roadMaterials);
	}

	/**
	 * The cells of a line of {@code width} cells across a (unit) heading, centred on the given cell.
	 *
	 * @param centreX  x of the cell the line is centred on
	 * @param centreZ  z of the cell the line is centred on
	 * @param headingX unit heading x (the line lies across it)
	 * @param headingZ unit heading z
	 * @param floorY   y the road surface is searched around
	 * @param width    cells across the road
	 */
	public static List<Cell> lineAt(Terrain terrain, int centreX, int centreZ, double headingX, double headingZ, int floorY,
	                                int width, Collection<String> roadMaterials) {
		// one cell per step on the dominant axis, so a diagonal heading still lays Width distinct cells
		double scale = 1.0 / Math.max(Math.abs(headingX), Math.abs(headingZ));

		List<Cell> cells = new ArrayList<>();
		int first = -(width - 1) / 2;
		for (int offset = first; offset < first + width; offset++) {
			int x = centreX + (int) Math.round(-headingZ * offset * scale);
			int z = centreZ + (int) Math.round(headingX * offset * scale);
			Cell cell = surface(terrain, x, z, floorY, roadMaterials);
			if (cell != null) {
				cells.add(cell);
			}
		}
		return cells;
	}

	/** One block of the corridor: where it is, the heading the walk had there (unit) and the road surface's y. */
	public record PathPoint(double x, double z, double headingX, double headingZ, int floorY) {
	}

	/**
	 * Walks the road from the car in the travel direction, one point per block of path length 1..maxDistance. The
	 * heading is kept while the next {@value #KEEP_AHEAD} blocks are all road; otherwise the heading offsets 0, +-15 ..
	 * +-90 degrees are tried and the one with the longest run of road wins (ties: the smaller turn, then the positive
	 * one); a turn only counts when its run is the whole {@value #LOOK_AHEAD} blocks, so a road that merely ends (a
	 * diagonal across it is only as long as it is wide) does not swing the walk sideways. When no turn qualifies the
	 * walk goes straight on along the last heading (the corridor is lost, a straight projection), so a later stretch of
	 * road can still be found. A zero heading gives an empty list.
	 */
	public static List<PathPoint> corridor(Terrain terrain, double toX, double toY, double toZ, double headingX,
	                                       double headingZ, int maxDistance, Collection<String> roadMaterials) {
		double length = Math.hypot(headingX, headingZ);
		if (length == 0 || maxDistance <= 0) {
			return List.of();
		}
		double hx = headingX / length;
		double hz = headingZ / length;
		double x  = toX;
		double z  = toZ;
		int    y  = (int) Math.floor(toY);

		List<PathPoint> points = new ArrayList<>(maxDistance);
		for (int step = 1; step <= maxDistance; step++) {
			if (run(terrain, x, z, hx, hz, y, KEEP_AHEAD, roadMaterials) < KEEP_AHEAD) {
				int    bestRun = -1;
				double bestX   = hx;
				double bestZ   = hz;
				for (int degrees = 0; degrees <= 90; degrees += 15) {
					for (int sign = 1; sign >= -1; sign -= 2) {
						if (degrees == 0 && sign < 0) {
							continue;
						}
						double radians = Math.toRadians(degrees * sign);
						double cos     = Math.cos(radians);
						double sin     = Math.sin(radians);
						double tx      = hx * cos - hz * sin;
						double tz      = hx * sin + hz * cos;
						int    run     = run(terrain, x, z, tx, tz, y, LOOK_AHEAD, roadMaterials);
						// a road that merely ends is only as long on a diagonal as it is wide, so a turn counts only when
						// its run is a whole corridor (LOOK_AHEAD); ties keep the smaller turn, then the positive one
						if (degrees > 0 && run < LOOK_AHEAD) {
							continue;
						}
						if (run > bestRun) {
							bestRun = run;
							bestX     = tx;
							bestZ     = tz;
						}
					}
				}
				// ponytail: no road one block ahead at any offset = corridor lost, the heading stays (straight projection)
				hx = bestX;
				hz = bestZ;
			}
			x += hx;
			z += hz;
			Cell cell = surface(terrain, (int) Math.floor(x), (int) Math.floor(z), y, roadMaterials);
			if (cell != null) {
				y = cell.y() - 1;
			}
			points.add(new PathPoint(x, z, hx, hz, y));
		}
		return points;
	}

	/** How many consecutive blocks ahead (1..cap) along the heading are road, following the surface's y. */
	private static int run(Terrain terrain, double x, double z, double hx, double hz, int floorY, int cap,
	                       Collection<String> roadMaterials) {
		int y = floorY;
		for (int k = 1; k <= cap; k++) {
			Cell cell = surface(terrain, (int) Math.floor(x + hx * k), (int) Math.floor(z + hz * k), y, roadMaterials);
			if (cell == null) {
				return k - 1;
			}
			y = cell.y() - 1;
		}
		return cap;
	}

	/**
	 * The barrier cell over the first road block found top-down in the search window, or null when there is no road
	 * there or the cell above the road is not air.
	 */
	private static Cell surface(Terrain terrain, int x, int z, int floorY, Collection<String> roadMaterials) {
		for (int y = floorY + SEARCH_BLOCKS; y >= floorY - SEARCH_BLOCKS; y--) {
			if (road(terrain, x, y, z, roadMaterials)) {
				return terrain.air(x, y + 1, z) ? new Cell(x, y + 1, z) : null;
			}
		}
		return null;
	}

	private static boolean road(Terrain terrain, int x, int y, int z, Collection<String> roadMaterials) {
		if (!terrain.solid(x, y, z)) {
			return false;
		}
		String material = terrain.material(x, y, z);
		return material != null && (roadMaterials.isEmpty() || roadMaterials.contains(material));
	}
}
