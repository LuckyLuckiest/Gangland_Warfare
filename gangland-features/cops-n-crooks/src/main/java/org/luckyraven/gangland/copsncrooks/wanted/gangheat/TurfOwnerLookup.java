package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.data.region.PlaceNames;

import java.util.Optional;

/**
 * Which owned turf a location is in, answered from the {@link PlaceNames} regions (no turf import): the smallest region at
 * the location that carries {@code PlaceRegion.TAG_TURF}, has an owner gang and whose id is {@code turf:<number>}.
 *
 * @since 0.22.0
 */
public final class TurfOwnerLookup {

	/** An owned turf: the number of its {@code turf:<id>} region, the owner gang and the display name. */
	public record TurfPlace(int turfId, int ownerGangId, String name) {
	}

	private final PlaceNames places;

	public TurfOwnerLookup(PlaceNames places) {
		this.places = places;
	}

	/** The owned turf at {@code at}; empty for a null location or world, no region, or an unowned turf. */
	public Optional<TurfPlace> at(@Nullable Location at) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
