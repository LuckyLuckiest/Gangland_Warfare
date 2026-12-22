package org.luckyraven.gangland.gadget.car;

import org.bukkit.Material;
import org.jetbrains.annotations.Nullable;

/**
 * One color a car can be painted in ({@code Garage.Palette.<id>} in {@code gadget/gadget_settings.yml}).
 *
 * @param name the word for the color, such as {@code light blue}; the police say it
 * @param price what this color costs in a garage; null = the garage's own price
 *
 * @since 0.24.0
 */
public record PaletteColor(String id, String name, Material material, @Nullable Double price) {

}
