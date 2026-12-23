package org.luckyraven.gangland.gadget.car;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Where a player stands after he left a car: a spot his body fits in. */
public final class CarExitSpot {

	/**
	 * From the middle of the car to the middle of a player standing at its door. The car's click boxes never turn, so at a
	 * yaw of 45 a body 2.6 wide reaches 1.86 to the side, and with his eyes in a box every click of his would hit the car.
	 */
	private static final double DOOR = 1.9;

	private CarExitSpot() {
	}

	/**
	 * Scans upward from the minecart position until a 2-block-tall gap is found. Falls back to 1 block above base if
	 * nothing clear is found within 5 blocks.
	 */
	public static Location above(Location base) {
		if (base.getWorld() == null) return base.clone().add(0, 1, 0);

		for (int dy = 0; dy <= 5; dy++) {
			Location candidate = base.clone().add(0, dy, 0);
			if (clear(candidate)) return candidate;
		}

		return base.clone().add(0, 1, 0);
	}

	/**
	 * On the ground beside a car that heads for {@code yaw}: the driver's side (left), else the other side, else
	 * {@link #above}. A side with a wall between the car and the spot is not taken, nor one with lava, fire or deep water.
	 */
	public static Location beside(Location car, float yaw) {
		World world = car.getWorld();
		if (world == null) return above(car);

		double x = Math.cos(Math.toRadians(yaw)) * DOOR;
		double z = Math.sin(Math.toRadians(yaw)) * DOOR;
		for (int side = 1; side >= -1; side -= 2) {
			Location spot = car.clone().add(side * x, 0, side * z);
			if (fits(car.clone().add(side * x / 2, 0, side * z / 2)) && fits(spot)
			    && !world.getBlockAt(spot.clone().add(0, -1, 0)).isPassable()) {
				return spot;
			}
		}
		return above(car);
	}

	/** Two blocks with nothing solid in them. */
	private static boolean clear(Location feet) {
		World world = feet.getWorld();
		return world.getBlockAt(feet).isPassable() && world.getBlockAt(feet.clone().add(0, 1, 0)).isPassable();
	}

	/** Two blocks he can stand in: {@link #clear}, nothing that burns him, and his head out of the water. */
	private static boolean fits(Location feet) {
		World world = feet.getWorld();
		Block head  = world.getBlockAt(feet.clone().add(0, 1, 0));
		return clear(feet) && !burns(world.getBlockAt(feet)) && !burns(head) && !head.isLiquid();
	}

	private static boolean burns(Block block) {
		Material type = block.getType();
		return type == Material.LAVA || type == Material.FIRE || type == Material.SOUL_FIRE;
	}
}
