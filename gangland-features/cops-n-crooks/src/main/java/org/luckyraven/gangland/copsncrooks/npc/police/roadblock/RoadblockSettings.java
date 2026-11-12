package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileLoader;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.util.List;
import java.util.function.Consumer;

/**
 * {@code Roadblock} of {@code copsncrooks/roadblocks.yml} (0.22.0, P-ROAD-1..4): when cops block the road ahead of a
 * fast suspect, with what, how long, and the spike strip that replaces the barrier from {@code spike.minStars()}.
 *
 * @param enabled         {@code Roadblock.Enabled}
 * @param minStars        {@code Roadblock.Min_Stars}
 * @param minSpeed        {@code Roadblock.Min_Speed}: blocks per second; only a faster car triggers one
 * @param distanceAhead   {@code Roadblock.Distance_Ahead}
 * @param width           {@code Roadblock.Width}
 * @param barrierMaterial {@code Roadblock.Barrier_Material}: XMaterial name
 * @param restoreSeconds  {@code Roadblock.Restore_Seconds}
 * @param staffCops       {@code Roadblock.Staff_Cops}
 * @param cooldownSeconds {@code Roadblock.Cooldown_Seconds}
 * @param roadMaterials   {@code Roadblock.Road_Materials}: XMaterial names; empty = any solid block
 * @param spike           {@code Roadblock.Spike}
 * @since 0.22.0
 */
public record RoadblockSettings(boolean enabled, int minStars, double minSpeed, int distanceAhead, int width,
                                String barrierMaterial, int restoreSeconds, int staffCops, int cooldownSeconds,
                                List<String> roadMaterials, Spike spike) {

	/** {@code Roadblock.Spike}: the strip laid from {@code minStars} on. */
	public record Spike(int minStars, int distanceAhead, int width, String material, double speedMultiplier,
	                    int durabilityCost, int restoreSeconds) {
	}

	/** TDD skeleton default (neutral: off, zeros); the green work makes it the shipped roadblocks.yml values. */
	public static final RoadblockSettings DEFAULT = new RoadblockSettings(false, 0, 0.0, 0, 0, "", 0, 0, 0, List.of(),
	                                                                      new Spike(0, 0, 0, "", 0.0, 0, 0));

	public RoadblockSettings {
		roadMaterials = roadMaterials == null ? List.of() : List.copyOf(roadMaterials);
	}

	/** Reads the file root ({@code Roadblock} below it); a null root, or a missing block or key, is the default. */
	public static RoadblockSettings parse(@Nullable NodeReader fileRoot) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Loads {@code copsncrooks/roadblocks.yml}; {@link #get()} is never null. */
	public static final class Loader extends FileLoader<RoadblockSettings> {

		public Loader(JavaPlugin plugin, FileManager fileManager) {
			super(plugin, false, null, fileManager);
		}

		/** The current settings, never null. */
		public RoadblockSettings get() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public void clear() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		protected void loadData(Consumer<RoadblockSettings> consumer, FileManager fileManager) {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		protected FileHandler resolvePrimaryHandler(FileManager fileManager) {
			throw new UnsupportedOperationException("TDD stub");
		}
	}
}
