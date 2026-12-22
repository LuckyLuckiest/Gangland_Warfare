package org.luckyraven.gangland.gadget.car;

import lombok.Builder;
import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.util.Placeholder;
import org.luckyraven.gangland.item.fuel.FuelKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Builder
@Getter
public class Car {

	// Identity
	private final String       carId;
	private final String       displayName;
	private final Material     itemMaterial;
	private final int          customModelData;
	private final List<String> lore;

	// Vehicle physics
	private final double maxSpeed;
	private final double acceleration;
	private final double deceleration;
	private final double turnSpeed;
	private final double maxHealth;

	// Fuel
	private final boolean fuelEnabled;
	private final String  fuelKey;
	private final int     maxFuel;

	// Repair
	private final int maxDurability;

	/**
	 * The {@code keystone-model} id drawn on the minecart ({@code Model} in cars.yml); null = a plain minecart.
	 *
	 * @since 0.24.0
	 */
	@Nullable
	private final String model;

	/**
	 * The material by paint slot of the model ({@code Paint} in cars.yml); a slot that is absent keeps the model's own.
	 *
	 * @since 0.24.0
	 */
	@Builder.Default
	private final Map<String, Material> paint = Map.of();

	/**
	 * The word for the car's colour ({@code Color_Name} in cars.yml, such as {@code red}); null = none given.
	 *
	 * @since 0.24.0
	 */
	@Nullable
	private final String colorName;

	/**
	 * The speed multiplier a shot tyre leaves ({@code Vehicle.Flat_Tyre_Speed}, 0.05..0.95).
	 *
	 * @since 0.24.0
	 */
	@Builder.Default
	private final double flatTyreSpeed = 0.5;

	/**
	 * The item's lore line for the color ({@code %color%}), injected by {@code CarAddon}; empty = no line.
	 *
	 * @since 0.24.0
	 */
	@Builder.Default
	private final Supplier<String> colorLine = () -> "";

	/**
	 * The lore line of an item whose car has a flat tyre, injected by {@code CarAddon}; empty = no line.
	 *
	 * @since 0.24.0
	 */
	@Builder.Default
	private final Supplier<String> flatTyreLine = () -> "";

	/**
	 * Placeholder resolver injected by {@code CarAddon} via the builder so {@link #buildItem(Player)} can resolve
	 * {@code %gangland_*%} tokens in the display name and lore.
	 */
	@Nullable
	private final Placeholder placeholder;

	/**
	 * Checks whether the given ItemStack is a car item by looking for the car NBT tag.
	 */
	public static boolean isCarItem(@Nullable ItemStack item) {
		if (item == null || item.getType().isAir()) {
			return false;
		}
		return new ItemBuilder(item).hasNBTTag(CarKey.CAR_ID.getKey());
	}

	/**
	 * Extracts the car configuration key from an ItemStack, or {@code null} if it is not a car item.
	 */
	@Nullable
	public static String getCarId(@Nullable ItemStack item) {
		if (!isCarItem(item)) {
			return null;
		}
		return new ItemBuilder(item).getStringTagData(CarKey.CAR_ID.getKey());
	}

	/**
	 * Returns the permission node for this car, derived from its configuration key.
	 *
	 * @return {@code "gangland.cars.<carId>"}
	 */
	public String getPermission() {
		return "gangland.cars." + carId;
	}

	/** The word for the color of a car of this type with that paint of its own: its own name, else the type's; or null. */
	@Nullable
	public String colorNameOf(CarPaint own) {
		return own.colorName() != null ? own.colorName() : colorName;
	}

	/**
	 * Builds an ItemStack representing this car in inventory form, stamped with identifying NBT tags.
	 */
	public ItemStack buildItem() {
		return buildItem(null);
	}

	public ItemStack buildItem(@Nullable Player player) {
		return buildItem(player, CarPaint.NONE);
	}

	public ItemStack buildItem(@Nullable Player player, CarPaint own) {
		return buildItem(player, own, CarTyres.WHOLE);
	}

	/**
	 * The item of a car with its own paint and its tyres as they are: both ride on the item's tags. One lore line tells
	 * of a flat tyre, and the color is the last lore line.
	 *
	 * @since 0.24.0
	 */
	public ItemStack buildItem(@Nullable Player player, CarPaint own, CarTyres tyres) {
		ItemBuilder builder = new ItemBuilder(itemMaterial);
		builder.setDisplayName(resolvePlaceholder(player, displayName));

		List<String> resolvedLore = resolvePlaceholder(player, lore);
		resolvedLore = resolvedLore == null ? new ArrayList<>() : new ArrayList<>(resolvedLore);
		String flatLine = flatTyreLine.get();
		if (tyres.isFlat() && !flatLine.isBlank()) resolvedLore.add(flatLine);
		String color = colorNameOf(own);
		String line  = colorLine.get();
		if (color != null && !line.isBlank()) resolvedLore.add(line.replace("%color%", color));
		if (!resolvedLore.isEmpty()) {
			builder.setLore(resolvedLore);
		}

		if (customModelData > 0) {
			builder.setCustomModelData(customModelData);
		}

		builder.addTag(CarKey.CAR_ID.getKey(), carId);
		builder.addTag(CarKey.CAR_DURABILITY.getKey(), maxDurability);
		builder.addTag(CarKey.CAR_MAX_DURABILITY.getKey(), maxDurability);

		if (!own.isNone()) {
			builder.addTag(CarKey.CAR_PAINT.getKey(), own.slots());
			if (own.colorName() != null) builder.addTag(CarKey.CAR_COLOR_NAME.getKey(), own.colorName());
		}
		if (tyres.isFlat()) {
			builder.addTag(CarKey.CAR_TYRE_MULTIPLIER.getKey(), String.valueOf(tyres.multiplier()));
			if (!tyres.hidden().isEmpty()) builder.addTag(CarKey.CAR_HIDDEN_PARTS.getKey(), tyres.hidden());
		}

		if (fuelEnabled && fuelKey != null && !fuelKey.isEmpty() && maxFuel > 0) {
			builder.addTag(FuelKey.FUEL_ID.getKey(), fuelKey);
			builder.addTag(FuelKey.FUEL_CURRENT.getKey(), maxFuel);
			builder.addTag(FuelKey.FUEL_MAX.getKey(), maxFuel);
		}

		return builder.build();
	}

	private String resolvePlaceholder(@Nullable Player player, @Nullable String text) {
		if (text == null || text.isEmpty() || placeholder == null) return text;
		return placeholder.convert(player, text);
	}

	private List<String> resolvePlaceholder(@Nullable Player player, @Nullable List<String> loreLines) {
		if (loreLines == null || loreLines.isEmpty() || placeholder == null) return loreLines;
		List<String> resolved = new ArrayList<>(loreLines.size());
		for (String line : loreLines) {
			resolved.add(line == null ? null : placeholder.convert(player, line));
		}
		return resolved;
	}
}
