package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileLoader;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Consumer;

/**
 * {@code Hunters} of {@code copsncrooks/hunters.yml} (0.22.0, P-HUNT-1..6): when a posse of NPC bounty hunters rides out,
 * how big it is, where it spawns and when it gives up.
 *
 * @param enabled         {@code Hunters.Enabled}.
 * @param type            {@code Hunters.Type}: the {@code npc/civilians.yml} type the posse is made of.
 * @param tiers           {@code Hunters.Tiers}: bounty heat to posse size; the highest tier reached wins.
 * @param spawn           {@code Hunters.Spawn}: the spawn ring around the target.
 * @param cooldownSeconds {@code Hunters.Cooldown_Seconds}: fixed gap after any ending.
 * @param giveUpSeconds   {@code Hunters.Give_Up_Seconds}: silence after which the posse leaves.
 * @param captureRadius   {@code Hunters.Capture_Radius}: a lethal hit with a hunter this close captures instead.
 * @since 0.22.0
 */
public record HunterSettings(boolean enabled, String type, List<Tier> tiers, Spawn spawn, int cooldownSeconds,
                             int giveUpSeconds, double captureRadius) {

	/** One {@code Hunters.Tiers.<n>}: heat of at least {@code bounty} sends {@code size} hunters. */
	public record Tier(int bounty, int size) {
	}

	/** {@code Hunters.Spawn}: the ring, in blocks from the target. */
	public record Spawn(double minDistance, double maxDistance, double phase1MinDistance) {
	}

	/** TDD stub: a neutral value; the shipped values arrive with the green wave. */
	public static final HunterSettings DEFAULT = new HunterSettings(false, "", List.of(), new Spawn(0, 0, 0), 0, 0, 0);

	public HunterSettings {
		tiers = tiers == null ? List.of() : List.copyOf(tiers);
	}

	/** Reads the file root ({@code Hunters} below it); a null root, or a missing block or key, is the default. */
	public static HunterSettings parse(@Nullable NodeReader fileRoot) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The posse size for {@code heat}: the size of the highest tier whose bounty it reaches; 0 below the lowest. */
	public int sizeFor(BigDecimal heat) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Loads {@code copsncrooks/hunters.yml}; {@link #get()} is never null. */
	public static final class Loader extends FileLoader<HunterSettings> {

		public Loader(JavaPlugin plugin, FileManager fileManager) {
			super(plugin, false, null, fileManager);
		}

		/** The current settings, never null. */
		public HunterSettings get() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public void clear() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		protected void loadData(Consumer<HunterSettings> consumer, FileManager fileManager) {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		protected FileHandler resolvePrimaryHandler(FileManager fileManager) {
			throw new UnsupportedOperationException("TDD stub");
		}
	}
}
