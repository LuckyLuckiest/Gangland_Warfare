package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.npc.NpcPost;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * 0.22.0 lane roadblocks (P-ROAD-1..4): decides, places and staffs the barrier or spike strip ahead of a fast-driving
 * suspect (searching further out when a spot is watched or has no road), owns the posted staff cops (ungrouped, ticked
 * and despawned here, D-22-68/69) and the spike strips. Main thread only. The task that runs {@link #sweep()} every 20
 * ticks starts in {@link #onInitialize} and stops in {@link #onClear}/{@link #onShutdown}.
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

	private final JavaPlugin                      plugin;
	private final Supplier<RoadblockSettings>     settings;
	private final TempBlocks                      tempBlocks;
	private final CopSpawnManager                 spawner;
	private final NpcMarkManager                  markManager;
	private final ToIntFunction<Player>           stars;
	private final Function<String, BlockData>     blockData;
	private final Function<World, RoadFinder.Terrain> terrain;
	private final LongSupplier                    clock;

	/** How far a staff cop may wander from his spot (PerimeterController pattern). */
	private static final double LEASH = 3.0;
	private static final long   NONE_LOG_MILLIS = 5_000L;

	private final SpikeStrips      strips   = new SpikeStrips();
	private final Map<UUID, Long>  cooldown = new HashMap<>();
	private final Map<UUID, Long>  lastNone = new HashMap<>();
	private final List<Posted>     posted   = new ArrayList<>();
	/** Suspect names for the despawn log, filled when a barrier is staffed. */
	private final Map<UUID, String> names   = new HashMap<>();
	/** Material names the block-data factory rejected: asked and warned once, not on every move. */
	private final Set<String>      unknownMaterials = new HashSet<>();
	private       BukkitTask       task;
	private       Predicate<UUID>  ceaseFire = id -> false;
	private       BiConsumer<Player, Location> onBarrier = (suspect, spot) -> { };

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
		this.plugin = plugin;
		this.settings = settings;
		this.tempBlocks = tempBlocks;
		this.spawner = spawner;
		this.markManager = markManager;
		this.stars = stars;
		this.blockData = blockData;
		this.terrain = terrain;
		this.clock = clock;
	}

	/** Why a move placed nothing, at most once per 5 s per player so a chase does not flood the log. */
	private Decision none(UUID id, Player player, String reason, int distance) {
		if (log.isDebugEnabled()) {
			long now = clock.getAsLong();
			Long last = lastNone.get(id);
			if (last == null || now - last >= NONE_LOG_MILLIS) {
				lastNone.put(id, now);
				log.debug("ROADBLOCK none {} reason={} d={}", player.getName(), reason, distance);
			}
		}
		return Decision.NONE;
	}

	/**
	 * One car move of {@code player}: places a barrier (stars below {@code Spike.Min_Stars}) or a spike strip ahead of
	 * him when enabled, stars and speed are enough and the cooldown is over. The spot is searched along the road ahead:
	 * from {@code Distance_Ahead} every {@code Search_Step} blocks up to {@code Max_Distance_Ahead}; a candidate with no
	 * road or that somebody watches is skipped and the search goes further out. The set lives {@code Restore_Seconds}
	 * plus the driver's travel time to it (at most 30 s). A move with no usable candidate does not start the cooldown.
	 *
	 * @return what was placed; {@link Decision#NONE} when nothing
	 */
	public Decision decide(Player player, Location from, Location to, double blocksPerSecond) {
		RoadblockSettings s = settings.get();
		World world = to.getWorld();
		UUID id = player.getUniqueId();
		if (!s.enabled() || world == null) {
			return none(id, player, "disabled", 0);
		}

		int level = stars.applyAsInt(player);
		if (level < s.minStars()) {
			return none(id, player, "stars", 0);
		}
		if (blocksPerSecond <= s.minSpeed()) {
			return none(id, player, "speed", 0);
		}
		long now = clock.getAsLong();
		Long until = cooldown.get(id);
		if (until != null && now < until) {
			return none(id, player, "cooldown", 0);
		}

		boolean spike = level >= s.spike().minStars();
		int nearest = spike ? s.spike().distanceAhead() : s.distanceAhead();
		int max = Math.max(nearest, spike ? s.spike().maxDistanceAhead() : s.maxDistanceAhead());
		int step = Math.max(1, spike ? s.spike().searchStep() : s.searchStep());
		int width = spike ? s.spike().width() : s.width();
		String material = spike ? s.spike().material() : s.barrierMaterial();
		long restoreMillis = (spike ? s.spike().restoreSeconds() : s.restoreSeconds()) * 1000L;

		RoadFinder.Terrain t = terrain.apply(world);
		List<RoadFinder.PathPoint> route = RoadFinder.corridor(t, to.getX(), to.getY(), to.getZ(), to.getX() - from.getX(),
		                                                       to.getZ() - from.getZ(), max, s.roadMaterials());
		List<RoadFinder.Cell> cells = List.of();
		RoadFinder.PathPoint at = null;
		Location centre = null;
		int usedDistance = nearest;
		int lastTried = nearest;
		boolean sawWatched = false;
		for (int d = nearest; d <= max && d <= route.size(); d += step) {
			lastTried = d;
			RoadFinder.PathPoint point = route.get(d - 1);
			List<RoadFinder.Cell> line = RoadFinder.lineAt(t, (int) Math.floor(point.x()), (int) Math.floor(point.z()),
			                                               point.headingX(), point.headingZ(), point.floorY(), width,
			                                               s.roadMaterials());
			if (line.isEmpty()) {
				continue;
			}
			RoadFinder.Cell middle = line.get(line.size() / 2);
			Location spot = new Location(world, middle.x() + 0.5, middle.y(), middle.z() + 0.5);
			if (spawner.watched(spot)) {
				sawWatched = true;
				continue;
			}
			cells = line;
			at = point;
			centre = spot;
			usedDistance = d;
			break;
		}
		if (at == null) {
			return none(id, player, sawWatched ? "watched" : "no_line", lastTried);
		}
		RoadFinder.Cell mid = cells.get(cells.size() / 2);
		restoreMillis += Math.min(30_000L, (long) (usedDistance * 1000.0 / blocksPerSecond));

		if (unknownMaterials.contains(material)) {
			return none(id, player, "material", usedDistance);
		}
		BlockData data = blockData.apply(material);
		if (data == null) {
			unknownMaterials.add(material);
			log.warn("Roadblock material {} is unknown, nothing placed", material);
			return none(id, player, "material", usedDistance);
		}
		Map<Location, BlockData> changes = new LinkedHashMap<>();
		for (RoadFinder.Cell cell : cells) {
			changes.put(new Location(world, cell.x(), cell.y(), cell.z()), data);
		}
		TempBlockSet set = tempBlocks.place(spike ? "spike" : "roadblock", changes, restoreMillis);
		if (set == null || set.blocks().isEmpty()) {
			return none(id, player, "empty", usedDistance);
		}
		cooldown.put(id, now + s.cooldownSeconds() * 1000L);

		if (spike) {
			strips.add(set);
			log.debug("SPIKE place {} at={},{},{} distance={}", player.getName(), mid.x(), mid.y(), mid.z(), usedDistance);
			return Decision.SPIKE;
		}
		names.put(id, player.getName());
		int staffed = staff(id, level, at.headingX(), at.headingZ(), world, cells, centre, set, s.staffCops());
		log.debug("ROADBLOCK place {} at={},{},{} width={} staff={} distance={}", player.getName(), mid.x(), mid.y(),
		          mid.z(), cells.size(), staffed, usedDistance);
		onBarrier.accept(player, centre);
		return Decision.BARRIER;
	}

	/**
	 * Spawns the barrier's staff one block behind the line, ends first then inward, only where nobody watches; each
	 * holds a POSTED post at its spot and the set is registered to despawn with the barrier. Staff are ungrouped.
	 *
	 * @return how many cops stand at the barrier
	 */
	private int staff(UUID suspect, int level, double headingX, double headingZ, World world, List<RoadFinder.Cell> cells,
	                  Location centre, TempBlockSet set, int wanted) {
		int bx = (int) Math.round(headingX);
		int bz = (int) Math.round(headingZ);
		int tier = spawner.getTierForWantedLevel(level);

		RoadFinder.Terrain t = terrain.apply(world);
		List<CopNpc> cops = new ArrayList<>();
		int count = Math.min(wanted, cells.size());
		for (int i = 0; i < count; i++) {
			int index = i % 2 == 0 ? i / 2 : cells.size() - 1 - i / 2;
			Location spot = spot(world, cells.get(index), bx, bz);
			int sx = spot.getBlockX();
			int sz = spot.getBlockZ();
			int y = cells.get(index).y();
			if (!t.air(sx, y, sz) || !t.air(sx, y + 1, sz) || !t.solid(sx, y - 1, sz)) {
				continue;
			}
			if (spawner.watched(spot)) {
				continue;
			}
			CopNpc cop = spawner.spawnAtLocation(spot, tier, false);
			if (cop == null) {
				continue;
			}
			cop.transitionTo(CopState.POSTED);
			cop.holdPost(new NpcPost(spot, LEASH, centre));
			cops.add(cop);
		}
		if (!cops.isEmpty()) {
			posted.add(new Posted(suspect, cops, set.restoreAtMillis()));
		}
		return cops.size();
	}

	private static Location spot(World world, RoadFinder.Cell cell, int offsetX, int offsetZ) {
		return new Location(world, cell.x() + offsetX + 0.5, cell.y(), cell.z() + offsetZ + 0.5);
	}

	/** Whether {@code vehicle}'s move {@code from -> to} just crossed a live strip (any car's, once per strip). */
	public boolean spikeHit(Entity vehicle, Location from, Location to) {
		return strips.hit(vehicle.getUniqueId(), from, to, clock.getAsLong(),
		                  loc -> tempBlocks.isTemporary(loc.getBlock()));
	}

	/** One 20-tick pass: despawns staff past their time, drops invalid ones, ticks the rest, prunes spent strips. */
	public void sweep() {
		long now = clock.getAsLong();
		Iterator<Posted> it = posted.iterator();
		while (it.hasNext()) {
			Posted set = it.next();
			if (now >= set.despawnAt()) {
				despawn(set, "restore");
				it.remove();
				continue;
			}
			Player target = Bukkit.getPlayer(set.suspect());
			for (Iterator<CopNpc> cops = set.cops().iterator(); cops.hasNext(); ) {
				CopNpc cop = cops.next();
				if (!cop.isValid()) {
					destroy(cop);
					cops.remove();
					continue;
				}
				LivingEntity body = cop.getEntity();
				boolean live = target != null && target.isOnline() && !target.isDead() && body != null
				               && target.getWorld().equals(body.getWorld()) && !ceaseFire.test(set.suspect());
				cop.tick(live ? target : null);
			}
			if (set.cops().isEmpty()) {
				it.remove();
			}
		}
		strips.prune(now);
		cooldown.values().removeIf(until -> now >= until);
		lastNone.values().removeIf(t -> now - t >= NONE_LOG_MILLIS);
	}

	/** The suspect's chase ended: despawns his staff ({@code chase_end}); his cooldown runs out on its own. */
	public void endChase(UUID suspect) {
		posted.removeIf(set -> {
			if (!set.suspect().equals(suspect)) {
				return false;
			}
			despawn(set, "chase_end");
			return true;
		});
	}

	/** Told of every barrier placed: the suspect and the middle of its line (0.24.0). A spike strip is not announced. */
	public void setOnBarrier(BiConsumer<Player, Location> onBarrier) {
		this.onBarrier = onBarrier;
	}

	/** Wired from the cop group: a suspect whose staff are on cease-fire is not ticked as a live target. */
	public void setCeaseFire(Predicate<UUID> ceaseFire) {
		this.ceaseFire = ceaseFire;
	}

	/** The staff cop whose body is {@code entity} (a dying one too), or null: the {@code CopManager.addCopResolver} function. */
	public @Nullable CopNpc staffCopOf(@Nullable Entity entity) {
		if (entity == null) {
			return null;
		}
		for (Posted set : posted) {
			for (CopNpc cop : set.cops()) {
				LivingEntity body = cop.getEntity();
				if (body != null && (body == entity || body.getUniqueId().equals(entity.getUniqueId()))) {
					return cop;
				}
			}
		}
		return null;
	}

	private void destroy(CopNpc cop) {
		try {
			cop.destroy(entity -> markManager.removeMark(entity));
		} catch (RuntimeException e) {
			log.warn("ROADBLOCK staff cop destroy failed", e);
		}
	}

	private void despawn(Posted set, String reason) {
		for (CopNpc cop : set.cops()) {
			destroy(cop);
		}
		log.debug("ROADBLOCK staff despawn {} n={} reason={}", names.getOrDefault(set.suspect(), set.suspect().toString()),
		          set.cops().size(), reason);
	}

	private void cancelTask() {
		if (task != null) {
			task.cancel();
			task = null;
		}
	}

	private void despawnAll() {
		for (Posted set : posted) {
			despawn(set, "shutdown");
		}
		posted.clear();
		strips.prune(Long.MAX_VALUE);
		cooldown.clear();
		lastNone.clear();
		names.clear();
	}

	/** The throttle map of the "ROADBLOCK none" line (test seam, T-1151). */
	Map<UUID, Long> noneThrottle() {
		return lastNone;
	}

	/** The posted staff sets still registered. */
	public List<Posted> posted() {
		return List.copyOf(posted);
	}

	/** The spike strips still registered. */
	public int stripCount() {
		return strips.size();
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		cancelTask();
		task = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 20L, 20L);
	}

	@Override
	public void onClear() {
		unknownMaterials.clear();
		cancelTask();
		despawnAll();
	}

	@Override
	public void onShutdown() {
		cancelTask();
		despawnAll();
	}
}
