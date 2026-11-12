package org.luckyraven.gangland.copsncrooks.world;

/** A block position by world name; the cache key of {@link TempBlockService}. */
public record BlockKey(String world, int x, int y, int z) {

	public int chunkX() {
		return x >> 4;
	}

	public int chunkZ() {
		return z >> 4;
	}
}
