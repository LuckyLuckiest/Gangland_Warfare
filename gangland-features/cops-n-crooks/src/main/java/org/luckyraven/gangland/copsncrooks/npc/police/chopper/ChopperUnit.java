package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.jetbrains.annotations.Nullable;

/**
 * Pure state of one chopper slot of a chase: the body, its hit points, the shoot-down cooldown and the crash clock.
 * No Bukkit calls; every time is a caller-supplied millisecond clock value.
 *
 * @since 0.23.0
 */
public final class ChopperUnit {

	private final int slot;

	public ChopperUnit(int slot) {
		this.slot = slot;
	}

	/** 1 or 2. */
	public int slot() {
		return slot;
	}

	/** The body flying in this slot, null when the slot is empty. */
	public @Nullable ChopperBody body() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Puts {@code body} in the slot with {@code hitPoints} left, not crashing; {@code now} starts the position-line clock. */
	public void launch(ChopperBody body, int hitPoints, long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public int hp() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * One hit. Ignored (false) when the slot is empty, already crashing or at 0. Otherwise hp - 1; the hit that takes
	 * it to 0 starts the crash at {@code now}, blocks a relaunch until {@code now + cooldownMs} and returns true.
	 */
	public boolean hit(long now, long cooldownMs) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public boolean crashing() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long crashStartedAt() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long cooldownUntil() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** True when the slot is empty and {@code now} is at or past the shoot-down cooldown. */
	public boolean canLaunch(long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Empties the slot (body gone, lost or removed) and keeps any cooldown. */
	public void free() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** True at most once per 5 s (100 ticks) per body: when it is, the clock restarts at {@code now}. */
	public boolean posLineDue(long now) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
