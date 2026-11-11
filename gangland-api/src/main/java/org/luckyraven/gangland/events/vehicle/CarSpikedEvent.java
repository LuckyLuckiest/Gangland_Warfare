package org.luckyraven.gangland.events.vehicle;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * A gadget car drove over a police spike strip (fired by cops-n-crooks, consumed by gangland-gadget). Not
 * cancellable. {@code speedMultiplier} is absolute (never multiplied with an existing value).
 */
public class CarSpikedEvent extends Event {

	private static final HandlerList HANDLERS = new HandlerList();

	private final Player driver;
	private final Entity vehicle;
	private final Location at;
	private final double speedMultiplier;
	private final int durabilityCost;

	public CarSpikedEvent(Player driver, Entity vehicle, Location at, double speedMultiplier, int durabilityCost) {
		super(false);
		this.driver = driver;
		this.vehicle = vehicle;
		this.at = at.clone();
		this.speedMultiplier = speedMultiplier;
		this.durabilityCost = durabilityCost;
	}

	public Player getDriver() {
		return driver;
	}

	public Entity getVehicle() {
		return vehicle;
	}

	public Location getAt() {
		return at.clone();
	}

	public double getSpeedMultiplier() {
		return speedMultiplier;
	}

	public int getDurabilityCost() {
		return durabilityCost;
	}

	public static HandlerList getHandlerList() {
		return HANDLERS;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLERS;
	}

}
