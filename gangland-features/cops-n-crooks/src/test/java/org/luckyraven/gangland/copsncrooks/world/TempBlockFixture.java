package org.luckyraven.gangland.copsncrooks.world;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Lane tempblocks test support: a mock world "world" whose blocks start as {@value #ORIGINAL}, a stand-in for
 * {@code Bukkit.createBlockData(String)} / {@code Bukkit.getWorld(String)}, a controllable clock and an in-memory
 * repository that keeps the order of every repository call and every world write in one shared event log.
 */
final class TempBlockFixture implements AutoCloseable {

	static final String ORIGINAL = "minecraft:stone";
	static final String WORLD    = "world";

	final BukkitStatics bukkit = BukkitStatics.install();
	final World         world  = mock(World.class);
	final AtomicLong    clock  = new AtomicLong(1_000_000L);

	/** Ordered events: {@code save:<id>}, {@code delete:<id>}, {@code set:<x>,<y>,<z>:<data string>}. */
	final List<String> events = new ArrayList<>();

	final MemoryRepository repository = new MemoryRepository();

	private final Map<String, Block>     blocks     = new HashMap<>();
	private final Map<String, String>    current    = new HashMap<>();
	private final Map<String, BlockData> dataByText = new HashMap<>();
	private final Set<String>            unloaded   = new HashSet<>();
	private final Set<String>            failing    = new HashSet<>();

	TempBlockFixture() {
		when(world.getName()).thenReturn(WORLD);
		when(world.isChunkLoaded(anyInt(), anyInt())).thenAnswer(
				invocation -> !unloaded.contains(invocation.getArgument(0) + "," + invocation.getArgument(1)));
		when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(
				invocation -> block(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));
		when(world.getBlockAt(org.mockito.ArgumentMatchers.any(Location.class))).thenAnswer(invocation -> {
			Location location = invocation.getArgument(0);
			return block(location.getBlockX(), location.getBlockY(), location.getBlockZ());
		});

		bukkit.statics().when(() -> Bukkit.getWorld(eq(WORLD))).thenReturn(world);
		bukkit.statics().when(() -> Bukkit.createBlockData(anyString()))
		      .thenAnswer(invocation -> data(invocation.getArgument(0)));
	}

	/** One shared mock {@link BlockData} per block data string. */
	BlockData data(String text) {
		if (text.startsWith("corrupt")) {
			throw new IllegalArgumentException("Could not parse data: " + text);
		}
		return dataByText.computeIfAbsent(text, key -> {
			BlockData data = mock(BlockData.class);
			when(data.getAsString()).thenReturn(key);
			return data;
		});
	}

	Location loc(int x, int y, int z) {
		return new Location(world, x, y, z);
	}

	/** Gives the block at that position another current data string (an original other than stone). */
	void setCurrent(int x, int y, int z, String text) {
		block(x, y, z);
		current.put(key(x, y, z), text);
	}

	String currentOf(int x, int y, int z) {
		block(x, y, z);
		return current.get(key(x, y, z));
	}

	/** Every following {@code setBlockData} on that block throws. */
	void failWrites(int x, int y, int z) {
		failing.add(key(x, y, z));
	}

	/** Writes to that block work again. */
	void healWrites(int x, int y, int z) {
		failing.remove(key(x, y, z));
	}

	void unloadChunk(int chunkX, int chunkZ) {
		unloaded.add(chunkX + "," + chunkZ);
	}

	void loadChunk(int chunkX, int chunkZ) {
		unloaded.remove(chunkX + "," + chunkZ);
	}

	List<String> writes() {
		return events.stream().filter(event -> event.startsWith("set:")).toList();
	}

	long writesOf(String text) {
		return events.stream().filter(event -> event.startsWith("set:") && event.endsWith(":" + text)).count();
	}

	Block block(int x, int y, int z) {
		String key = key(x, y, z);
		return blocks.computeIfAbsent(key, ignored -> {
			Block block = mock(Block.class);
			current.put(key, ORIGINAL);
			when(block.getWorld()).thenReturn(world);
			when(block.getX()).thenReturn(x);
			when(block.getY()).thenReturn(y);
			when(block.getZ()).thenReturn(z);
			when(block.getLocation()).thenReturn(new Location(world, x, y, z));
			when(block.getBlockData()).thenAnswer(invocation -> data(current.get(key)));
			doAnswer(invocation -> {
				if (failing.contains(key)) {
					throw new IllegalStateException("boom at " + key);
				}
				BlockData written = invocation.getArgument(0);
				current.put(key, written.getAsString());
				events.add("set:" + x + "," + y + "," + z + ":" + written.getAsString());
				return null;
			}).when(block).setBlockData(org.mockito.ArgumentMatchers.any(BlockData.class), eq(false));
			return block;
		});
	}

	private static String key(int x, int y, int z) {
		return x + "," + y + "," + z;
	}

	@Override
	public void close() {
		bukkit.close();
	}

	/** Upserts by row id; records {@code save:}/{@code delete:} in {@link #events}. */
	final class MemoryRepository implements IRepository<TempBlockRow>, TempBlockStore {

		final Map<Long, TempBlockRow> rows = new LinkedHashMap<>();

		boolean failSave;

		/** C-63: sizes of the one-transaction writes; {@link #singleWrites} counts the per-row save/delete calls. */
		final List<Integer> saveBatches   = new ArrayList<>();
		final List<Integer> deleteBatches = new ArrayList<>();
		int                 singleWrites;
		Supplier<Collection<TempBlockRow>> supplier;

		@Override
		public Collection<TempBlockRow> loadAll() {
			return new ArrayList<>(rows.values());
		}

		@Override
		public void save(TempBlockRow data) {
			singleWrites++;
			if (failSave) {
				throw new IllegalStateException("disk full");
			}
			rows.put(data.id(), data);
			events.add("save:" + data.id());
		}

		@Override
		public void saveAll(Collection<TempBlockRow> collection) {
			collection.forEach(this::save);
		}

		@Override
		public void saveAllFromMemory() {
			if (supplier != null) {
				saveAll(supplier.get());
			}
		}

		@Override
		public void delete(TempBlockRow data) {
			singleWrites++;
			rows.remove(data.id());
			events.add("delete:" + data.id());
		}

		@Override
		public void saveSet(Collection<TempBlockRow> batch) {
			if (failSave) {
				throw new IllegalStateException("disk full");
			}
			for (TempBlockRow row : batch) {
				rows.put(row.id(), row);
				events.add("save:" + row.id());
			}
			saveBatches.add(batch.size());
		}

		@Override
		public void deleteRows(Collection<TempBlockRow> batch) {
			for (TempBlockRow row : batch) {
				rows.remove(row.id());
				events.add("delete:" + row.id());
			}
			deleteBatches.add(batch.size());
		}

		@Override
		public void setDataSupplier(Supplier<Collection<TempBlockRow>> dataSupplier) {
			this.supplier = dataSupplier;
		}

		/** Pre-existing row, as if left by a previous run. */
		void seed(TempBlockRow row) {
			rows.put(row.id(), row);
		}
	}
}
