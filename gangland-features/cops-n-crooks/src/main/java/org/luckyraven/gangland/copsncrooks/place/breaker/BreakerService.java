package org.luckyraven.gangland.copsncrooks.place.breaker;

import lombok.CustomLog;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.gangland.copsncrooks.place.SetupPointRegistry;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;

import java.util.List;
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

	public BreakerService(JavaPlugin plugin, AdminRegionRegistry regions, SetupPointRegistry points,
	                      TempBlocks tempBlocks, Supplier<List<CopNpc>> cops, BreakerSettings.Source settings,
	                      ChaseArcs arcs, Supplier<BlockData> air, Supplier<PotionEffectType> slowness) {
		// TDD stub: the lane's service chunks keep the collaborators.
	}

	/** The name of the breaker whose trigger is {@code block}, or {@code null}. */
	public @Nullable String breakerAt(Block block) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * Fires the breaker {@code name}. {@code by} is the shooter (null when not a player); his chase arc, if any, counts it.
	 */
	public Outcome fire(String name, @Nullable Player by, Cause cause) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
