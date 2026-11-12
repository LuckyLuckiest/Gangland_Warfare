package org.luckyraven.gangland.copsncrooks.world;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.keystone.bean.BeanLifecycle;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * 0.22.0 lane tempblocks: the persisted block snapshot engine behind {@link TempBlocks}.
 *
 * <p>Place, restore, isTemporary, tick and the row views, plus the lifecycle: chunk load, startup, shutdown and the
 * 20-tick synchronous restore task.
 */
@CustomLog
public class TempBlockService implements TempBlocks, BeanLifecycle {

	/** At most this many blocks are restored per tick (P-TB-1). */
	public static final int MAX_RESTORES_PER_TICK = 200;

	/** Restore task period in ticks (checked every second). */
	public static final long TASK_PERIOD_TICKS = 20L;

	private final TempBlockStore               store;
	private final LongSupplier                clock;
	private final Map<BlockKey, TempBlockRow> cache  = new ConcurrentHashMap<>();
	private final AtomicLong                  ids    = new AtomicLong(1L);
	/** Row ids whose restore failed this session: the tick skips them so they cannot starve newer rows. */
	private final Set<Long>                   failed = ConcurrentHashMap.newKeySet();

	private JavaPlugin plugin;
	private BukkitTask task;

	public TempBlockService(TempBlockStore store, LongSupplier clock) {
		this.store      = store;
		this.clock      = clock;
	}

	@Override
	public TempBlockSet place(String owner, Map<Location, BlockData> changes, long restoreAfterMillis) {
		long                      setId     = ids.getAndIncrement();
		long                      restoreAt = clock.getAsLong() + restoreAfterMillis;
		Map<BlockKey, TempBlockRow> rows    = new LinkedHashMap<>();
		List<PendingChange>       pending   = new ArrayList<>();

		for (Map.Entry<Location, BlockData> change : changes.entrySet()) {
			Location location = change.getKey();
			World    world    = location.getWorld();
			if (world == null) {
				log.warn("TEMPBLOCK skipping a change without a world (owner={})", owner);
				continue;
			}

			Block block = world.getBlockAt(location.getBlockX(), location.getBlockY(), location.getBlockZ());
			if (block.getState() instanceof TileState) {
				log.debug("TEMPBLOCK skipping tile entity at {} (owner={})", location, owner);
				continue;
			}
			BlockKey key = new BlockKey(world.getName(), block.getX(), block.getY(), block.getZ());
			// overlap: the newest set owns the block, the first original is kept, the later restore time wins
			TempBlockRow held = rows.get(key);
			if (held == null) {
				held = cache.get(key);
			}
			TempBlockRow row = held == null
			                   ? new TempBlockRow(ids.getAndIncrement(), setId, key, block.getBlockData().getAsString(),
			                                      owner, restoreAt)
			                   : new TempBlockRow(held.id(), setId, key, held.originalData(), owner,
			                                      Math.max(held.restoreAtMillis(), restoreAt));
			rows.put(key, row);
			pending.add(new PendingChange(block, change.getValue(), location));
		}

		if (rows.isEmpty()) {
			return new TempBlockSet(setId, owner, List.of(), restoreAt);
		}

		try {
			store.saveSet(rows.values());
		} catch (RuntimeException exception) {
			log.warn("TEMPBLOCK snapshot not saved, block left alone: {}", exception.getMessage());
			return new TempBlockSet(setId, owner, List.of(), restoreAt);
		}
		cache.putAll(rows);

		List<Location> placed = new ArrayList<>();
		for (PendingChange change : pending) {
			try {
				change.block().setBlockData(change.data(), false);
				placed.add(change.location());
			} catch (RuntimeException exception) {
				log.warn("TEMPBLOCK could not change {}: {}", change.location(), exception.getMessage());
			}
		}

		if (!placed.isEmpty()) {
			log.debug("TEMPBLOCK place set={} owner={} n={} restoreIn={}s", setId, owner, placed.size(),
			          restoreAfterMillis / 1000);
		}
		return new TempBlockSet(setId, owner, List.copyOf(placed), restoreAt);
	}

	private record PendingChange(Block block, BlockData data, Location location) {

	}

	@Override
	public void restore(TempBlockSet set) {
		restoreWhere(row -> row.setId() == set.id(), "TIMER", Integer.MAX_VALUE);
	}

