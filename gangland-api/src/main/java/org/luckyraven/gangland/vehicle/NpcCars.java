package org.luckyraven.gangland.vehicle;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Cars a non-player can drive: the gadget module's car body and movement, offered to other modules without a module
 * dependency. Resolve it per call ({@code container.getAllInstances(NpcCars.class)}); none = no NPC cars. Cars made
 * here are never saved, are gone after a restart, and cannot be picked up; players reach them only through the owner
 * rule (a lockpick hotwire for a stranger).
 *
 * @since 3.1
 */
public interface NpcCars {

	/**
	 * A parked car of {@code carId} at {@code at}, facing {@code at.getYaw()}, owned by {@code owner}. Empty when the
	 * car type is unknown or the world is null.
	 *
	 * @param carId the configured car type
	 * @param at    where the car is spawned
	 * @param owner the id the car is spawned for (police cars use one fixed id; a non-null owner refuses a player)
	 * @return the parked car, or empty when the car type is unknown or the world is null
	 */
	Optional<Entity> spawn(String carId, Location at, UUID owner);

	/**
	 * Seats {@code driver} in a parked car made by {@link #spawn} and starts driving; false (the car stays parked) when
	 * it is not such a parked car or the driver is not seated.
	 *
	 * @param car    the car to board
	 * @param driver the living entity that should sit in the car as its driver
	 * @return {@code true} when the driver is seated; {@code false} when it is not, and the car is left parked
	 */
	boolean seat(Entity car, LivingEntity driver);

	/**
	 * Pedal and route for an NPC-driven car until the next call: every tick the car drops the points of {@code path}
	 * it has reached (within 3 blocks) and turns toward the next one at its own turn speed; it accelerates while
	 * {@code forward} and a point is left within 90 degrees, coasts through a sharper turn, and brakes to a stop when
	 * no point is left or {@code forward} is false (it never reverses). Braking starts early, so the car stops at least 1.5 blocks short of the last point. A bend
	 * sharper than the gadget module's corner angle slows the car to its corner speed until it is through (the
	 * Gadgets.Car.Npc_Corner_Speed and Gadgets.Car.Npc_Corner_Angle settings of gadget_settings.yml). {@code path} must not be null
	 * ({@code List.of()} = stop): null throws NullPointerException. No-op unless an NPC drives {@code car}.
	 *
	 * @param car     the car to steer
	 * @param forward {@code true} to pedal along the path, {@code false} to brake
	 * @param path    the points to drive through, in order
	 * @throws NullPointerException when {@code path} is {@code null}
	 */
	void steer(Entity car, boolean forward, List<Location> path);

	/**
	 * Ends an NPC drive: the driver is ejected, the car stays where it is, parked. No-op unless an NPC drives
	 * {@code car}.
	 *
	 * @param car the car to park
	 */
	void park(Entity car);

	/**
	 * Removes a car made by {@link #spawn}, driven by an NPC or parked. No-op for any other car, and while a player
	 * sits in it. A dead or invalid passenger does not count as sitting in it. {@link #factsOf} is empty once the car is
	 * gone; while it still answers, the car was not removed.
	 *
	 * @param car the car to remove
	 */
	void remove(Entity car);

	/**
	 * What a gadget car is, driven or parked, whoever owns it. Empty for any other entity.
	 *
	 * @param entity the entity to look up, for example a player's vehicle
	 * @return the car's facts, or empty when {@code entity} is not a gadget car
	 * @since 3.2
	 */
	Optional<CarFacts> factsOf(Entity entity);

	/**
	 * Puts the player who drives a gadget car out of it, whether he wants to leave or not (the police, before they cuff
	 * him). The car stays where it is, parked as when he leaves it himself, with its fuel, durability and tyres; the
	 * {@code CarExitEvent} is called. He stands beside the car when this returns and is not moved again afterwards, so
	 * the caller can teleport him at once. When another plugin refuses the exit the answer is {@code false}: he is still
	 * seated, but the car is parked and does not drive.
	 *
	 * @param driver the player to put out
	 * @return {@code true} when he drove a gadget car and is out of it; {@code false} when he drives none, or is still
	 * seated
	 * @since 3.2
	 */
	boolean putOut(Player driver);
}
