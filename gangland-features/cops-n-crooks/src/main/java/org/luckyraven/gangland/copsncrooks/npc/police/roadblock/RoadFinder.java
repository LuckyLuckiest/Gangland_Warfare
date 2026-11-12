package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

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
		throw new UnsupportedOperationException("TDD stub");
	}
}