	@Override
	public boolean isTemporary(Block block) {
		return cache.containsKey(new BlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
	}

	/** The 20-tick sync task body: restores due rows in id order, at most {@link #MAX_RESTORES_PER_TICK}. */
	public void tick() {
		long now = clock.getAsLong();
		restoreWhere(row -> row.restoreAtMillis() <= now && !failed.contains(row.id()), "TIMER",
		             MAX_RESTORES_PER_TICK);
	}

	/** Restores every row in that chunk (cause CHUNK_LOAD). */
	public void onChunkLoad(String world, int chunkX, int chunkZ) {
		restoreWhere(row -> row.key().world().equals(world) && row.key().chunkX() == chunkX
		                    && row.key().chunkZ() == chunkZ, "CHUNK_LOAD", Integer.MAX_VALUE);
	}

	/** Starts the repeating synchronous restore task; remembered so a reload restarts it. */
	public void startTask(JavaPlugin plugin) {
		this.plugin = plugin;
		stopTask();
		task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, TASK_PERIOD_TICKS, TASK_PERIOD_TICKS);
	}

	private void stopTask() {
		if (task != null) {
			task.cancel();
			task = null;
		}
	}

	/** The live rows: the repository data supplier (autosave and shutdown flush read this). */
	public Collection<TempBlockRow> rows() {
		return cache.values();
	}

	/** Number of block rows currently held. */
	public int pendingBlocks() {
		return cache.size();
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		cache.clear();
		failed.clear();
		for (TempBlockRow row : store.loadAll()) {
			cache.put(row.key(), row);
			ids.updateAndGet(current -> Math.max(current, Math.max(row.id(), row.setId()) + 1));
		}
		restoreWhere(row -> true, firstLoad ? "STARTUP" : "RELOAD", Integer.MAX_VALUE);
		if (plugin != null) {
			startTask(plugin);
		}
	}

	@Override
	public void onShutdown() {
		stopTask();
		restoreWhere(row -> true, "SHUTDOWN", Integer.MAX_VALUE);
	}

	/**
	 * Restores the rows the filter accepts, ordered by set id then row id (the cache is a hash map). Rows whose world
	 * or chunk is not loaded are kept and do not use the cap.
	 */
	private void restoreWhere(Predicate<TempBlockRow> filter, String cause, int cap) {
		List<TempBlockRow> due = new ArrayList<>();
		for (TempBlockRow row : cache.values()) {
			if (filter.test(row)) {
				due.add(row);
			}
		}
		due.sort(Comparator.comparingLong(TempBlockRow::setId).thenComparingLong(TempBlockRow::id));

		Map<Long, int[]>  restoredPerSet = new LinkedHashMap<>();
		Map<Long, String> owners         = new LinkedHashMap<>();
		List<TempBlockRow> restored       = new ArrayList<>();
		int               attempts       = 0;
		for (TempBlockRow row : due) {
			if (attempts >= cap) {
				break;
			}
			World world = Bukkit.getWorld(row.key().world());
			if (world == null || !world.isChunkLoaded(row.key().chunkX(), row.key().chunkZ())) {
				continue;
			}
			attempts++;
			if (restoreRow(world, row)) {
				restored.add(row);
				restoredPerSet.computeIfAbsent(row.setId(), ignored -> new int[1])[0]++;
				owners.put(row.setId(), row.owner());
			}
		}

		if (!restored.isEmpty()) {
			try {
				store.deleteRows(restored);
			} catch (RuntimeException exception) {
				log.warn("TEMPBLOCK restored {} blocks but their rows were not deleted: {}", restored.size(),
				         exception.getMessage());
			}
		}

		restoredPerSet.forEach((setId, count) -> log.debug("TEMPBLOCK restore set={} owner={} n={} cause={}", setId,
		                                                    owners.get(setId), count[0], cause));
	}

	/** Writes the original back, then forgets the cached row (the caller deletes the stored rows in one batch); a failed write keeps the row (P-TB-6). */
	private boolean restoreRow(World world, TempBlockRow row) {
		try {
			BlockKey  key      = row.key();
			BlockData original = Bukkit.createBlockData(row.originalData());
			world.getBlockAt(key.x(), key.y(), key.z()).setBlockData(original, false);
		} catch (RuntimeException exception) {
			log.warn("TEMPBLOCK could not restore {}: {}", row.key(), exception.getMessage());
			failed.add(row.id());
			return false;
		}

		failed.remove(row.id());
		cache.remove(row.key(), row);
		return true;
	}
}
