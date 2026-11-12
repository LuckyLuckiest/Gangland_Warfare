package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;

/**
 * One hunted player's scent: a ring buffer of one position per second, at most {@code seconds} of them. Pure, no world
 * calls; the K9 controller's 1 Hz task is its only writer. A clear (water, world change) remembers its time, so a dog
 * that tracks from before the break loses the scent (D-23-24). @since 0.23.0
 */
public final class ScentTrail {

	/** Minimum gap between two kept samples. */
	public static final long SAMPLE_GAP_MS = 1_000L;

	private int capacity;
	private final ArrayDeque<Scent> samples = new ArrayDeque<>();
	private long brokenAt = Long.MIN_VALUE;

	public record Scent(Location at, long time) {

	}

	public ScentTrail(int seconds) {
		this.capacity = seconds;
	}

	/** Resizes to {@code seconds}, dropping the oldest samples that no longer fit (a Scent_Seconds reload). */
	public void capacity(int seconds) {
		this.capacity = seconds;
		while (samples.size() > capacity) {
			samples.pollFirst();
		}
	}

	/** Keeps {@code at} when it is at least 1000 ms after the last sample; {@code inWater} or a world change clears. */
	public void sample(Location at, boolean inWater, long now) {
		if (inWater) {
			breakAt(now);
			return;
		}

		Scent last = samples.peekLast();
		if (last != null && last.at().getWorld() != at.getWorld()) {
			breakAt(now);
		}

		last = samples.peekLast();
		if (last != null && now - last.time() < SAMPLE_GAP_MS) {
			return;
		}

		samples.addLast(new Scent(at.clone(), now));
		while (samples.size() > capacity) {
			samples.pollFirst();
		}
	}

	/** The first sample newer than {@code time}; {@code null} at the end and for a {@code time} before the last break. */
	public @Nullable Scent after(long time) {
		if (time < brokenAt) {
			return null;
		}

		for (Scent s : samples) {
			if (s.time() > time) {
				return s;
			}
		}
		return null;
	}

	/** The newest sample, {@code null} when empty. */
	public @Nullable Scent latest() {
		return samples.peekLast();
	}

	public int size() {
		return samples.size();
	}

	public boolean isEmpty() {
		return samples.isEmpty();
	}

	public void clear() {
		samples.clear();
	}

	private void breakAt(long now) {
		samples.clear();
		brokenAt = now;
	}
}
