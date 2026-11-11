package org.luckyraven.gangland.gadget.car.message;

import org.luckyraven.keystone.persistence.FileHandler;

/**
 * Flat-tyre strings read from the module's {@code gadget/gadget_messages.yml} ({@code Car_Tyres_Shredded}).
 */
public class TyreMessages {

	public TyreMessages(FileHandler fileHandler) {
	}

	/**
	 * Action bar line when a car crosses a police spike strip.
	 */
	public String tyresShredded() {
		throw new UnsupportedOperationException("TDD stub");
	}

}
