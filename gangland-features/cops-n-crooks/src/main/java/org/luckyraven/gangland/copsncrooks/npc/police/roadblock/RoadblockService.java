package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * 0.22.0 lane roadblocks (P-ROAD-1..4): decides, places and staffs the barrier or spike strip ahead of a fast-driving
 * suspect, owns the posted staff cops (ungrouped, ticked and despawned here, D-22-68/69) and the spike strips. Main
 * thread only. The task that runs {@link #sweep()} every 20 ticks starts in {@link #onInitialize} and stops in
 * {@link #onClear}/{@link #onShutdown}.
 *
 * @since 0.22.0
 */
@CustomLog
public class RoadblockService implements BeanLifecycle {

	/** What {@link #decide} did. */
	public enum Decision {
		NONE,
		BARRIER,
		SPIKE
	}

	/** One barrier's staff: the suspect they wait for, the cops, and when they go home (the barrier's restore time). */
	public record Posted(UUID suspect, List<CopNpc> cops, long despawnAt) {
	}

	/**
	 * @param plugin      for the sweep task
	 * @param settings    the live {@code roadblocks.yml}
	 * @param tempBlocks  places the barrier and the strip and restores them
	 * @param spawner     {@code watched}, {@code getTierForWantedLevel} and {@code spawnAtLocation} only
	 * @param markManager despawns staff cops ({@code cop.destroy(markManager::removeMark)})
	 * @param stars       the suspect's wanted level
	 * @param blockData   a material name to its block data ({@code Bukkit.createBlockData} live)
	 * @param terrain     the block lookup of a world for {@link RoadFinder}
	 * @param clock       current time in millis
	 */
	public RoadblockService(JavaPlugin plugin, Supplier<RoadblockSettings> settings, TempBlocks tempBlocks,
	                        CopSpawnManager spawner, NpcMarkManager markManager, ToIntFunction<Player> stars,
	                        Function<String, BlockData> blockData, Function<World, RoadFinder.Terrain> terrain,
	                        LongSupplier clock) {
	}

	/**
	 * One car move of {@code player}: places a barrier (stars below {@code Spike.Min_Stars}) or a spike strip ahead of
	 * him when enabled, stars and speed are enough, the cooldown is over, there is road and nobody watches the spot.
	 * A skipped move (watched, no road) does not start the cooldown.
	 *
	 * @return what was placed; {@link Decision#NONE} when nothing
	 */
	public Decision decide(Player player, Location from, Location to, double blocksPerSecond) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Whether {@code vehicle}'s move {@code from -> to} just crossed a live strip (any car's, once per strip). */
	public boolean spikeHit(Entity vehicle, Location from, Location to) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** One 20-tick pass: despawns staff past their time, drops invalid ones, ticks the rest, prunes spent strips. */
	public void sweep() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The suspect's chase ended: despawns his staff ({@code chase_end}); his cooldown runs out on its own. */
	public void endChase(UUID suspect) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The staff cop whose body is {@code entity} (a dying one too), or null: the {@code CopManager.addCopResolver} function. */
	public @Nullable CopNpc staffCopOf(@Nullable Entity entity) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The posted staff sets still registered. */
	public List<Posted> posted() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The spike strips still registered. */
	public int stripCount() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onClear() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onShutdown() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
