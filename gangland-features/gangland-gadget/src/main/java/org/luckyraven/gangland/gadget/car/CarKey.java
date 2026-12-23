package org.luckyraven.gangland.gadget.car;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * NBT tag keys used to identify and store car item data.
 */
@Getter
@RequiredArgsConstructor
public enum CarKey {

	CAR_ID("car"),
	CAR_OWNER("car_owner"),
	CAR_DURABILITY("car_durability"),
	CAR_MAX_DURABILITY("car_max_durability"),
	CAR_EXHAUST_SIDE("car_exhaust_side"),
	/** The car's own paint and color name ({@link CarPaint}); absent on a car in its factory paint. */
	CAR_PAINT("car_paint"),
	CAR_COLOR_NAME("car_color_name"),
	/** The car's tyre state ({@link CarTyres}), both text; absent on a car with whole tyres, the first also on one with only damaged tyres. */
	CAR_TYRE_MULTIPLIER("car_tyre_multiplier"),
	CAR_HIDDEN_PARTS("car_hidden_parts");

	private final String key;
}
