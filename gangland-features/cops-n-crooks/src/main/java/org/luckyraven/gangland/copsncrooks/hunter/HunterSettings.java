package org.luckyraven.gangland.copsncrooks.hunter;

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
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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
                             int giveUpSeconds, double captureRadius, License license) {

	/**
	 * {@code Hunters.License} (0.22.0, P-LIC-1..6): the player bounty hunter licence.
	 *
	 * @param enabled                 {@code Enabled}: players can buy a licence and take contracts.
	 * @param price                   {@code Price}: the licence price from the wallet.
	 * @param days                    {@code Days}: real days a licence lasts.
	 * @param contractCooldownSeconds {@code Contract_Cooldown_Seconds}: a target can be contracted again after this long.
	 * @param contractMinutes         {@code Contract_Minutes}: a contract ends after this long.
	 * @param compassUpdateSeconds    {@code Compass_Update_Seconds}: how often the compass moves to the last reported spot.
	 * @param captureHoldSeconds      {@code Capture_Hold_Seconds}: how long to hold right-click on the downed target.
	 * @param fineShare               {@code Fine_Share}: share of the target's fine paid on an alive delivery.
	 * @param fineShareCap            {@code Fine_Share_Cap}: the most the fine share may pay.
	 * @param captureWindowSeconds   {@code Capture_Window_Seconds}: seconds a capture window stays open; below 1 is the default.
	 * @since 0.22.0
	 */
	public record License(boolean enabled, double price, int days, int contractCooldownSeconds, int contractMinutes,
	                      int compassUpdateSeconds, int captureHoldSeconds, double fineShare, double fineShareCap,
	                      int captureWindowSeconds) {

		/** The pre-window constructor: the capture window is the default 15 seconds. */
		public License(boolean enabled, double price, int days, int contractCooldownSeconds, int contractMinutes,
		               int compassUpdateSeconds, int captureHoldSeconds, double fineShare, double fineShareCap) {
			this(enabled, price, days, contractCooldownSeconds, contractMinutes, compassUpdateSeconds,
			     captureHoldSeconds, fineShare, fineShareCap, 15);
		}

		/** The shipped {@code Hunters.License} values. */
		public static final License DEFAULT = new License(true, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);

		/** Reads the {@code License} block; a null block, or a missing key, is the default. */
		public static License parse(@Nullable NodeReader block) {
			if (block == null) return DEFAULT;
			return new License(block.get("Enabled").asBool().orDefault(DEFAULT.enabled()),
			                   block.get("Price").asDouble().min(0).orDefault(DEFAULT.price()),
			                   block.get("Days").asInt().min(1).orDefault(DEFAULT.days()),
			                   block.get("Contract_Cooldown_Seconds").asInt().min(0).orDefault(DEFAULT.contractCooldownSeconds()),
			                   block.get("Contract_Minutes").asInt().min(1).orDefault(DEFAULT.contractMinutes()),
			                   block.get("Compass_Update_Seconds").asInt().min(1).orDefault(DEFAULT.compassUpdateSeconds()),
			                   block.get("Capture_Hold_Seconds").asInt().min(0).orDefault(DEFAULT.captureHoldSeconds()),
			                   block.get("Fine_Share").asDouble().min(0).max(1).orDefault(DEFAULT.fineShare()),
			                   block.get("Fine_Share_Cap").asDouble().min(0).orDefault(DEFAULT.fineShareCap()),
			                   block.get("Capture_Window_Seconds").asInt().min(1).orDefault(DEFAULT.captureWindowSeconds()));
		}
	}

	/** The pre-licence constructor: the licence block is the default. */
	public HunterSettings(boolean enabled, String type, List<Tier> tiers, Spawn spawn, int cooldownSeconds,
	                      int giveUpSeconds, double captureRadius) {
		this(enabled, type, tiers, spawn, cooldownSeconds, giveUpSeconds, captureRadius, License.DEFAULT);
	}

	/** One {@code Hunters.Tiers.<n>}: heat of at least {@code bounty} sends {@code size} hunters. */
	public record Tier(int bounty, int size) {
	}

	/** {@code Hunters.Spawn}: the ring, in blocks from the target. */
	public record Spawn(double minDistance, double maxDistance, double phase1MinDistance) {
	}

	/** The shipped {@code hunters.yml} values. */
	public static final HunterSettings DEFAULT = new HunterSettings(true, "bounty_hunter",
	                                                                List.of(new Tier(1000, 2), new Tier(4000, 3),
	                                                                        new Tier(12000, 4)),
	                                                                new Spawn(60.0, 90.0, 70.0), 600, 180, 4.0);

	public HunterSettings {
		tiers = tiers == null ? List.of() : List.copyOf(tiers);
	}

	/** Reads the file root ({@code Hunters} below it); a null root, or a missing block or key, is the default. */
	public static HunterSettings parse(@Nullable NodeReader fileRoot) {
		if (fileRoot == null) return DEFAULT;

		NodeReader block = fileRoot.get("Hunters").asMapping().reader();
		if (block == null) return DEFAULT;

		return new HunterSettings(block.get("Enabled").asBool().orDefault(DEFAULT.enabled()),
		                          block.get("Type").asString().orDefault(DEFAULT.type()),
		                          parseTiers(block.get("Tiers").asMapping().reader()),
		                          parseSpawn(block.get("Spawn").asMapping().reader()),
		                          block.get("Cooldown_Seconds").asInt().min(0).orDefault(DEFAULT.cooldownSeconds()),
		                          block.get("Give_Up_Seconds").asInt().min(0).orDefault(DEFAULT.giveUpSeconds()),
		                          block.get("Capture_Radius").asDouble().min(0).orDefault(DEFAULT.captureRadius()),
		                          License.parse(block.get("License").asMapping().reader()));
	}

	private static List<Tier> parseTiers(@Nullable NodeReader block) {
		if (block == null) return DEFAULT.tiers();

		List<Tier> tiers = new ArrayList<>();
		for (String key : block.keys()) {
			NodeReader tier = block.get(key).asMapping().reader();
			if (tier == null) continue;

			tiers.add(new Tier(tier.get("Bounty").asInt().min(0).orDefault(0),
			                   tier.get("Size").asInt().min(0).orDefault(0)));
		}
		return tiers;
	}

	private static Spawn parseSpawn(@Nullable NodeReader block) {
		if (block == null) return DEFAULT.spawn();

		return new Spawn(block.get("Min_Distance").asDouble().min(0).orDefault(DEFAULT.spawn().minDistance()),
		                 block.get("Max_Distance").asDouble().min(0).orDefault(DEFAULT.spawn().maxDistance()),
		                 block.get("Phase1_Min_Distance").asDouble().min(0)
		                      .orDefault(DEFAULT.spawn().phase1MinDistance()));
	}

	/** The posse size for {@code heat}: the size of the highest tier whose bounty it reaches; 0 below the lowest. */
	public int sizeFor(BigDecimal heat) {
		Tier best = null;
		for (Tier tier : tiers) {
			boolean reached = heat.compareTo(BigDecimal.valueOf(tier.bounty())) >= 0;
			if (reached && (best == null || tier.bounty() > best.bounty())) best = tier;
		}
		return best == null ? 0 : best.size();
	}

	/** Loads {@code copsncrooks/hunters.yml}; {@link #get()} is never null. */
	@CustomLog
	public static final class Loader extends FileLoader<HunterSettings> {

		private static final String FILE_NAME = "hunters";

		private volatile HunterSettings loaded = DEFAULT;

		public Loader(JavaPlugin plugin, FileManager fileManager) {
			super(plugin, false, null, fileManager);
		}

		/** The current settings, never null. */
		public HunterSettings get() {
			return loaded;
		}

		@Override
		public void clear() {
			loaded = DEFAULT;
		}

		@Override
		protected void loadData(Consumer<HunterSettings> consumer, FileManager fileManager) {
			FileHandler handler;
			try {
				fileManager.checkFileLoaded(FILE_NAME);
				handler = Objects.requireNonNull(fileManager.getFile(FILE_NAME));
			} catch (IOException exception) {
				throw new PluginException(exception);
			}

			ConfigReport report = new ConfigReport();
			NodeReader   root   = FileHandlerReader.read(handler, report);
			loaded = HunterSettings.parse(root);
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
