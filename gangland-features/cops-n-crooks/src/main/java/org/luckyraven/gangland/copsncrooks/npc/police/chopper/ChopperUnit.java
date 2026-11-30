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

	private @Nullable ChopperBody body;
	private int     hp;
	private long    cooldownUntil;
	private boolean crashing;
	private long    crashStartedAt;
	private long    lastPosAt;

	public ChopperUnit(int slot) {
		this.slot = slot;
	}

	/** 1 or 2. */
	public int slot() {
		return slot;
	}

	/** The body flying in this slot, null when the slot is empty. */
	public @Nullable ChopperBody body() {
		return body;
	}

	/** Puts {@code body} in the slot with {@code hitPoints} left, not crashing; {@code now} starts the position-line clock. */
	public void launch(ChopperBody body, int hitPoints, long now) {
		this.body = body;
		this.hp = hitPoints;
		this.crashing = false;
		this.lastPosAt = now;
	}

	public int hp() {
		return hp;
	}

	/**
	 * One hit. Ignored (false) when the slot is empty, already crashing or at 0. Otherwise hp - 1; the hit that takes
	 * it to 0 starts the crash at {@code now}, blocks a relaunch until {@code now + cooldownMs} and returns true.
	 */
	public boolean hit(long now, long cooldownMs) {
		if (body == null || crashing || hp <= 0) return false;
		if (--hp > 0) return false;
		crashing = true;
		crashStartedAt = now;
		cooldownUntil = now + cooldownMs;
		return true;
	}

	public boolean crashing() {
		return crashing;
	}

	public long crashStartedAt() {
		return crashStartedAt;
	}

	public long cooldownUntil() {
		return cooldownUntil;
	}

	/** True when the slot is empty and {@code now} is at or past the shoot-down cooldown. */
	public boolean canLaunch(long now) {
		return body == null && now >= cooldownUntil;
	}

	/** Empties the slot (body gone, lost or removed) and keeps any cooldown. */
	public void free() {
		body = null;
		crashing = false;
	}

	/** True at most once per 5 s (100 ticks) per body: when it is, the clock restarts at {@code now}. */
	public boolean posLineDue(long now) {
		if (now - lastPosAt < 5_000L) return false;
		lastPosAt = now;
		return true;
	}
}
