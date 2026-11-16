package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import lombok.CustomLog;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.FileHandlerReader;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * {@code Gang_Heat} of {@code copsncrooks/gang_heat.yml}: turf heat and police raids.
 *
 * @param enabled             {@code false} switches heat and raids off.
 * @param perHeat             turf heat added per point of a crime's heat weight.
 * @param raidAt              turf heat that triggers a raid.
 * @param coolPerMinute       turf heat lost per minute.
 * @param warnShare           share of {@code raidAt} at which the gang is warned once.
 * @param raidStars           stars a gang member inside the raided turf gets.
 * @param raidDurationSeconds how long an active raid lasts.
 * @param pendingMinutes      how long a raid waits for a member to be on the turf.
 * @param incomeLossMinutes   how long a lost raid stops the turf's income.
 * @since 0.22.0
 */
public record GangHeatSettings(boolean enabled, double perHeat, int raidAt, int coolPerMinute, double warnShare,
                               int raidStars, int raidDurationSeconds, int pendingMinutes, int incomeLossMinutes) {

	/** The shipped {@code Gang_Heat} values. */
	public static final GangHeatSettings DEFAULT = new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 60);

	/** Reads the file root's {@code Gang_Heat} block; a null root, block or key is its default. */
	public static GangHeatSettings parse(@Nullable NodeReader fileRoot) {
		if (fileRoot == null) {
			return DEFAULT;
		}
		NodeReader block = fileRoot.get("Gang_Heat").asMapping().reader();
		if (block == null) {
			return DEFAULT;
		}
		NodeReader raid = block.get("Raid").asMapping().reader();
		return new GangHeatSettings(block.get("Enabled").asBool().orDefault(DEFAULT.enabled()),
		                            Math.max(0, block.get("Per_Heat").asDouble().orDefault(DEFAULT.perHeat())),
		                            Math.max(1, block.get("Raid_At").asInt().orDefault(DEFAULT.raidAt())),
		                            Math.max(0, block.get("Cool_Per_Minute").asInt().orDefault(DEFAULT.coolPerMinute())),
		                            Math.min(1, Math.max(0,
		                                                 block.get("Warn_Share").asDouble().orDefault(DEFAULT.warnShare()))),
		                            Math.max(1, raidInt(raid, "Stars", DEFAULT.raidStars())),
		                            Math.max(0, raidInt(raid, "Duration_Seconds", DEFAULT.raidDurationSeconds())),
		                            Math.max(0, raidInt(raid, "Pending_Minutes", DEFAULT.pendingMinutes())),
		                            Math.max(0, raidInt(raid, "Income_Loss_Minutes", DEFAULT.incomeLossMinutes())));
	}

	private static int raidInt(@Nullable NodeReader raid, String key, int fallback) {
		return raid == null ? fallback : raid.get(key).asInt().orDefault(fallback);
	}

	/** The live settings: loaded from {@code gang_heat.yml} (or fixed for a test), read per use so a reload is seen. */
	@CustomLog
	public static final class Source implements Supplier<GangHeatSettings>, BeanLifecycle {

		private static final String FILE_NAME = "gang_heat";

		@Nullable
		private final FileManager fileManager;

		private volatile GangHeatSettings value = DEFAULT;

		public Source(FileManager fileManager) {
			this.fileManager = fileManager;
			reload();
		}

		/** A fixed value, for tests. */
		public Source(GangHeatSettings fixed) {
			this.fileManager = null;
			this.value = fixed;
		}

		@Override
		public GangHeatSettings get() {
			return value;
		}

		/** Re-reads {@code gang_heat.yml}; a missing file is {@link #DEFAULT}. */
		public void reload() {
			if (fileManager == null) {
				return;
			}
			value = read(fileManager);
		}

		@Override
		public void onInitialize(boolean reload) {
			reload();
		}

		private static GangHeatSettings read(FileManager fileManager) {
			try {
				fileManager.checkFileLoaded(FILE_NAME);
				FileHandler handler = Objects.requireNonNull(fileManager.getFile(FILE_NAME));
				return parse(FileHandlerReader.read(handler, new ConfigReport()));
			} catch (IOException | RuntimeException exception) {
				log.warn("gang_heat.yml could not be read, using the defaults: " + exception.getMessage());
				return DEFAULT;
			}
		}
	}
}
