package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.luckyraven.keystone.flight.FlightBody;

import java.util.List;
import java.util.OptionalDouble;
import java.util.UUID;

/**
 * The police chopper's {@link ChopperBody} over a keystone-flight {@link FlightBody} (0.23.0 chopper-bind). Main thread
 * only.
 *
 * @since 0.23.0
 */
public final class FlightChopperBody implements ChopperBody {

	private final FlightBody    body;
	private final List<Integer> partModelData;

	/** @param partModelData the custom model data of each part (0 = none), read back from the built items */
	public FlightChopperBody(FlightBody body, List<Integer> partModelData) {
		this.body          = body;
		this.partModelData = List.copyOf(partModelData);
	}

	@Override
	public UUID id() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public Location location() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public boolean alive() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public boolean grounded() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void crash() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void remove() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public OptionalDouble rayHit(Location origin, Vector dir, double max) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public double yaw() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public double pitch() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public double roll() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public List<Integer> partModelData() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
