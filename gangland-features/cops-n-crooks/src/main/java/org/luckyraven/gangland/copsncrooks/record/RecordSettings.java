package org.luckyraven.gangland.copsncrooks.record;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.util.function.Supplier;

/**
 * {@code Record} of {@code copsncrooks/record.yml}.
 *
 * @param enabled                 {@code false} writes nothing and shows an empty sheet.
 * @param bountyPerHeat           a crime's record bounty = its heat x this.
 * @param recognized              district bounty at which a cop there recognizes you; 0 = off.
 * @param deadOrAlive             district bounty at which cops there shoot first; 0 = off.
 * @param coolSharePerDay         share of an open crime's bounty that cools off per full real day, 0 to 1.
 * @param noDistrict              district name for a crime outside every district.
 * @param payoffStationRadius     blocks from a station within which {@code /glw record pay} works.
 * @param payoffMultiplier        pay-off price = district bounty x this.
 * @param recognizeSightRange     blocks a cop recognizes a record holder from.
 * @param recognizeCooldownSeconds seconds before a new recognition.
 * @since 0.22.0
 */
public record RecordSettings(boolean enabled, double bountyPerHeat, int recognized, int deadOrAlive,
                             double coolSharePerDay, String noDistrict, double payoffStationRadius,
                             double payoffMultiplier, double recognizeSightRange, int recognizeCooldownSeconds) {

	/** The shipped {@code Record} block (equal to {@code copsncrooks/record.yml}). */
	public static final RecordSettings DEFAULT = new RecordSettings(true, 10.0, 1000, 10000, 0.25, "City", 8.0, 1.0, 24.0,
	                                                               120);

	/** Reads the {@code Record} block of the file; a null file, a missing block or key is its default. */
	public static RecordSettings parse(@Nullable NodeReader file) {
		if (file == null) {
			return DEFAULT;
		}

		NodeReader block = file.get("Record").asMapping().reader();
		if (block == null) {
			return DEFAULT;
		}

		NodeReader payoff    = block.get("Payoff").asMapping().reader();
		NodeReader recognize = block.get("Recognize").asMapping().reader();

		String noDistrict = block.get("No_District").asString().orDefault(DEFAULT.noDistrict());
		if (noDistrict.isBlank()) {
			noDistrict = DEFAULT.noDistrict();
		}

		return new RecordSettings(block.get("Enabled").asBool().orDefault(DEFAULT.enabled()),
		                          block.get("Bounty_Per_Heat").asDouble().min(0).orDefault(DEFAULT.bountyPerHeat()),
		                          block.get("Recognized").asInt().orDefault(DEFAULT.recognized()),
		                          block.get("Dead_Or_Alive").asInt().orDefault(DEFAULT.deadOrAlive()),
		                          block.get("Cool_Share_Per_Day").asDouble().min(0).max(1)
		                               .orDefault(DEFAULT.coolSharePerDay()),
		                          noDistrict,
		                          payoff == null ? DEFAULT.payoffStationRadius()
		                                         : payoff.get("Station_Radius").asDouble().min(0)
		                                                 .orDefault(DEFAULT.payoffStationRadius()),
		                          payoff == null ? DEFAULT.payoffMultiplier()
		                                         : payoff.get("Multiplier").asDouble().min(0)
		                                                 .orDefault(DEFAULT.payoffMultiplier()),
		                          recognize == null ? DEFAULT.recognizeSightRange()
		                                            : recognize.get("Sight_Range").asDouble()
		                                                       .orDefault(DEFAULT.recognizeSightRange()),
		                          recognize == null ? DEFAULT.recognizeCooldownSeconds()
		                                            : recognize.get("Cooldown_Seconds").asInt()
		                                                       .orDefault(DEFAULT.recognizeCooldownSeconds()));
	}

	/** {@code true} when the record is on and {@code Recognized} is above 0. */
	public boolean recognizedActive() {
		return enabled && recognized > 0;
	}

	/** {@code true} when the record is on and {@code Dead_Or_Alive} is above 0. */
	public boolean deadOrAliveActive() {
		return enabled && deadOrAlive > 0;
	}

	/** Live settings: {@link #get()} reads again every call, so a reloaded file is seen at once. */
	@FunctionalInterface
	public interface Source {

		RecordSettings get();

		/** A source that parses {@code file} on every call. */
		static Source reading(Supplier<NodeReader> file) {
			return () -> parse(file.get());
		}
	}
}
