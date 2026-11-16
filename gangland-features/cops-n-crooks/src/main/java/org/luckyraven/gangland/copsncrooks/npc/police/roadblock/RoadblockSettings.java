package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import lombok.CustomLog;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileLoader;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.FileHandlerReader;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * {@code Roadblock} of {@code copsncrooks/roadblocks.yml} (0.22.0, P-ROAD-1..4): when cops block the road ahead of a
 * fast suspect, with what, how long, and the spike strip that replaces the barrier from {@code spike.minStars()}.
 *
 * @param enabled         {@code Roadblock.Enabled}
 * @param minStars        {@code Roadblock.Min_Stars}
 * @param minSpeed        {@code Roadblock.Min_Speed}: blocks per second; only a faster car triggers one
 * @param distanceAhead    {@code Roadblock.Distance_Ahead}: the nearest distance tried
 * @param maxDistanceAhead {@code Roadblock.Max_Distance_Ahead}: the farthest distance tried; lifted to distanceAhead
 * @param searchStep       {@code Roadblock.Search_Step}: blocks between the distances tried
 * @param width            {@code Roadblock.Width}
 * @param barrierMaterial {@code Roadblock.Barrier_Material}: XMaterial name
 * @param restoreSeconds  {@code Roadblock.Restore_Seconds}
 * @param staffCops       {@code Roadblock.Staff_Cops}
 * @param cooldownSeconds {@code Roadblock.Cooldown_Seconds}
 * @param roadMaterials   {@code Roadblock.Road_Materials}: XMaterial names; empty = any solid block
 * @param spike           {@code Roadblock.Spike}
 * @since 0.22.0
 */
