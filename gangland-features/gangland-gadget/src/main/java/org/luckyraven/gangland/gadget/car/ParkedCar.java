package org.luckyraven.gangland.gadget.car;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.util.AbstractSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Persistent data record for a parked car stored in the database. Contains only serialisable fields — no live entity
 * references. The {@code dbId} is a stable UUID string assigned once at placement time and used as the database primary
 * key across server restarts.
 */
@Getter
public class ParkedCar {

	private final String      dbId;
	private final String      carId;
	private final String      world;
	private final double      x;
	private final double      y;
	private final double      z;
	private final float       yaw;
	@Nullable
	private final UUID        placerUUID;
	@Nullable
	private final ExhaustSide exhaustSide;
	private final int         maxFuel;
	@Setter
	private       int         fuel;
	@Setter
	private       int         durability;
	/**
	 * Flat-tyre speed multiplier persisted with the record (1.0 = fresh tyres).
	 */
	@Setter
	private       double      tyreMultiplier = 1.0;
	/**
	 * The car's own paint over its type's.
	 *
	 * @since 0.24.0
	 */
	@Setter
	private       CarPaint    paint          = CarPaint.NONE;
	@Getter(AccessLevel.NONE)
	private final Set<String> liveHiddenParts = new LinkedHashSet<>();
	/**
	 * The names of the model groups hidden on this car (a shot tyre) and the entries of its damaged tyres
	 * ({@link CarTyres}), in insertion order; the live set, changed on the main thread only. Every change replaces {@link #getHiddenPartsSnapshot()}.
	 *
	 * @since 0.24.0
	 */
	private final Set<String> hiddenParts     = new AbstractSet<>() {
		@Override
		public Iterator<String> iterator() {
			Iterator<String> live = liveHiddenParts.iterator();
			return new Iterator<>() {
				@Override
				public boolean hasNext() {
					return live.hasNext();
				}

				@Override
				public String next() {
					return live.next();
				}

				@Override
				public void remove() {
					live.remove();
					snapshotHiddenParts();
				}
			};
		}

		@Override
		public int size() {
			return liveHiddenParts.size();
		}

		@Override
		public boolean contains(Object name) {
			return liveHiddenParts.contains(name);
		}

		@Override
		public boolean add(String name) {
			boolean added = liveHiddenParts.add(name);
			if (added) snapshotHiddenParts();
			return added;
		}
	};
	/**
	 * The hidden parts sorted, immutable: what the repository's async write reads, so it never iterates the live set.
	 *
	 * @since 0.24.0
	 */
	private volatile List<String> hiddenPartsSnapshot = List.of();

	public ParkedCar(String dbId, String carId, String world, double x, double y, double z, float yaw, int fuel,
	                 int maxFuel, int durability, @Nullable UUID placerUUID, @Nullable ExhaustSide exhaustSide) {
		this.dbId        = dbId;
		this.carId       = carId;
		this.world       = world;
		this.x           = x;
		this.y           = y;
		this.z           = z;
		this.yaw         = yaw;
		this.fuel        = fuel;
		this.maxFuel     = maxFuel;
		this.durability  = durability;
		this.placerUUID  = placerUUID;
		this.exhaustSide = exhaustSide;
	}

	/** Replaces the hidden parts with a copy of {@code parts}. */
	public void setHiddenParts(Collection<String> parts) {
		hiddenParts.clear();
		hiddenParts.addAll(parts);
	}

	private void snapshotHiddenParts() {
		hiddenPartsSnapshot = List.copyOf(new TreeSet<>(liveHiddenParts));
	}
}
