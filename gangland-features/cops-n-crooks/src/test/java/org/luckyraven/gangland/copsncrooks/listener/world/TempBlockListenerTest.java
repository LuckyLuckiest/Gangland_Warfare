package org.luckyraven.gangland.copsncrooks.listener.world;

import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.world.TempBlockService;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lane tempblocks, P-TB-3 and P-TB-5: {@link TempBlockListener}. */
@DisplayName("TempBlockListener - chunk load restore, no drops, no explosions")
class TempBlockListenerTest {

	private TempBlockService service;
	private TempBlockListener listener;
	private Block             temporary;
	private Block             normal;

	@BeforeEach
	void setUp() {
		service   = mock(TempBlockService.class);
		listener  = new TempBlockListener(service);
		temporary = mock(Block.class);
		normal    = mock(Block.class);
		when(service.isTemporary(temporary)).thenReturn(true);
		when(service.isTemporary(normal)).thenReturn(false);
	}


	@Test
	@DisplayName("breaking a temporary block drops nothing and gives no experience")
	void breakingTempBlockDropsNothing() {
		BlockBreakEvent event = mock(BlockBreakEvent.class);
		when(event.getBlock()).thenReturn(temporary);

		listener.onBlockBreak(event);

		verify(event).setDropItems(false);
		verify(event).setExpToDrop(0);
	}

	@Test
	@DisplayName("breaking a normal block leaves the event untouched")
	void breakingNormalBlockUntouched() {
		BlockBreakEvent event = mock(BlockBreakEvent.class);
		when(event.getBlock()).thenReturn(normal);

		listener.onBlockBreak(event);

		verify(event, never()).setDropItems(false);
		verify(event, never()).setExpToDrop(0);
		verify(event, never()).setCancelled(true);
	}

	@Test
	@DisplayName("an entity explosion loses the temporary blocks from its block list, only those")
	void explosionSkipsTempBlocks() {
		Block        other   = mock(Block.class);
		List<Block>  blocks  = new ArrayList<>(List.of(normal, temporary, other));
		EntityExplodeEvent event = mock(EntityExplodeEvent.class);
		when(event.blockList()).thenReturn(blocks);

		listener.onEntityExplode(event);

		assertEquals(List.of(normal, other), blocks);
	}

	@Test
	@DisplayName("a block explosion (bed, respawn anchor) loses the temporary blocks from its block list too")
	void blockExplosionSkipsTempBlocks() {
		List<Block>       blocks = new ArrayList<>(List.of(temporary, normal));
		BlockExplodeEvent event  = mock(BlockExplodeEvent.class);
		when(event.blockList()).thenReturn(blocks);

		listener.onBlockExplode(event);

		assertEquals(1, blocks.size());
		assertSame(normal, blocks.get(0));
	}

	@Test
	@DisplayName("a chunk load asks the service to restore that world's chunk")
	void chunkLoadRestoresTheChunk() {
		World         world = mock(World.class);
		Chunk         chunk = mock(Chunk.class);
		ChunkLoadEvent event = mock(ChunkLoadEvent.class);
		when(world.getName()).thenReturn("world");
		when(chunk.getX()).thenReturn(3);
		when(chunk.getZ()).thenReturn(-2);
		when(event.getWorld()).thenReturn(world);
		when(event.getChunk()).thenReturn(chunk);

		listener.onChunkLoad(event);

		verify(service).onChunkLoad("world", 3, -2);
	}

	@Test
	@DisplayName("T-1005: a piston extending into a temporary block is cancelled, so it is never pushed out as a real block")
	void pistonExtendIntoTempBlockIsCancelled() {
		BlockPistonExtendEvent event = mock(BlockPistonExtendEvent.class);
		when(event.getBlocks()).thenReturn(List.of(normal, temporary));

		listener.onPistonExtend(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("T-1005: a piston retracting a temporary block is cancelled too (sticky piston pull)")
	void pistonRetractOfTempBlockIsCancelled() {
		BlockPistonRetractEvent event = mock(BlockPistonRetractEvent.class);
		when(event.getBlocks()).thenReturn(List.of(temporary));

		listener.onPistonRetract(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("B1 minor 4: a normal block pushed INTO a temporary cell is cancelled, or the restore overwrites it")
	void pistonExtendPushingIntoTempCellIsCancelled() {
		Block                  pushed = mock(Block.class);
		BlockPistonExtendEvent event  = mock(BlockPistonExtendEvent.class);
		when(event.getBlocks()).thenReturn(List.of(pushed));
		when(event.getDirection()).thenReturn(BlockFace.EAST);
		when(pushed.getRelative(BlockFace.EAST)).thenReturn(temporary);

		listener.onPistonExtend(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("B1 minor 4: a piston head extending into a temporary cell with nothing to push is cancelled too")
	void pistonHeadIntoTempCellIsCancelled() {
		Block                  piston = mock(Block.class);
		BlockPistonExtendEvent event  = mock(BlockPistonExtendEvent.class);
		when(event.getBlocks()).thenReturn(List.of());
		when(event.getBlock()).thenReturn(piston);
		when(event.getDirection()).thenReturn(BlockFace.EAST);
		when(piston.getRelative(BlockFace.EAST)).thenReturn(temporary);

		listener.onPistonExtend(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("T-1005: a piston moving only normal blocks is left alone")
	void pistonMovingNormalBlocksUntouched() {
		BlockPistonExtendEvent  extend  = mock(BlockPistonExtendEvent.class);
		BlockPistonRetractEvent retract = mock(BlockPistonRetractEvent.class);
		when(extend.getBlocks()).thenReturn(List.of(normal));
		when(retract.getBlocks()).thenReturn(List.of(normal));

		listener.onPistonExtend(extend);
		listener.onPistonRetract(retract);

		verify(extend, never()).setCancelled(true);
		verify(retract, never()).setCancelled(true);
	}
}
