package org.luckyraven.gangland.copsncrooks.listener.world;

import lombok.RequiredArgsConstructor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.luckyraven.gangland.copsncrooks.world.TempBlockService;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 lane tempblocks (P-TB-3, P-TB-5): restores rows when their chunk loads, and keeps temporary blocks from
 * dropping loot or being blown up. TDD skeleton: the handlers do nothing yet.
 */
@ListenerHandler
@RequiredArgsConstructor
public class TempBlockListener implements Listener {

	private final TempBlockService service;

	@EventHandler
	public void onChunkLoad(ChunkLoadEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler
	public void onBlockBreak(BlockBreakEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler
	public void onEntityExplode(EntityExplodeEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler
	public void onBlockExplode(BlockExplodeEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
