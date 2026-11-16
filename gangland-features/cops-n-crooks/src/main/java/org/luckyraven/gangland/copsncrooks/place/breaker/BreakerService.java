package org.luckyraven.gangland.copsncrooks.place.breaker;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.place.AdminRegion;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.gangland.copsncrooks.place.SetupPoint;
import org.luckyraven.gangland.copsncrooks.place.SetupPointRegistry;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 0.22.0 lane breakers (SPEC-0.22.0 section 13): fires a pursuit breaker. The structure (a region tagged
 * {@code breaker}) turns to air through {@link TempBlocks}, cosmetic falling blocks drop, cops near it are stunned,
 * and the shooter's chase report counts it. Main thread only.
 */
@CustomLog
public class BreakerService {

	/** Metadata key on every cosmetic falling block this service spawns; {@code BreakerTriggerListener} cancels their landing. */
	public static final String FALLING_TAG = "gangland_breaker_fall";
	/** Most cosmetic falling blocks of one fire (the changed blocks may be more). */
	public static final int    MAX_VISUALS = 100;

	/** What fired the breaker. */
	public enum Cause {
		ARROW,
		BULLET
	}

	/** Why {@link #fire} did or did not drop the structure. */
	public enum Result {
		FIRED,
		/** {@code Breakers.Enabled} is false. */
		DISABLED,
		/** No breaker region and trigger of that name, or its world is not loaded. */
		UNKNOWN,
		/** The structure from the last fire is still temporary (not rebuilt yet). */
		NOT_REBUILT,
		/** The structure has no non-air block. */
		EMPTY
	}

	/** The result of one {@link #fire}: how many blocks fell and how many cops were stunned. */
	public record Outcome(Result result, int blocks, int stunned) {

	}

	private final JavaPlugin               plugin;
	private final AdminRegionRegistry      regions;
	private final SetupPointRegistry       points;
	private final TempBlocks               tempBlocks;
	private final Supplier<List<CopNpc>>   cops;
	private final BreakerSettings.Source   settings;
	private final ChaseArcs                arcs;
	private final Supplier<BlockData>      air;
	private final Supplier<PotionEffectType> slowness;

	public BreakerService(JavaPlugin plugin, AdminRegionRegistry regions, SetupPointRegistry points,
	                      TempBlocks tempBlocks, Supplier<List<CopNpc>> cops, BreakerSettings.Source settings,
	                      ChaseArcs arcs, Supplier<BlockData> air, Supplier<PotionEffectType> slowness) {
		this.plugin     = plugin;
		this.regions    = regions;
		this.points     = points;
		this.tempBlocks = tempBlocks;
		this.cops       = cops;
		this.settings   = settings;
		this.arcs       = arcs;
		this.air        = air;
		this.slowness   = slowness;
	}

	/** The name of the breaker whose trigger is {@code block}, or {@code null}. */
	public @Nullable String breakerAt(Block block) {
		String world = block.getWorld().getName();

		for (SetupPoint point : points.ofKind(SetupPoint.BREAKER_TRIGGER)) {
			if (point.getWorld().equals(world) && (int) Math.floor(point.getX()) == block.getX() &&
			    (int) Math.floor(point.getY()) == block.getY() && (int) Math.floor(point.getZ()) == block.getZ()) {
				return point.getName();
			}
		}

		return null;
	}

