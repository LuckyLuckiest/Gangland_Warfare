package org.luckyraven.gangland.copsncrooks.jail.breakout;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;

import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The jailbreak hold: a jailed player holds right-click on a loose wall of his own jail's cell block for
 * {@code Jail.Jailbreak.Hold_Seconds} without moving more than one block. Time comes from an injected clock; the
 * settings are read live on every call.
 *
 * @since 0.22.0
 */
public class JailbreakService {

	/** No interact for longer than this ends the attempt (the player let go). */
	public static final long GAP_MILLIS = 1000L;

	/** What one interact did to the attempt. */
	public enum Outcome {
		/** First interact of a new attempt. */
		STARTED,
		/** The attempt goes on. */
		HOLDING,
		/** Held long enough: the attempt is finished and forgotten. */
		DONE,
		/** The attempt ended (moved, let go or another block) and is forgotten. */
		CANCELLED
	}

	/** @param secondsLeft whole seconds still to hold, rounded up; 0 for DONE and CANCELLED. */
	public record Result(Outcome outcome, int secondsLeft) {
	}

	private final JailRegistry           jails;
	private final JailVolumes            volumes;
	private final Supplier<JailSettings> settings;
	private final LongSupplier           clock;

	public JailbreakService(JailRegistry jails, JailVolumes volumes, Supplier<JailSettings> settings,
	                        LongSupplier clock) {
		this.jails    = jails;
		this.volumes  = volumes;
		this.settings = settings;
		this.clock    = clock;
	}

	/** {@code block} is the loose wall of {@code player}'s own jail: active, in his cell block, of {@code Wall_Material}. */
	public boolean isWall(Player player, Block block) {
		throw new UnsupportedOperationException("jailbreak pending");
	}

	/** {@code item} is a lockpick and {@code smuggleActive()}. */
	public boolean canSmuggle(Player player, ItemStack item) {
		throw new UnsupportedOperationException("jailbreak pending");
	}

	/**
	 * One right-click on the wall.
	 *
	 * @param wall     the clicked block's location.
	 * @param position where the player stands.
	 */
	public Result interact(UUID player, Location wall, Location position) {
		throw new UnsupportedOperationException("jailbreak pending");
	}

	/** Forgets the attempt; true when there was one. */
	public boolean cancel(UUID player) {
		throw new UnsupportedOperationException("jailbreak pending");
	}

	/** An attempt is running for {@code player}. */
	public boolean holding(UUID player) {
		throw new UnsupportedOperationException("jailbreak pending");
	}
}