public record RoadblockSettings(boolean enabled, int minStars, double minSpeed, int distanceAhead, int maxDistanceAhead,
                                int searchStep, int width, String barrierMaterial, int restoreSeconds, int staffCops,
                                int cooldownSeconds, List<String> roadMaterials, Spike spike) {

	/** {@code Roadblock.Spike}: the strip laid from {@code minStars} on. */
	public record Spike(int minStars, int distanceAhead, int maxDistanceAhead, int searchStep, int width, String material,
	                    double speedMultiplier, int durabilityCost, int restoreSeconds) {
	}

	/** The shipped {@code roadblocks.yml} values; the in-code default. */
	public static final RoadblockSettings DEFAULT = new RoadblockSettings(true, 3, 6.0, 40, 160, 8, 5, "SPRUCE_FENCE", 60, 2,
	                                                                      45,
	                                                                      List.of("BLACK_CONCRETE", "GRAY_CONCRETE",
	                                                                              "STONE", "ANDESITE",
	                                                                              "POLISHED_ANDESITE", "COBBLESTONE",
	                                                                              "STONE_BRICKS", "GRAVEL", "DIRT_PATH"),
	                                                                      new Spike(4, 30, 160, 8, 5, "TRIPWIRE", 0.5, 50,
	                                                                                60));

	public RoadblockSettings {
		roadMaterials = roadMaterials == null ? List.of() : List.copyOf(roadMaterials.stream()
		                                                                       .filter(Objects::nonNull)
		                                                                       .map(name -> name.trim()
		                                                                                        .toUpperCase(Locale.ROOT))
		                                                                       .filter(name -> !name.isEmpty())
		                                                                       .toList());
	}

	/** Reads the file root ({@code Roadblock} below it); a null root, or a missing block or key, is the default. */
	public static RoadblockSettings parse(@Nullable NodeReader fileRoot) {
		if (fileRoot == null) return DEFAULT;

		NodeReader block = fileRoot.get("Roadblock").asMapping().reader();
		if (block == null) return DEFAULT;

		List<String> roads    = block.get("Road_Materials").asList().ofStrings().orNull();
		int          distance = block.get("Distance_Ahead").asInt().min(1).orDefault(DEFAULT.distanceAhead());
		return new RoadblockSettings(block.get("Enabled").asBool().orDefault(DEFAULT.enabled()),
		                             block.get("Min_Stars").asInt().min(0).orDefault(DEFAULT.minStars()),
		                             block.get("Min_Speed").asDouble().min(0).orDefault(DEFAULT.minSpeed()),
		                             distance,
		                             Math.max(distance, block.get("Max_Distance_Ahead").asInt().min(1)
		                                                     .orDefault(DEFAULT.maxDistanceAhead())),
		                             block.get("Search_Step").asInt().min(1).orDefault(DEFAULT.searchStep()),
		                             block.get("Width").asInt().min(1).orDefault(DEFAULT.width()),
		                             block.get("Barrier_Material").asString().orDefault(DEFAULT.barrierMaterial()),
		                             block.get("Restore_Seconds").asInt().min(1).orDefault(DEFAULT.restoreSeconds()),
		                             block.get("Staff_Cops").asInt().min(0).orDefault(DEFAULT.staffCops()),
		                             block.get("Cooldown_Seconds").asInt().min(0).orDefault(DEFAULT.cooldownSeconds()),
		                             roads == null ? DEFAULT.roadMaterials() : roads,
		                             parseSpike(block.get("Spike").asMapping().reader()));
	}

	private static Spike parseSpike(@Nullable NodeReader block) {
		if (block == null) return DEFAULT.spike();

		int distance = block.get("Distance_Ahead").asInt().min(1).orDefault(DEFAULT.spike().distanceAhead());
		return new Spike(block.get("Min_Stars").asInt().min(0).orDefault(DEFAULT.spike().minStars()),
		                 distance,
		                 Math.max(distance, block.get("Max_Distance_Ahead").asInt().min(1)
		                                         .orDefault(DEFAULT.spike().maxDistanceAhead())),
		                 block.get("Search_Step").asInt().min(1).orDefault(DEFAULT.spike().searchStep()),
		                 block.get("Width").asInt().min(1).orDefault(DEFAULT.spike().width()),
		                 block.get("Material").asString().orDefault(DEFAULT.spike().material()),
		                 block.get("Speed_Multiplier").asDouble().min(0).orDefault(DEFAULT.spike().speedMultiplier()),
		                 block.get("Durability_Cost").asInt().min(0).orDefault(DEFAULT.spike().durabilityCost()),
		                 block.get("Restore_Seconds").asInt().min(1).orDefault(DEFAULT.spike().restoreSeconds()));
	}

	/** Loads {@code copsncrooks/roadblocks.yml}; {@link #get()} is never null. */
	@CustomLog
	public static final class Loader extends FileLoader<RoadblockSettings> {

		private static final String FILE_NAME = "roadblocks";

		private volatile RoadblockSettings loaded = DEFAULT;

		public Loader(JavaPlugin plugin, FileManager fileManager) {
			super(plugin, false, null, fileManager);
		}

		/** The current settings, never null. */
		public RoadblockSettings get() {
			return loaded;
		}

		@Override
		public void clear() {
			loaded = DEFAULT;
		}

		@Override
		protected void loadData(Consumer<RoadblockSettings> consumer, FileManager fileManager) {
			FileHandler handler;
			try {
				fileManager.checkFileLoaded(FILE_NAME);
				handler = Objects.requireNonNull(fileManager.getFile(FILE_NAME));
			} catch (IOException exception) {
				throw new PluginException(exception);
			}

			ConfigReport report = new ConfigReport();
			NodeReader   root   = FileHandlerReader.read(handler, report);
			loaded = RoadblockSettings.parse(root);
			if (!report.isEmpty()) report.log(log);
			if (consumer != null) {
				consumer.accept(loaded);
			}
		}

		@Override
		protected FileHandler resolvePrimaryHandler(FileManager fileManager) {
			return fileManager.getFile(FILE_NAME);
		}
	}
}
