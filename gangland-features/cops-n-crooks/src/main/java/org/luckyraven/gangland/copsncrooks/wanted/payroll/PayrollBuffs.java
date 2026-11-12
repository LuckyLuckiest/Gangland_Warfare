package org.luckyraven.gangland.copsncrooks.wanted.payroll;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.turf.powerups.EffectType;
import org.luckyraven.gangland.turf.powerups.PowerupRegistry;

import java.util.function.BiPredicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToIntFunction;

/**
 * 0.22.0 precinct payroll (SPEC section 9): what the turf buffs {@code DISPATCH_DELAY} and {@code SEARCH_ZONE_SCALE} do
 * to the police for a player standing in a buffed turf. Pure over its lookups so it unit-tests without a server.
 */
public final class PayrollBuffs {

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
	}

	/** Multiplier on police arrival time for {@code player} at {@code at}: at least 1.0, at most the limit. */
	public double dispatchScale(Player player, Location at) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Multiplier on the police search radius for {@code player} at {@code at}: at most 1.0, at least the limit. */
	public double searchScale(Player player, Location at) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
