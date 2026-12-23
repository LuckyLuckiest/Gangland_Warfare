package org.luckyraven.gangland.copsncrooks.npc.police.config;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.flight.FlightProfile;

import java.util.List;

/**
 * Police chopper ({@code Cops.Chopper}). @since 0.23.0
 * <p>
 * The compact constructor clamps out-of-range values (the parser reads them raw) and copies the parts list.
 * {@code health} (0.24.0, {@code Health}) is in weapon damage: every bullet, pellet, arrow or blast takes away its own
 * damage. Below 1 it is 1; NaN is the default {@value #DEFAULT_HEALTH}.
 * <p>
 * {@code firstType} and {@code secondType} (0.24.0, {@code Type} and {@code Second_Type}) are the types of the first and
 * the second helicopter, null for one that uses the plain values; {@link #type(int)} answers for both cases.
 */
public record ChopperSettings(boolean enabled, int minLevel, int secondMinLevel, double above, double orbitRadius,
                              double orbitSeconds, double spawnDistance, double beamRadius, double health,
                              double gunRange, int searchTimeBought, int crashSeconds, List<Part> parts,
                              @Nullable String model, @Nullable Type firstType, @Nullable Type secondType) {

	/** The settings without helicopter types: both helicopters use the plain values. */
	public ChopperSettings(boolean enabled, int minLevel, int secondMinLevel, double above, double orbitRadius,
	                       double orbitSeconds, double spawnDistance, double beamRadius, double health, double gunRange,
	                       int searchTimeBought, int crashSeconds, List<Part> parts, @Nullable String model) {
		this(enabled, minLevel, secondMinLevel, above, orbitRadius, orbitSeconds, spawnDistance, beamRadius, health,
		     gunRange, searchTimeBought, crashSeconds, parts, model, null, null);
	}

	/** The 13 settings without a model key: absent, as a file with no {@code Model} gives. */
	public ChopperSettings(boolean enabled, int minLevel, int secondMinLevel, double above, double orbitRadius,
	                       double orbitSeconds, double spawnDistance, double beamRadius, double health, double gunRange,
	                       int searchTimeBought, int crashSeconds, List<Part> parts) {
		this(enabled, minLevel, secondMinLevel, above, orbitRadius, orbitSeconds, spawnDistance, beamRadius, health,
		     gunRange, searchTimeBought, crashSeconds, parts, null);
	}

	/** One model part: a vanilla item (material name kept as the string) at a pivot offset inside the chopper box. */
	public record Part(String material, int customModelData, double right, double up, double forward, boolean small) {

	}

	/**
	 * What one helicopter is (0.24.0, an entry of {@code Cops.Chopper.Types}). The compact constructor clamps to the
	 * ranges of the plain keys; {@code speed} is the top forward speed in blocks a second, 1 to
	 * {@link FlightProfile#SPEED_CAP}, and a blank {@code callsign} is {@link #DEFAULT_CALLSIGN}.
	 *
	 * @param id    the type id, empty for the plain values
	 * @param model as {@link ChopperSettings#model()}
	 */
	public record Type(String id, @Nullable String model, double health, String callsign, double speed, double above,
	                   double orbitRadius, double orbitSeconds, double beamRadius) {

		public Type {
			health       = clampHealth(health);
			callsign     = callsign == null || callsign.isBlank() ? DEFAULT_CALLSIGN : callsign;
			speed        = Double.isNaN(speed) ? DEFAULT_SPEED : Math.min(FlightProfile.SPEED_CAP, Math.max(1.0, speed));
			above        = clampAbove(above);
			orbitRadius  = clampOrbitRadius(orbitRadius);
			orbitSeconds = clampOrbitSeconds(orbitSeconds);
			beamRadius   = clampBeamRadius(beamRadius);
		}
	}

	/** The callsign of a helicopter whose type names none, and of one without a type. */
	public static final String DEFAULT_CALLSIGN = "Air One";

	/** The top forward speed of a helicopter whose type names none, and of one without a type. */
	public static final double DEFAULT_SPEED = FlightProfile.helicopter().maxForward();

	/** The shipped {@code Health}: 15 rifle bullets of 7, 5 full shotgun blasts of 8 pellets of 3, or about 2
	 * direct rockets (30 plus its blast, usually 23 to 45). */
	public static final double DEFAULT_HEALTH = 100.0;

	/** Matches the cops.yml defaults (0.23.0, with the 0.24.0 Health). */
	public static final ChopperSettings DEFAULT = new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, DEFAULT_HEALTH, 96.0,
	                                                                  30, 8, List.of(
			new Part("GRAY_CONCRETE", 0, 0.0, 0.0, 0.0, false), new Part("GRAY_CONCRETE", 0, 0.0, 0.2, -1.4, true),
			new Part("IRON_TRAPDOOR", 0, 0.0, 0.9, 0.0, false)));

	public ChopperSettings {
		minLevel = Math.min(5, Math.max(1, minLevel));
		secondMinLevel = secondMinLevel <= 0 ? 0 : Math.min(5, Math.max(minLevel, secondMinLevel));
		above = clampAbove(above);
		orbitRadius = clampOrbitRadius(orbitRadius);
		orbitSeconds = clampOrbitSeconds(orbitSeconds);
		spawnDistance = Math.min(96.0, Math.max(16.0, spawnDistance));
		beamRadius = clampBeamRadius(beamRadius);
		health = clampHealth(health);
		gunRange = Math.max(8.0, gunRange);
		searchTimeBought = Math.max(0, searchTimeBought);
		crashSeconds = Math.max(1, crashSeconds);
		parts = parts == null ? List.of() : List.copyOf(parts);
	}

	/** The type of the helicopter in {@code slot} (1 or 2): its configured type, else the plain values. */
	public Type type(int slot) {
		Type configured = slot == 1 ? firstType : secondType;
		return configured != null ? configured : new Type("", model, health, DEFAULT_CALLSIGN, DEFAULT_SPEED, above,
		                                                  orbitRadius, orbitSeconds, beamRadius);
	}

	private static double clampAbove(double above) {
		return Math.min(64.0, Math.max(8.0, above));
	}

	private static double clampOrbitRadius(double radius) {
		return Math.min(48.0, Math.max(0.0, radius));
	}

	private static double clampOrbitSeconds(double seconds) {
		return Math.max(5.0, seconds);
	}

	private static double clampBeamRadius(double radius) {
		return Math.max(1.0, radius);
	}

	private static double clampHealth(double health) {
		return Double.isNaN(health) ? DEFAULT_HEALTH : Math.max(1.0, health);
	}
}
