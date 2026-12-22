package org.luckyraven.gangland.gadget.car.message;

import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.util.ChatUtil;

/**
 * Car color, car item and garage strings read from the module's {@code gadget/gadget_messages.yml} ({@code Car_Color_*},
 * {@code Car_Flat_Tyre_Line}, {@code Garage_*}).
 *
 * @since 0.24.0
 */
public class GarageMessages {

	private final FileHandler fileHandler;

	public GarageMessages(FileHandler fileHandler) {
		this.fileHandler = fileHandler;
	}

	/**
	 * The last lore line of a car item, {@code %color%} still in it; empty in the file = no line.
	 */
	public String colorLine() {
		return read("Car_Color_Line", "&7Color: &f%color%");
	}

	/**
	 * The lore line of a car item whose car has a flat tyre; empty in the file = no line.
	 */
	public String flatTyreLine() {
		return read("Car_Flat_Tyre_Line", "&cFlat tyre");
	}

	public String unknownColor(String color) {
		return read("Car_Color_Unknown", "&cThere is no car color '%color%'.").replace("%color%", color);
	}

	public String notPaintable(String car) {
		return read("Car_Color_Not_Paintable", "&cThe car '%name%' cannot be painted.").replace("%name%", car);
	}

	/**
	 * What a mechanic says to a player who has no car of his in the garage.
	 */
	public String parkInside() {
		return read("Garage_Park_Inside", "&cPark your car inside the garage first.");
	}

	private String read(String key, String fallback) {
		return ChatUtil.color(fileHandler.getFileConfiguration().getString(key, fallback));
	}

}
