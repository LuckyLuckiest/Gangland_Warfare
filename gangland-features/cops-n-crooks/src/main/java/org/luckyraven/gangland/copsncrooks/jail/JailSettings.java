package org.luckyraven.gangland.copsncrooks.jail;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code Jail} of {@code copsncrooks/jail.yml}: the playable jail (volumes, quarry, commissary, yard).
 *
 * @param enabled     master switch of the volume features (quarry, commissary, yard); visuals follow {@code blindInJail}.
 * @param blindInJail {@code true} keeps Blindness and Slowness for the whole sentence (0.21.8 behaviour).
 * @since 0.22.0
 */
public record JailSettings(boolean enabled, boolean blindInJail, Quarry quarry, Commissary commissary, Yard yard,
                           Jailbreak jailbreak) {

	/** The settings without a {@code Jailbreak} block: the jailbreak defaults. */
	public JailSettings(boolean enabled, boolean blindInJail, Quarry quarry, Commissary commissary, Yard yard) {
		this(enabled, blindInJail, quarry, commissary, yard, Jailbreak.DEFAULT);
	}

	/**
	 * {@code Jail.Quarry}.
	 *
	 * @param secondsPerBlock seconds taken off the sentence per mined block.
	 * @param maxShare        most of the original sentence the quarry can cut (0.5 = half).
	 * @param paceMillis      at most one credit this often.
	 * @param materials       upper-case material names that count; the block stays in place.
	 */
	public record Quarry(boolean enabled, int secondsPerBlock, double maxShare, long paceMillis,
	                     List<String> materials) {
	}

	/** {@code Jail.Commissary}: one {@link Item} per configured snack. */
	public record Commissary(boolean enabled, List<Item> items) {

		/** One commissary entry: {@code id} is the YAML key, {@code material} an XSeries name. */
		public record Item(String id, String material, int amount, double price) {
		}
	}

	/** {@code Jail.Yard}. */
	public record Yard(boolean enabled) {
	}

	/**
	 * {@code Jail.Jailbreak}.
	 *
	 * @param enabled          a jailed player with a lockpick can break out through a loose wall.
	 * @param wallMaterial     upper-case material name of the loose wall; must lie in the jail's cell block.
	 * @param holdSeconds      hold right-click this long without moving to break out.
	 * @param smuggleLockpicks a jailed player may pick up a lockpick item.
	 */
	public record Jailbreak(boolean enabled, String wallMaterial, int holdSeconds, boolean smuggleLockpicks) {

		/** The shipped {@code Jail.Jailbreak}: on, a CRACKED_STONE_BRICKS wall, 8 s hold, lockpicks smuggled in. */
		public static final Jailbreak DEFAULT = new Jailbreak(true, "CRACKED_STONE_BRICKS", 8, true);
	}

	/** The shipped {@code Jail}: the values of {@code copsncrooks/jail.yml}. */
	public static final JailSettings DEFAULT = new JailSettings(true, false,
	                                                            new Quarry(true, 5, 0.5, 1000L,
	                                                                       List.of("STONE", "COBBLESTONE", "ANDESITE",
	                                                                               "DIORITE", "GRANITE")),
	                                                            new Commissary(true, List.of(
			                                                            new Commissary.Item("Bread", "BREAD", 1, 50.0),
			                                                            new Commissary.Item("Apple", "APPLE", 1, 30.0),
			                                                            new Commissary.Item("Cooked_Beef",
			                                                                                "COOKED_BEEF", 1, 120.0))),
	                                                            new Yard(true));

	/** Quarry credit is on: the master switch and {@code Quarry.Enabled}. */
	public boolean quarryActive() {
		return enabled && quarry.enabled();
	}

	/** The commissary button is on: the master switch and {@code Commissary.Enabled}. */
	public boolean commissaryActive() {
		return enabled && commissary.enabled();
	}

	/** A jailed player can break out: the master switch and {@code Jailbreak.Enabled}. */
	public boolean jailbreakActive() {
		return enabled && jailbreak.enabled();
	}

	/** A jailed player may pick up a lockpick: {@link #jailbreakActive()} and {@code Jailbreak.Smuggle_Lockpicks}. */
	public boolean smuggleActive() {
		return jailbreakActive() && jailbreak.smuggleLockpicks();
	}

	/** The yard exemption is on: the master switch and {@code Yard.Enabled}. */
	public boolean yardActive() {
		return enabled && yard.enabled();
	}

	/** Reads the {@code Jail} section; a null section, or a missing block or key, is its default. */
	public static JailSettings parse(@Nullable NodeReader jail) {
		if (jail == null) return DEFAULT;

		NodeReader visuals = block(jail, "Visuals");
		return new JailSettings(jail.get("Enabled").asBool().orDefault(DEFAULT.enabled()),
		                        visuals == null ? DEFAULT.blindInJail()
		                                        : visuals.get("Blind_In_Jail").asBool().orDefault(DEFAULT.blindInJail()),
		                        quarry(block(jail, "Quarry")), commissary(block(jail, "Commissary")),
		                        yard(block(jail, "Yard")), jailbreak(block(jail, "Jailbreak")));
	}

	@Nullable
	private static NodeReader block(@Nullable NodeReader parent, String key) {
		return parent == null ? null : parent.get(key).asMapping().reader();
	}

	private static Quarry quarry(@Nullable NodeReader block) {
		Quarry d = DEFAULT.quarry();
		if (block == null) return d;

		// ponytail: Pace_Millis read as a double so a large value cannot overflow an int; fractions truncate
		return new Quarry(block.get("Enabled").asBool().orDefault(d.enabled()),
		                  block.get("Seconds_Per_Block").asInt().min(1).orDefault(d.secondsPerBlock()),
		                  block.get("Max_Share").asDouble().min(0).max(1).orDefault(d.maxShare()),
		                  (long) block.get("Pace_Millis").asDouble().min(0).orDefault(d.paceMillis()),
		                  materials(block.get("Materials").asList().ofStrings().orNull(), d.materials()));
	}

	private static List<String> materials(@Nullable List<String> raw, List<String> fallback) {
		if (raw == null) return fallback;

		List<String> upper = new ArrayList<>(raw.size());
		for (String material : raw) upper.add(material.toUpperCase(Locale.ROOT));
		return List.copyOf(upper);
	}

	private static Commissary commissary(@Nullable NodeReader block) {
		Commissary d = DEFAULT.commissary();
		if (block == null) return d;

		NodeReader items = block(block, "Items");
		return new Commissary(block.get("Enabled").asBool().orDefault(d.enabled()),
		                      items == null ? d.items() : items(items));
	}

	/** One item per YAML key, in file order; an entry without Material or Price, a negative Price or an Amount below 1 is skipped. */
	private static List<Commissary.Item> items(NodeReader items) {
		List<Commissary.Item> out = new ArrayList<>();
		for (String id : items.keys()) {
			NodeReader entry = block(items, id);
			if (entry == null) continue;

			String material = entry.get("Material").asString().orNull();
			double price    = entry.get("Price").asDouble().orDefault(-1);
			int    amount   = entry.get("Amount").asInt().orDefault(1);
			if (material == null || price < 0 || amount < 1) continue;

			out.add(new Commissary.Item(id, material, amount, price));
		}
		return List.copyOf(out);
	}

	private static Yard yard(@Nullable NodeReader block) {
		if (block == null) return DEFAULT.yard();

		return new Yard(block.get("Enabled").asBool().orDefault(DEFAULT.yard().enabled()));
	}

	private static Jailbreak jailbreak(@Nullable NodeReader block) {
		Jailbreak d = DEFAULT.jailbreak();
		if (block == null) return d;

		String wall = block.get("Wall_Material").asString().orNull();
		return new Jailbreak(block.get("Enabled").asBool().orDefault(d.enabled()),
		                     wall == null || wall.isBlank() ? d.wallMaterial() : wall.toUpperCase(Locale.ROOT),
		                     block.get("Hold_Seconds").asInt().min(1).orDefault(d.holdSeconds()),
		                     block.get("Smuggle_Lockpicks").asBool().orDefault(d.smuggleLockpicks()));
	}
}
