package org.luckyraven.gangland.gadget.car.message;

import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.util.ChatUtil;

/**
 * Car color strings read from the module's {@code gadget/gadget_messages.yml} ({@code Car_Color_*}).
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

	public String unknownColor(String color) {
		return read("Car_Color_Unknown", "&cThere is no car color '%color%'.").replace("%color%", color);
	}

	public String notPaintable(String car) {
		return read("Car_Color_Not_Paintable", "&cThe car '%name%' cannot be painted.").replace("%name%", car);
	}

	private String read(String key, String fallback) {
		return ChatUtil.color(fileHandler.getFileConfiguration().getString(key, fallback));
	}

}
