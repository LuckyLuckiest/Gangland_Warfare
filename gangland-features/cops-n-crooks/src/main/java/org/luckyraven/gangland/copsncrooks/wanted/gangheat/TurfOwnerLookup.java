package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;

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

	private static final String TURF_PREFIX = "turf:";

	private final PlaceNames places;

	public TurfOwnerLookup(PlaceNames places) {
		this.places = places;
	}

	/** The owned turf at {@code at}; empty for a null location or world, no region, or an unowned turf. */
	public Optional<TurfPlace> at(@Nullable Location at) {
		if (at == null || at.getWorld() == null) return Optional.empty();

		// regionsAt is smallest footprint first, so the first owned turf region is the smallest one
		for (PlaceRegion region : places.regionsAt(at)) {
			if (!region.hasTag(PlaceRegion.TAG_TURF) || region.ownerGangId() == PlaceRegion.NO_OWNER) continue;
			if (!region.id().startsWith(TURF_PREFIX)) continue;
			try {
				int turfId = Integer.parseInt(region.id().substring(TURF_PREFIX.length()));
				return Optional.of(new TurfPlace(turfId, region.ownerGangId(), region.name()));
			} catch (NumberFormatException notANumber) {
				// a turf:<non-number> id is not a turf region: keep looking
			}
		}
		return Optional.empty();
	}
}