	/**
	 * Fires the breaker {@code name}. {@code by} is the shooter (null when not a player); his chase arc, if any, counts it.
	 */
	public Outcome fire(String name, @Nullable Player by, Cause cause) {
		BreakerSettings config = settings.get();

		if (!config.enabled()) {
			return new Outcome(Result.DISABLED, 0, 0);
		}

		AdminRegion region = null;

		for (AdminRegion candidate : regions.withTag("breaker")) {
			if (candidate.getName().equals(name)) {
				region = candidate;
				break;
			}
		}

		World world = region == null ? null : Bukkit.getWorld(region.getWorld());

		if (region == null || world == null) {
			return new Outcome(Result.UNKNOWN, 0, 0);
		}

		// Stateless re-fire guard: the whole cuboid is scanned, so a restart mid-restore still refuses.
		// ponytail: scans every block of the cuboid, an admin-drawn region is small; index the fired sets if one ever is not
		Map<Location, BlockData> changes = new LinkedHashMap<>();
		List<Block>              solid   = new ArrayList<>();
		BlockData                gone    = air.get();

		for (int x = region.getMinX(); x <= region.getMaxX(); x++) {
			for (int y = region.getMinY(); y <= region.getMaxY(); y++) {
				for (int z = region.getMinZ(); z <= region.getMaxZ(); z++) {
					Block block = world.getBlockAt(x, y, z);

					if (tempBlocks.isTemporary(block)) {
						return new Outcome(Result.NOT_REBUILT, 0, 0);
					}

					if (!block.isEmpty() && changes.size() < config.maxBlocks()) {
						changes.put(block.getLocation(), gone);
						solid.add(block);
					}
				}
			}
		}

		if (changes.isEmpty()) {
			return new Outcome(Result.EMPTY, 0, 0);
		}

		// The original data is read before the place turns the blocks to air.
		List<Block>     shown     = solid.subList(0, Math.min(solid.size(), MAX_VISUALS));
		List<BlockData> originals = new ArrayList<>(shown.size());

		for (Block block : shown) {
			originals.add(block.getBlockData());
		}

		TempBlockSet set = tempBlocks.place("breaker:" + name, changes, config.restoreSeconds() * 1000L);

		if (set == null || set.blocks().isEmpty()) {
			log.warn("BREAKER fire {} placed nothing ({} solid blocks in the structure)", name, changes.size());
			return new Outcome(Result.EMPTY, 0, 0);
		}

		spawnVisuals(world, shown, originals, new HashSet<>(set.blocks()));
		int stunned = stunNearby(world, region, config);

		if (by != null) {
			arcs.breaker(by.getUniqueId());
		}

		log.debug("BREAKER fire {} by={} blocks={} stunned={}", name, by == null ? "none" : by.getName(),
		          set.blocks().size(), stunned);
		return new Outcome(Result.FIRED, set.blocks().size(), stunned);
	}

	/**
	 * The cosmetic falling blocks of one fire (at most {@link #MAX_VISUALS}), only for the blocks {@code placed} really
	 * changed; tagged so their landing is cancelled.
	 */
	private void spawnVisuals(World world, List<Block> shown, List<BlockData> originals, Set<Location> placed) {
		for (int i = 0; i < shown.size() && i < MAX_VISUALS; i++) {
			Location at = shown.get(i).getLocation();

			if (!placed.contains(at)) {
				continue;
			}

			FallingBlock faller = world.spawnFallingBlock(at.clone().add(0.5, 0, 0.5), originals.get(i));

			faller.setDropItem(false);
			faller.setHurtEntities(false);
			// A faller saved at stop or chunk unload must not reload untagged and land.
			faller.setPersistent(false);
			faller.setMetadata(FALLING_TAG, new FixedMetadataValue(plugin, true));
		}
	}

	/** Slows and hurts the live cops within {@code Stun_Radius} of the structure box and returns how many. */
	private int stunNearby(World world, AdminRegion region, BreakerSettings config) {
		PotionEffectType type  = slowness.get();
		int              count = 0;

		for (CopNpc cop : cops.get()) {
			LivingEntity entity = cop.getEntity();

			if (entity == null || !cop.isValid()) {
				continue;
			}

			Location at = entity.getLocation();

			if (at.getWorld() == null || !at.getWorld().getName().equals(world.getName())) {
				continue;
			}

			// Squared distance from the cop to the box [min, max + 1] on each axis; 0 inside.
			double dx = clampGap(at.getX(), region.getMinX(), region.getMaxX() + 1);
			double dy = clampGap(at.getY(), region.getMinY(), region.getMaxY() + 1);
			double dz = clampGap(at.getZ(), region.getMinZ(), region.getMaxZ() + 1);

			if (Math.sqrt(dx * dx + dy * dy + dz * dz) > config.stunRadius()) {
				continue;
			}

			if (type != null) {
				entity.addPotionEffect(new PotionEffect(type, config.slownessSeconds() * 20, config.slownessLevel() - 1));
			}

			if (config.damage() > 0) {
				entity.damage(config.damage());
			}

			count++;
		}

		return count;
	}

	private static double clampGap(double value, double min, double max) {
		return value < min ? min - value : Math.max(value - max, 0);
	}
}
