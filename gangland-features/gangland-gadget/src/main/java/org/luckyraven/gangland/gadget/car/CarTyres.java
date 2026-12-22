package org.luckyraven.gangland.gadget.car;

import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.item.ItemBuilder;

import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/**
 * The tyre state a car takes along on its item: a flat tyre is mended in a garage, not by picking the car up. The hidden
 * parts are sorted text, so the same tyres make the same item.
 *
 * @param multiplier the speed multiplier, 0 up to below 1 on a flat car; 1 = whole tyres
 * @param hidden the hidden model groups, comma-separated; empty on a flat car = every tyre is gone (a spike strip)
 *
 * @since 0.24.0
 */
public record CarTyres(double multiplier, String hidden) {

	public static final CarTyres WHOLE = new CarTyres(1.0, "");

	/** The state of a car; a multiplier that is not 0 up to below 1 is {@link #WHOLE}. */
	public static CarTyres of(double multiplier, Collection<String> hidden) {
		return multiplier >= 0 && multiplier < 1 ? new CarTyres(multiplier, String.join(",", new TreeSet<>(hidden))) : WHOLE;
	}

	/** From an item's two tags; no multiplier, or one that is not a number, is {@link #WHOLE}. */
	static CarTyres of(@Nullable String multiplier, @Nullable String hidden) {
		if (multiplier == null) return WHOLE;
		try {
			return of(Double.parseDouble(multiplier), hidden == null || hidden.isEmpty() ? List.of()
			                                                                            : List.of(hidden.split(",")));
		} catch (NumberFormatException exception) {
			return WHOLE;
		}
	}

	/** From a car item's tags; {@link #WHOLE} for an item without them. */
	public static CarTyres of(ItemStack item) {
		ItemBuilder tags = new ItemBuilder(item);
		if (!tags.hasNBTTag(CarKey.CAR_TYRE_MULTIPLIER.getKey())) return WHOLE;
		return of(tags.getStringTagData(CarKey.CAR_TYRE_MULTIPLIER.getKey()),
		          tags.getStringTagData(CarKey.CAR_HIDDEN_PARTS.getKey()));
	}

	/** Whether a model group is a tyre: its name contains {@code Tyre}. */
	static boolean isTyre(String part) {
		return part.contains("Tyre");
	}

	public boolean isFlat() {
		return multiplier < 1;
	}

	public List<String> hiddenParts() {
		return hidden.isEmpty() ? List.of() : List.of(hidden.split(","));
	}
}
