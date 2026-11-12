package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import java.util.HashMap;
import java.util.Map;

/**
 * Lane roadblocks test support: a block map for {@link RoadFinder.Terrain}. Every cell not set is air, a set cell is
 * solid. Road materials are XMaterial names like the settings use ({@code GRAY_CONCRETE}).
 */
public final class RoadTerrain implements RoadFinder.Terrain {

	static final String AIR = "AIR";

	private final Map<String, String> blocks = new HashMap<>();

	/** A straight road along +x: x 0..400, 7 wide (z -3..3), surface block at y 64 (the car drives at y 65). */
	public static RoadTerrain straight(String material) {
		return new RoadTerrain().fill(0, 400, 64, -3, 3, material);
	}

	RoadTerrain set(int x, int y, int z, String material) {
		blocks.put(key(x, y, z), material);
		return this;
	}

	RoadTerrain fill(int x0, int x1, int y, int z0, int z1, String material) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				set(x, y, z, material);
			}
		}
		return this;
	}

	@Override
	public String material(int x, int y, int z) {
		return blocks.getOrDefault(key(x, y, z), AIR);
	}

	@Override
	public boolean solid(int x, int y, int z) {
		return !AIR.equals(material(x, y, z));
	}

	@Override
	public boolean air(int x, int y, int z) {
		return AIR.equals(material(x, y, z));
	}

	private static String key(int x, int y, int z) {
		return x + "," + y + "," + z;
	}
}
