package org.luckyraven.gangland.gadget.car;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.item.ItemBuilder;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * One car's own paint and color name, over its type's {@code Paint} and {@code Color_Name}. Immutable, so every place
 * that carries a car's state copies the reference and the async row write reads it as it is. The paint stays the text
 * that is stored ({@code Body=BLUE_CONCRETE,Doors=WHITE_CONCRETE}): an entry this server cannot use is skipped when the
 * car is painted, never dropped.
 *
 * @param slots the stored text; empty = the factory paint
 * @param colorName the word for the color; null = the type's own
 *
 * @since 0.24.0
 */
public record CarPaint(String slots, @Nullable String colorName) {

	public static final CarPaint NONE = new CarPaint("", null);

	/** The slot that names the car's color when it is painted. */
	public static final String BODY = "Body";

	/** From the stored text; null or blank paint is {@link #NONE}, a blank name is none. */
	public static CarPaint of(@Nullable String slots, @Nullable String colorName) {
		if (slots == null || slots.isBlank()) return NONE;
		return new CarPaint(slots, colorName == null || colorName.isBlank() ? null : colorName);
	}

	/** From a car item's tags; {@link #NONE} for an item without them. */
	public static CarPaint of(ItemStack item) {
		ItemBuilder tags = new ItemBuilder(item);
		if (!tags.hasNBTTag(CarKey.CAR_PAINT.getKey())) return NONE;
		return of(tags.getStringTagData(CarKey.CAR_PAINT.getKey()),
		          tags.getStringTagData(CarKey.CAR_COLOR_NAME.getKey()));
	}

	/** A material a model part can be painted with, or null (the rule keystone-model has for a part's material). */
	@Nullable
	public static Material material(@Nullable String name) {
		Material material = name == null ? null : Material.matchMaterial(name);
		return material == null || !material.isItem() || material.isLegacy() || material.isAir() ? null : material;
	}

	public boolean isNone() {
		return slots.isEmpty();
	}

	/**
	 * This paint with one slot painted over. The color name is the one of {@link #BODY} when that slot is painted, else
	 * of the first painted slot, so painting any other slot keeps the name.
	 */
	public CarPaint with(String slot, Material material, String name) {
		Map<String, String> painted = entries();
		painted.put(slot, material.name());
		String naming = painted.containsKey(BODY) ? BODY : painted.keySet().iterator().next();
		String text   = painted.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue())
		                        .collect(Collectors.joining(","));
		return new CarPaint(text, slot.equals(naming) ? name : colorName);
	}

	/** The usable entries, material by slot. */
	public Map<String, Material> materials() {
		Map<String, Material> materials = new LinkedHashMap<>();
		entries().forEach((slot, name) -> {
			Material material = material(name);
			if (material != null) materials.put(slot, material);
		});
		return materials;
	}

	private Map<String, String> entries() {
		Map<String, String> entries = new LinkedHashMap<>();
		for (String entry : slots.split(",")) {
			int equals = entry.indexOf('=');
			if (equals > 0) entries.put(entry.substring(0, equals), entry.substring(equals + 1));
		}
		return entries;
	}
}
