package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.NodeReader;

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

	/** TDD stub: neutral values until the settings chunk fills in the shipped defaults. */
	public static final GangHeatSettings DEFAULT = new GangHeatSettings(false, 0, 0, 0, 0, 0, 0, 0, 0);

	/** Reads the file root's {@code Gang_Heat} block; a null root, block or key is its default. */
	public static GangHeatSettings parse(@Nullable NodeReader fileRoot) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The live settings: loaded from {@code gang_heat.yml} (or fixed for a test), read per use so a reload is seen. */
	public static final class Source implements Supplier<GangHeatSettings>, BeanLifecycle {

		public Source(FileManager fileManager) {
			throw new UnsupportedOperationException("TDD stub");
		}

		/** A fixed value, for tests. */
		public Source(GangHeatSettings fixed) {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public GangHeatSettings get() {
			throw new UnsupportedOperationException("TDD stub");
		}

		/** Re-reads {@code gang_heat.yml}; a missing file is {@link #DEFAULT}. */
		public void reload() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public void onInitialize(boolean reload) {
			throw new UnsupportedOperationException("TDD stub");
		}
	}
}
