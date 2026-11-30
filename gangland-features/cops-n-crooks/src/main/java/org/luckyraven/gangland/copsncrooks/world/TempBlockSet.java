package org.luckyraven.gangland.copsncrooks.world;

import org.bukkit.Location;

import java.util.List;

/** One {@link TempBlocks#place} call: its id, owner, the blocks it changed and when they are due back. */
public record TempBlockSet(long id, String owner, List<Location> blocks, long restoreAtMillis) {

}
