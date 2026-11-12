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
		// one cell per step on the dominant axis, so a diagonal heading still lays Width distinct cells
		double scale = 1.0 / Math.max(Math.abs(headingX), Math.abs(headingZ));

		int centreX = (int) Math.floor(toX + headingX * distance);
		int centreZ = (int) Math.floor(toZ + headingZ * distance);
		int floorY = (int) Math.floor(toY);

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
