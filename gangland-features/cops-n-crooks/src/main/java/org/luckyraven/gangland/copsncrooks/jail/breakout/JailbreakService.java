package org.luckyraven.gangland.copsncrooks.jail.breakout;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.luckyraven.gangland.copsncrooks.detainment.breakfree.Lockpicks;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The jailbreak hold: a jailed player holds right-click on a loose wall of his own jail's cell block for
 * {@code Jail.Jailbreak.Hold_Seconds} without moving more than one block. Time comes from an injected clock; the
 * settings are read live on every call. Main thread only: no scheduler, no threads, no locking.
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

	/** One running attempt: the wall block it is on, where the player started and when he last clicked. */
	private record Attempt(String world, int x, int y, int z, Location start, long startedAt, long lastAt) {
	}

	private final JailRegistry           jails;
	private final JailVolumes            volumes;
	private final Supplier<JailSettings> settings;
	private final LongSupplier           clock;
	private final Map<UUID, Attempt>     attempts = new HashMap<>();

	public JailbreakService(JailRegistry jails, JailVolumes volumes, Supplier<JailSettings> settings,
	                        LongSupplier clock) {
		this.jails    = jails;
		this.volumes  = volumes;
		this.settings = settings;
		this.clock    = clock;
	}

	/** {@code block} is the loose wall of {@code player}'s own jail: active, in his cell block, of {@code Wall_Material}. */
	public boolean isWall(Player player, Block block) {
		JailSettings s = settings.get();
		if (!s.jailbreakActive()) return false;

		Integer jailId = jails.getJailIdForPlayer(player.getUniqueId());
		if (jailId == null) return false;
		if (!volumes.contains(jailId, JailVolumes.Part.CELLS, block.getLocation())) return false;

		return block.getType().name().equals(s.jailbreak().wallMaterial());
	}

	/** {@code item} is a lockpick and {@code smuggleActive()}. */
	public boolean canSmuggle(Player player, ItemStack item) {
		return settings.get().smuggleActive() && Lockpicks.isLockpick(item);
	}

	/**
	 * One right-click on the wall.
	 *
	 * @param wall     the clicked block's location.
	 * @param position where the player stands.
	 */
	public Result interact(UUID player, Location wall, Location position) {
		if (wall.getWorld() == null) return new Result(Outcome.CANCELLED, 0);

		long    now     = clock.getAsLong();
		int     hold    = settings.get().jailbreak().holdSeconds();
		Attempt attempt = attempts.get(player);

		if (attempt == null) {
			attempts.put(player, new Attempt(wall.getWorld().getName(), wall.getBlockX(), wall.getBlockY(),
			                                 wall.getBlockZ(), position, now, now));
			return new Result(Outcome.STARTED, hold);
		}

		if (now - attempt.lastAt() > GAP_MILLIS || !sameBlock(attempt, wall) || movedAway(attempt, position)) {
			attempts.remove(player);
			return new Result(Outcome.CANCELLED, 0);
		}

		long elapsed = now - attempt.startedAt();
		if (elapsed >= hold * 1000L) {
			attempts.remove(player);
			return new Result(Outcome.DONE, 0);
		}

		attempts.put(player, new Attempt(attempt.world(), attempt.x(), attempt.y(), attempt.z(), attempt.start(),
		                                 attempt.startedAt(), now));
		return new Result(Outcome.HOLDING, (int) Math.ceil((hold * 1000L - elapsed) / 1000.0));
	}

	private static boolean sameBlock(Attempt attempt, Location wall) {
		return wall.getWorld() != null && attempt.world().equals(wall.getWorld().getName())
				&& attempt.x() == wall.getBlockX() && attempt.y() == wall.getBlockY()
				&& attempt.z() == wall.getBlockZ();
	}

	private static boolean movedAway(Attempt attempt, Location position) {
		return !Objects.equals(attempt.start().getWorld(), position.getWorld())
				|| attempt.start().distanceSquared(position) > 1.0;
	}

	/** Forgets the attempt; true when there was one. */
	public boolean cancel(UUID player) {
		return attempts.remove(player) != null;
	}

	/** An attempt is running for {@code player}. */
	public boolean holding(UUID player) {
		return attempts.containsKey(player);
	}
}
