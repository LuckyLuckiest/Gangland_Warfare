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
 * <p>A tyre that was hit and still holds stands among them as an entry of its own, {@code Front_Tyre_Left:1}: the tyre, a
 * colon and the shots it took. The name of a model group holds letters, digits and _ only, so an entry never names one.
 *
 * @param multiplier the speed multiplier, 0 up to below 1 on a flat car; 1 = whole tyres
 * @param hidden the hidden model groups and the entries of damaged tyres, comma-separated; no group on a flat car = every
 * 		tyre is gone (a spike strip); a car that is not flat has entries of damaged tyres only
 *
 * @since 0.24.0
 */
public record CarTyres(double multiplier, String hidden) {

	public static final CarTyres WHOLE = new CarTyres(1.0, "");

	/** The state of a car; with a multiplier that is not 0 up to below 1 only its damaged tyres count. */
	public static CarTyres of(double multiplier, Collection<String> hidden) {
		boolean         flat = multiplier >= 0 && multiplier < 1;
		TreeSet<String> kept = new TreeSet<>(hidden);
		if (!flat) kept.removeIf(part -> !isDamage(part));
		return new CarTyres(flat ? multiplier : 1.0, String.join(",", kept));
	}

	/** From an item's two tags; no multiplier, or one that is not a number, is a car that is not flat. */
	static CarTyres of(@Nullable String multiplier, @Nullable String hidden) {
		double speed = 1.0;
		try {
			if (multiplier != null) speed = Double.parseDouble(multiplier);
		} catch (NumberFormatException exception) {
			// not flat
		}
		return of(speed, hidden == null || hidden.isEmpty() ? List.of() : List.of(hidden.split(",")));
	}

	/** From a car item's tags; {@link #WHOLE} for an item without them. */
	public static CarTyres of(ItemStack item) {
		ItemBuilder tags = new ItemBuilder(item);
		return of(tag(tags, CarKey.CAR_TYRE_MULTIPLIER), tag(tags, CarKey.CAR_HIDDEN_PARTS));
	}

	private static @Nullable String tag(ItemBuilder tags, CarKey key) {
		return tags.hasNBTTag(key.getKey()) ? tags.getStringTagData(key.getKey()) : null;
	}

	/** Whether a model group is a tyre: its name contains {@code Tyre}. */
	static boolean isTyre(String part) {
		return part.contains("Tyre");
	}

	/** Whether this is the entry of a tyre that was hit and holds, not the name of a hidden part. */
	static boolean isDamage(String part) {
		return part.indexOf(':') >= 0;
	}

	/** The shots that tyre took and held, by its entry in {@code parts}; 0 without one. */
	static int hits(Collection<String> parts, String tyre) {
		for (String part : parts) {
			if (!part.startsWith(tyre + ':')) continue;
			try {
				return Integer.parseInt(part.substring(tyre.length() + 1));
			} catch (NumberFormatException exception) {
				return 1;
			}
		}
		return 0;
	}

	/** Replaces that tyre's entry in {@code parts}; 0 hits = it has none. */
	static void setHits(Collection<String> parts, String tyre, int hits) {
		parts.removeIf(part -> part.startsWith(tyre + ':'));
		if (hits > 0) parts.add(tyre + ':' + hits);
	}

	public boolean isFlat() {
		return multiplier < 1;
	}

	/** Whether a garage has no tyre to replace: none is gone and none is damaged. */
	public boolean isWhole() {
		return !isFlat() && hidden.isEmpty();
	}

	/** The names and entries in {@link #hidden()}. */
	public List<String> hiddenParts() {
		return hidden.isEmpty() ? List.of() : List.of(hidden.split(","));
	}
}
