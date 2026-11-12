package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.OptionalDouble;
import java.util.UUID;

/**
 * What the {@link ChopperController} needs from a flying police helicopter body: where it is, whether it still exists,
 * how to bring it down and how to remove it, a gun-ray test, and its attitude and part model data for the debug lines.
 * <p>
 * ponytail: one impl (FlightChopperBody) - exists so the controller compiles before keystone-flight; the bind lane
 * wraps a {@code FlightBody} in it. Main thread only.
 *
 * @since 0.23.0
 */
public interface ChopperBody {

	/** Stable id of this body (the shot and damage listeners resolve a hit to it). */
	UUID id();

	/** Where the body is now (a fresh copy); after {@link #alive()} turned false, where it last was (never throws). */
	Location location();

	/** False once the body is gone without a shoot-down (chunk unload, part killed, reload). */
	boolean alive();

	/** True once a crashing body has touched the ground. */
	boolean grounded();

	/** Starts the crash (spinning down); the controller removes the body on {@link #grounded()} or after the crash time. */
	void crash();

	/** Removes every part of the body; idempotent. */
	void remove();

	/** Distance along the ray at which it hits the body, empty when it misses within {@code max}. */
	OptionalDouble rayHit(Location origin, Vector dir, double max);

	/** Heading in degrees. */
	double yaw();

	/** Nose pitch in degrees. */
	double pitch();

	/** Bank in degrees. */
	double roll();

	/** Custom model data of each part (0 = none), for the launch debug line. */
	List<Integer> partModelData();
}
