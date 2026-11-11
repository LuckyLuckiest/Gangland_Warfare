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

	public CarSpikedEvent(Player driver, Entity vehicle, Location at, double speedMultiplier, int durabilityCost) {
		super(false);
	}

	public Player getDriver() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public Entity getVehicle() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public Location getAt() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public double getSpeedMultiplier() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public int getDurabilityCost() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public static HandlerList getHandlerList() {
		return HANDLERS;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return HANDLERS;
	}

}
