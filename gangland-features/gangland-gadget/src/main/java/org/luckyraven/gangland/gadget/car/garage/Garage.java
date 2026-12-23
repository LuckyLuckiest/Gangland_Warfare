package org.luckyraven.gangland.gadget.car.garage;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.data.region.RegionShape;

/**
 * A garage: a named box in a world, and the spot of its mechanic when one was placed. Never changed in place, because a
 * row is written off the main thread.
 *
 * @since 0.24.0
 */
public record Garage(int id, String name, String world, RegionShape.Cuboid box, @Nullable Spot mechanic) {

	/** Where the mechanic stands and which way he faces. */
	public record Spot(double x, double y, double z, float yaw) { }

	/** Whether a car's minecart or a player at {@code at} is in this garage. */
	public boolean contains(Location at) {
		return at.getWorld() != null && at.getWorld().getName().equals(world)
		       && box.contains(at.getX(), at.getY(), at.getZ());
	}

	/** The middle of the area at the height of its lower corner; {@code null} while the world is not loaded. */
	public @Nullable Location centre() {
		World loaded = Bukkit.getWorld(world);
		if (loaded == null) return null;
		return new Location(loaded, (box.minX() + box.maxX() + 1) / 2.0, box.minY() + GarageRegistry.BELOW,
		                    (box.minZ() + box.maxZ() + 1) / 2.0);
	}

	/** The mechanic's spot; {@code null} when none was placed or the world is not loaded. */
	public @Nullable Location mechanicLocation() {
		World loaded = mechanic == null ? null : Bukkit.getWorld(world);
		if (loaded == null) return null;
		return new Location(loaded, mechanic.x(), mechanic.y(), mechanic.z(), mechanic.yaw(), 0f);
	}

}
