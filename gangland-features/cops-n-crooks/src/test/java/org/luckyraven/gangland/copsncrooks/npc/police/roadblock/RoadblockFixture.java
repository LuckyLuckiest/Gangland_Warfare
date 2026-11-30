package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Lane roadblocks test support: a {@link RoadblockService} over mocks. The suspect drives +x on a straight 7-wide
 * GRAY_CONCRETE road (surface y 64, car y 65), a barrier lands in column x 140 (z -2..2), a spike strip in column x 130.
 * Staff stand one block behind the line ends: (141, 65, -2) and (141, 65, 2). {@link TempBlocks#place} answers a set
 * due {@code restoreAfterMillis} after the fixture clock; {@code spawnAtLocation} answers a stateful cop mock.
 * Install in {@code @BeforeEach}, {@link #close()} in {@code @AfterEach}.
 */
final class RoadblockFixture implements AutoCloseable {

	/** The shipped roadblocks.yml values (D-22-51, D-22-53), independent of {@code RoadblockSettings.DEFAULT}. */
	static final RoadblockSettings SHIPPED = new RoadblockSettings(true, 3, 6.0, 40, 160, 8, 5, "SPRUCE_FENCE", 60, 2, 45,
	                                                               List.of("BLACK_CONCRETE", "GRAY_CONCRETE", "STONE",
	                                                                       "ANDESITE", "POLISHED_ANDESITE", "COBBLESTONE",
	                                                                       "STONE_BRICKS", "GRAVEL", "DIRT_PATH"),
	                                                               new RoadblockSettings.Spike(4, 30, 160, 8, 5, "TRIPWIRE", 0.5,
	                                                                                           50, 60));

	final PatrolFixture patrol = new PatrolFixture();
	final World         world  = patrol.world;

	final TempBlocks      tempBlocks = mock(TempBlocks.class);
	final CopSpawnManager spawner    = mock(CopSpawnManager.class);
	final NpcMarkManager  marks      = mock(NpcMarkManager.class);
	final JavaPlugin      plugin     = mock(JavaPlugin.class);
	final BukkitTask      task       = mock(BukkitTask.class);

	/** What the tests change: settings, the suspect's stars, the terrain, whether placing / spawning fails. */
	RoadblockSettings settings = SHIPPED;
	int               stars    = 3;
	RoadTerrain       terrain  = RoadTerrain.straight("GRAY_CONCRETE");
	boolean           placeFails;
	boolean           spawnFails;
	/** Material names the block-data factory cannot make (it answers null, like an unknown XMaterial name). */
	final java.util.Set<String> unknownMaterials = new java.util.HashSet<>();

	final Map<String, BlockData> data       = new HashMap<>();
	final List<TempBlockSet>     sets       = new ArrayList<>();
	final List<CopNpc>           spawned    = new ArrayList<>();
	final List<Location>         spawnedAt  = new ArrayList<>();
	final RoadblockService       service;

	RoadblockFixture() {
		when(tempBlocks.place(anyString(), anyMap(), anyLong())).thenAnswer(inv -> {
			if (placeFails) return null;

			Map<Location, BlockData> changes = inv.getArgument(1);
			TempBlockSet set = new TempBlockSet(sets.size() + 1L, inv.getArgument(0), new ArrayList<>(changes.keySet()),
			                                    patrol.clock[0] + (long) inv.getArgument(2));
			sets.add(set);
			return set;
		});
		when(tempBlocks.isTemporary(any())).thenReturn(true);
		when(spawner.getTierForWantedLevel(anyInt())).thenAnswer(inv -> inv.getArgument(0));
		when(spawner.spawnAtLocation(any(), anyInt(), anyBoolean())).thenAnswer(inv -> {
			if (spawnFails) return null;

			Location spot = inv.getArgument(0);
			CopNpc   cop  = patrol.cop(CopState.IDLE, spot.getX(), spot.getZ(), spot);
			spawned.add(cop);
			spawnedAt.add(spot);
			return cop;
		});
		when(patrol.bukkit.scheduler().runTaskTimer(any(Plugin.class), any(Runnable.class), eq(20L), eq(20L)))
				.thenReturn(task);

		service = new RoadblockService(plugin, () -> settings, tempBlocks, spawner, marks, player -> stars,
		                               name -> unknownMaterials.contains(name) ? null
		                                                                       : data.computeIfAbsent(name, key -> mock(BlockData.class)),
		                               w -> terrain,
		                               () -> patrol.clock[0]);
	}

	/** An online suspect (his own location is irrelevant: the moves carry the positions). */
	Player suspect() {
		return patrol.player(100.5, 0.5);
	}

	/** A location of the car at (x, y 65, z). */
	Location at(double x, double z) {
		return new Location(world, x, 65.0, z);
	}

	/** One move of the suspect along +x at 8 blocks per second, heading at the barrier column x 140. */
	RoadblockService.Decision drive(Player suspect) {
		return service.decide(suspect, at(99.5, 0.5), at(100.5, 0.5), 8.0);
	}

	/** The block cell of a location. */
	static String cell(Location location) {
		return location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
	}

	/** The column of cells (x, 65, zFrom..zTo) as location block strings. */
	static List<String> column(int x, int zFrom, int zTo) {
		List<String> cells = new ArrayList<>();
		for (int z = zFrom; z <= zTo; z++) {
			cells.add(x + ",65," + z);
		}
		return cells;
	}

	/** Moves the shared clock on. */
	void advance(long millis) {
		patrol.clock[0] += millis;
	}

	@Override
	public void close() {
		patrol.close();
	}
}
