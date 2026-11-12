package org.luckyraven.gangland.copsncrooks.listener.world;

import lombok.RequiredArgsConstructor;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.luckyraven.gangland.copsncrooks.world.TempBlockService;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 lane tempblocks (P-TB-3, P-TB-5): restores rows when their chunk loads, and keeps temporary blocks from
 * dropping loot or being blown up.
 */
@ListenerHandler
@RequiredArgsConstructor
public class TempBlockListener implements Listener {

	private final TempBlockService service;

	@EventHandler
	public void onChunkLoad(ChunkLoadEvent event) {
		World world = event.getWorld();
		if (world == null) {
			return;
		}

		service.onChunkLoad(world.getName(), event.getChunk().getX(), event.getChunk().getZ());
	}

	@EventHandler
	public void onBlockBreak(BlockBreakEvent event) {
		if (service.isTemporary(event.getBlock())) {
			event.setDropItems(false);
			event.setExpToDrop(0);
		}
	}

	@EventHandler
	public void onEntityExplode(EntityExplodeEvent event) {
		event.blockList().removeIf(service::isTemporary);
	}

	@EventHandler
	public void onBlockExplode(BlockExplodeEvent event) {
		event.blockList().removeIf(service::isTemporary);
	}

	@EventHandler(ignoreCancelled = true)
	public void onPistonExtend(BlockPistonExtendEvent event) {
		if (event.getBlocks().stream().anyMatch(service::isTemporary)) {
			event.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onPistonRetract(BlockPistonRetractEvent event) {
		if (event.getBlocks().stream().anyMatch(service::isTemporary)) {
			event.setCancelled(true);
		}
	}
}
