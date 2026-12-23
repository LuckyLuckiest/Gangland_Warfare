package org.luckyraven.gangland.gadget.config;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.gadget.car.PaletteColor;
import org.luckyraven.keystone.sound.SoundEffect;

import java.util.Map;

/**
 * Physics constants for gadget modules (jetpack, car) that are loaded from {@code settings.yml}. Implementations live
 * in {@code gangland-impl} and are injected into the respective services.
 */
public interface GadgetPhysicsConfig {

	int MAX_SHOT_GAP_TICKS = 100;

	// --- Jetpack ---

	/**
	 * Ticks of continuous thrust to ramp from 10 % to 100 % ascend power.
	 */
	int getJetpackThrustRampTicks();

	/**
	 * Downward acceleration added per tick while descending (m/tick²).
	 */
	double getJetpackDescentAccel();

	/**
	 * Terminal descent speed — descent will not exceed this (negative = downward).
	 */
	double getJetpackMaxDescentSpeed();

	/**
	 * Horizontal speed delta added per tick when a directional key is held (m/tick).
	 */
	double getJetpackHorizInfluence();

	/**
	 * Maximum horizontal speed the jetpack allows while airborne (m/tick).
	 */
	double getJetpackMaxHorizSpeed();

	// --- Car ---

	/**
	 * Fraction of max speed applied when reversing (e.g. 0.5 = half max speed).
	 */
	double getCarReverseSpeedRatio();

	/**
	 * Multiplier applied to deceleration when the driver hard-brakes (sneak key).
	 */
	double getCarHardBrakeMultiplier();

	/**
	 * Fuel units consumed per tick while the car is moving.
	 */
	int getCarFuelConsumePerTick();

	/**
	 * Speed in blocks per tick an NPC-driven car takes a sharp bend at ({@code Gadgets.Car.Npc_Corner_Speed}); 0 or
	 * less switches the cap off. Only cars driven by NPCs (police cars) use it.
	 */
	double getNpcCornerSpeed();

	/**
	 * Degrees a path segment must differ from the car's heading to count as a sharp bend
	 * ({@code Gadgets.Car.Npc_Corner_Angle}, clamped to 10..90).
	 */
	double getNpcCornerAngle();

	/**
	 * How many shots burst a tyre ({@code Gadgets.Car.Tyres.Shots_To_Burst}); 1 = the first one, never less. The ones before
	 * the last only damage it.
	 *
	 * @since 0.24.0
	 */
	int getCarTyreShotsToBurst();

	/**
	 * Ticks after a hit that counted in which more hits on the same tyre are still that shot
	 * ({@code Gadgets.Car.Tyres.Shot_Gap_Ticks}, from 1 to {@link #MAX_SHOT_GAP_TICKS}); 1 = only the pellets of one tick.
	 *
	 * @since 0.24.0
	 */
	int getCarTyreShotGapTicks();

	/**
	 * Seconds after which a tyre that was hit and holds goes flat by itself ({@code Gadgets.Car.Tyres.Leak_Seconds});
	 * 0 = never.
	 *
	 * @since 0.24.0
	 */
	int getCarTyreLeakSeconds();

	/**
	 * Played at a tyre that was hit and holds ({@code Gadgets.Car.Tyres.Damaged_Sound}); null = silent.
	 *
	 * @since 0.24.0
	 */
	@Nullable
	SoundEffect getCarTyreDamagedSound();

	/**
	 * Played at a tyre that bursts, and once at a car a spike strip takes the tyres of
	 * ({@code Gadgets.Car.Tyres.Burst_Sound}); null = silent.
	 *
	 * @since 0.24.0
	 */
	@Nullable
	SoundEffect getCarTyreBurstSound();

	// --- Car events and hotwire (0.20.0) ---

	/**
	 * Ticks between {@code CarMoveEvent}s while a car moves ({@code Car_Events.Move_Interval_Ticks}).
	 */
	int getCarMoveIntervalTicks();

	/**
	 * Whether a lockpick may hotwire a car the player may not use ({@code Hotwire.Enable}).
	 */
	boolean isHotwireEnabled();

	/**
	 * Seconds a hotwire takes ({@code Hotwire.Seconds}).
	 */
	int getHotwireSeconds();

	/**
	 * Blocks the thief may stray from the car before the hotwire stops ({@code Hotwire.Max_Distance}).
	 */
	double getHotwireMaxDistance();

	/**
	 * Whether a finished hotwire uses up the lockpick ({@code Hotwire.Consume_Lockpick}).
	 */
	boolean isHotwireConsumeLockpick();

	/**
	 * Unique item key that counts as the lockpick ({@code Hotwire.Lockpick_Item}).
	 */
	String getHotwireLockpickItem();

	// --- Garage (0.24.0) ---

	/**
	 * The colors a car can be painted in, by id, in file order ({@code Garage.Palette}).
	 */
	Map<String, PaletteColor> getGaragePalette();

	/**
	 * The name over a garage mechanic, color codes allowed ({@code Garage.Mechanic_Name}).
	 */
	String getGarageMechanicName();

	/**
	 * What a repaint of that car type costs in a color without a price of its own: {@code Garage.Cars.<carId>.Repaint},
	 * else {@code Garage.Repaint.Price}.
	 */
	double getGarageRepaintPrice(String carId);

	/**
	 * What one point of durability costs on that car type: {@code Garage.Cars.<carId>.Repair_Per_Point}, else
	 * {@code Garage.Repair.Price_Per_Point}.
	 */
	double getGarageRepairPrice(String carId);

	/**
	 * What one new tyre costs for that car type: {@code Garage.Cars.<carId>.Tyre}, else {@code Garage.Tyres.Price}.
	 */
	double getGarageTyrePrice(String carId);

	/**
	 * Whether a garage sells a repaint ({@code Garage.Repaint.Enable}).
	 */
	boolean isGarageRepaintEnabled();

	/**
	 * Whether a garage sells a repair ({@code Garage.Repair.Enable}).
	 */
	boolean isGarageRepairEnabled();

	/**
	 * Whether a garage sells new tyres ({@code Garage.Tyres.Enable}).
	 */
	boolean isGarageTyresEnabled();

}
