package org.luckyraven.gangland.vehicle;

/**
 * What another module may know about a gadget car ({@link NpcCars#factsOf}). No text is ever null.
 *
 * @param typeId      the car type, its key in cars.yml
 * @param displayName the type's name without color codes
 * @param colorName   the word for the type's color, such as {@code red}; empty when the type names none
 * @since 3.2
 */
public record CarFacts(String typeId, String displayName, String colorName) {

	public CarFacts {
		displayName = displayName == null ? "" : displayName;
		colorName   = colorName == null ? "" : colorName;
	}
}
