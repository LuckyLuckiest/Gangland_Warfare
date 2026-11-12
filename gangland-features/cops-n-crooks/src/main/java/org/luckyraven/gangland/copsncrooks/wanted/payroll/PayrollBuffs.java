package org.luckyraven.gangland.copsncrooks.wanted.payroll;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.turf.powerups.EffectType;
import org.luckyraven.gangland.turf.powerups.PowerupRegistry;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToIntFunction;

/**
 * 0.22.0 precinct payroll (SPEC section 9): what the turf buffs {@code DISPATCH_DELAY} and {@code SEARCH_ZONE_SCALE} do
 * to the police for a player standing in a buffed turf. Pure over its lookups so it unit-tests without a server.
 */
public final class PayrollBuffs {

	private static final String TURF_PREFIX = "turf:";
	private static final int    NO_GANG     = -1;

	private final PlaceNames                             places;
	private final ToIntFunction<Player>                  gangOf;
	private final BiPredicate<Integer, Integer>          allied;
	private final ToDoubleBiFunction<Integer, EffectType> buff;
	private final Supplier<PowerupRegistry.PayrollLimits> limits;

	/**
	 * @param places the region lookup; the smallest {@code turf}-tagged region at a location is the turf ({@code id}
	 * 		"turf:N", owner = {@code ownerGangId})
	 * @param gangOf the gang id of a player, {@code -1} when he has none
	 * @param allied whether two gang ids are allied
	 * @param buff the aggregated active magnitude of an effect on a turf (identity 1.0 when none)
	 * @param limits the clamps from {@code turf_powerups.yml}
	 */
	public PayrollBuffs(PlaceNames places, ToIntFunction<Player> gangOf, BiPredicate<Integer, Integer> allied,
	                    ToDoubleBiFunction<Integer, EffectType> buff, Supplier<PowerupRegistry.PayrollLimits> limits) {
		this.places = places;
		this.gangOf = gangOf;
		this.allied = allied;
		this.buff = buff;
		this.limits = limits;
	}

	/** Multiplier on police arrival time for {@code player} at {@code at}: at least 1.0, at most the limit. */
	public double dispatchScale(Player player, Location at) {
		double value = scale(player, at, EffectType.DISPATCH_DELAY);
		return Math.max(1.0, Math.min(value, limits.get().maxDispatchDelay()));
	}

	/** Multiplier on the police search radius for {@code player} at {@code at}: at most 1.0, at least the limit. */
	public double searchScale(Player player, Location at) {
		double value = scale(player, at, EffectType.SEARCH_ZONE_SCALE);
		return Math.min(1.0, Math.max(value, limits.get().minSearchZoneScale()));
	}

	private double scale(Player player, Location at, EffectType type) {
		OptionalInt turfId = friendlyTurf(player, at);
		if (turfId.isEmpty()) {
			return 1.0;
		}
		double value = buff.applyAsDouble(turfId.getAsInt(), type);
		return Double.isFinite(value) ? value : 1.0;
	}

	/** The id of the turf at {@code at} when {@code player} is a member or ally of its owner. */
	private OptionalInt friendlyTurf(Player player, Location at) {
		Optional<PlaceRegion> turf = places.withTag(at, PlaceRegion.TAG_TURF);
		if (turf.isEmpty()) {
			return OptionalInt.empty();
		}
		int owner = turf.get().ownerGangId();
		if (owner == PlaceRegion.NO_OWNER || !friendly(player, owner)) {
			return OptionalInt.empty();
		}
		return turfId(turf.get().id());
	}

	private boolean friendly(Player player, int owner) {
		int gang = gangOf.applyAsInt(player);
		return gang != NO_GANG && (gang == owner || allied.test(gang, owner));
	}

	private static OptionalInt turfId(String id) {
		if (!id.startsWith(TURF_PREFIX)) {
			return OptionalInt.empty();
		}
		try {
			return OptionalInt.of(Integer.parseInt(id.substring(TURF_PREFIX.length())));
		} catch (NumberFormatException exception) {
			return OptionalInt.empty();
		}
	}
}
