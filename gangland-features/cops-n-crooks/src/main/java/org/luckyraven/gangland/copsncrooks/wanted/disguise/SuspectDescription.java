package org.luckyraven.gangland.copsncrooks.wanted.disguise;

/**
 * What a cop can say about a suspect (0.20.0, cops-only per D-A2). Empty text means none; {@code head} is the mask name
 * when {@code masked}.
 */
public record SuspectDescription(String head, String chest, String legs, String feet, String weapon,
                                 Vehicle vehicle, boolean masked) {

	public SuspectDescription {
		head   = head == null ? "" : head;
		chest  = chest == null ? "" : chest;
		legs   = legs == null ? "" : legs;
		feet   = feet == null ? "" : feet;
		weapon = weapon == null ? "" : weapon;
	}

	public enum Kind {
		ON_FOOT,
		CAR,
		HORSE,
		OTHER
	}

	/**
	 * What he travels in (0.24.0). {@code type}, {@code name} and {@code color} are those of a gadget car and empty for
	 * everything else; without the gadget module any vehicle is a {@code CAR} with none of them.
	 */
	public record Vehicle(Kind kind, String type, String name, String color) {

		public static final Vehicle ON_FOOT = new Vehicle(Kind.ON_FOOT, "", "", "");

		/** Another kind, or a car of another type or color; the name is said but never compared. */
		public boolean differs(Vehicle other) {
			return kind != other.kind || !type.equals(other.type) || !color.equals(other.color);
		}
	}
}
