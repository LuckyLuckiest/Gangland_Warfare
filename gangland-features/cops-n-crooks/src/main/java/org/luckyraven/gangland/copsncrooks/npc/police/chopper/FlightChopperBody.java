package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.Location;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.luckyraven.keystone.flight.FlightBody;
import org.luckyraven.keystone.flight.FlightInput;
import org.luckyraven.keystone.flight.FlightProfile;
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

	private static final FlightProfile STOCK = FlightProfile.helicopter();

	private final FlightBody    body;
	private final List<Integer> partModelData;
	private final boolean       wideBox;

	/** @param partModelData the custom model data of each part (0 = none), read back from the built items */
	public FlightChopperBody(FlightBody body, List<Integer> partModelData) {
		this(body, partModelData, false);
	}

	/**
	 * @param wideBox true when the flight box is as wide as the whole model (0.24.0 helicopter types): that box is for
	 *                blocks only, and a shot is tested against the stock helicopter's box instead
	 */
	public FlightChopperBody(FlightBody body, List<Integer> partModelData, boolean wideBox) {
		this.body          = body;
		this.wideBox       = wideBox;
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
		OptionalDouble box = boxHit(origin, dir, max);
		// a model's zones (the tail boom, the rotor) reach past the flight box: the nearer of the two wins
		OptionalDouble zone = body.model().flatMap(model -> model.rayHit(origin, dir, max))
		                          .map(hit -> OptionalDouble.of(hit.distance())).orElse(OptionalDouble.empty());
		if (box.isEmpty()) {
			return zone;
		}
		return zone.isPresent() && zone.getAsDouble() < box.getAsDouble() ? zone : box;
	}

	private OptionalDouble boxHit(Location origin, Vector dir, double max) {
		// the wide box holds the stock one, so a miss (another world and a bad ray included) stays a miss
		OptionalDouble flight = body.rayHit(origin, dir, max);
		if (!wideBox || flight.isEmpty()) {
			return flight;
		}

		Vector      from = origin.toVector();
		BoundingBox box  = BoundingBox.of(body.location(), STOCK.halfWidth(), STOCK.halfHeight(), STOCK.halfWidth());
		if (box.contains(from)) {
			return OptionalDouble.of(0.0);
		}
		RayTraceResult hit = box.rayTrace(from, dir, max);
		return hit == null ? OptionalDouble.empty() : OptionalDouble.of(hit.getHitPosition().distance(from));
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
