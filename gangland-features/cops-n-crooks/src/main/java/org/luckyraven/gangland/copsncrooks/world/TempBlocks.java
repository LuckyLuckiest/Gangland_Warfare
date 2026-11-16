package org.luckyraven.gangland.copsncrooks.world;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.Map;

/**
 * 0.22.0 lane tempblocks: place block changes that always come back as they were (timer, stop, crash, chunk load).
 * Roadblocks and breakers code against this interface only.
 */
public interface TempBlocks {

	/**
	 * Snapshots every original block, then changes the world. Main thread only.
	 *
	 * @param owner the feature that owns the set (log line and row owner)
	 */
	TempBlockSet place(String owner, Map<Location, BlockData> changes, long restoreAfterMillis);

	/** Restores the set's blocks now and forgets it; a second call is a no-op. */
	void restore(TempBlockSet set);

	/** Whether the block currently holds a temporary change that has not been restored yet. */
	boolean isTemporary(Block block);
}
