package org.luckyraven.gangland.gadget.car.message;

import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.util.ChatUtil;

/**
 * Car damage strings read from the module's {@code gadget/gadget_messages.yml} ({@code Car_Tyres_Shredded},
 * {@code Car_Wrecked}).
 */
public class TyreMessages {

	private final FileHandler fileHandler;

	public TyreMessages(FileHandler fileHandler) {
		this.fileHandler = fileHandler;
	}

	/**
	 * Action bar line when a car crosses a police spike strip.
	 */
	public String tyresShredded() {
		return ChatUtil.color(fileHandler.getFileConfiguration()
		                                 .getString("Car_Tyres_Shredded",
		                                            "&cYour tyres are shredded! &7Pick the car up to fit new ones."));
	}

	/**
	 * Chat line when the car a player drives is destroyed; empty in the file = no line.
	 */
	public String carWrecked() {
		return ChatUtil.color(fileHandler.getFileConfiguration().getString("Car_Wrecked", "&cYour car is wrecked."));
	}

}
