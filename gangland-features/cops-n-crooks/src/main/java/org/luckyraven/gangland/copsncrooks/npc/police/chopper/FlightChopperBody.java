package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.luckyraven.keystone.flight.FlightBody;
import org.luckyraven.keystone.flight.FlightInput;
import org.luckyraven.keystone.flight.FlightState;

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

	private static final FlightInput CRASH = new FlightInput(0, 0, -1, 1, 0, 1);

	private final FlightBody    body;
	private final List<Integer> partModelData;

	/** @param partModelData the custom model data of each part (0 = none), read back from the built items */
	public FlightChopperBody(FlightBody body, List<Integer> partModelData) {
		this.body          = body;
		// a model body draws no part items, so it has no part model data
		this.partModelData = body.model().isPresent() ? List.of() : List.copyOf(partModelData);
	}

	@Override
	public UUID id() {
		return body.id();
	}

	@Override
	public Location location() {
		return body.location();
	}

	@Override
	public boolean alive() {
		return body.alive();
	}

	@Override
	public boolean grounded() {
		return (body.state().contacts() & FlightState.CONTACT_DOWN) != 0;
	}

	@Override
	public void crash() {
		body.setPilot((state, profile) -> CRASH);
	}

	@Override
	public void remove() {
		body.remove();
	}

	@Override
	public OptionalDouble rayHit(Location origin, Vector dir, double max) {
		// the box of the flight profile it flies, so of its own type
		OptionalDouble box = body.rayHit(origin, dir, max);
		// a model's zones (the tail boom, the rotor) reach past the flight box: the nearer of the two wins
		OptionalDouble zone = body.model().flatMap(model -> model.rayHit(origin, dir, max))
		                          .map(hit -> OptionalDouble.of(hit.distance())).orElse(OptionalDouble.empty());
		if (box.isEmpty()) {
			return zone;
		}
		return zone.isPresent() && zone.getAsDouble() < box.getAsDouble() ? zone : box;
	}

	@Override
	public double yaw() {
		return body.state().yaw();
	}

	@Override
	public double pitch() {
		return body.state().pitch();
	}

	@Override
	public double roll() {
		return body.state().roll();
	}

	@Override
	public List<Integer> partModelData() {
		return partModelData;
	}
}
