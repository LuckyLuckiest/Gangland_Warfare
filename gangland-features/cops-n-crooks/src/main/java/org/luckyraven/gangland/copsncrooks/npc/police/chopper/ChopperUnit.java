package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;

/**
 * Pure state of one chopper slot of a chase: the body, its health (in weapon damage, 0.24.0), the shoot-down cooldown
 * and the crash clock.
 * No Bukkit calls; every time is a caller-supplied millisecond clock value.
 *
 * @since 0.23.0
 */
public final class ChopperUnit {

	private final int slot;

	private @Nullable ChopperBody          body;
	private @Nullable ChopperSettings.Type type;
	private double  health;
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

	/**
	 * Puts {@code body}, a helicopter of {@code type}, in the slot with the type's full health, not crashing; {@code now}
	 * starts the position-line clock.
	 */
	public void launch(ChopperBody body, ChopperSettings.Type type, long now) {
		this.body = body;
		this.type = type;
		this.health = type.health();
		this.crashing = false;
		this.lastPosAt = now;
	}

	/** What flies in this slot, or flew last: kept after {@link #free()}, null before the first launch. */
	public @Nullable ChopperSettings.Type type() {
		return type;
	}

	/** The health left, in weapon damage; at or below 0 once the body is down. */
	public double health() {
		return health;
	}

	/**
	 * A hit that deals {@code damage}. Ignored (false) when the damage is not above 0 (NaN included) or the slot is
	 * empty, already crashing or at 0. Otherwise health - damage; the hit that takes it to 0 or below starts the crash
	 * at {@code now}, blocks a relaunch until {@code now + cooldownMs} and returns true.
	 */
	public boolean hit(double damage, long now, long cooldownMs) {
		if (!(damage > 0) || body == null || crashing || health <= 0) return false;
		health -= damage;
		if (health > 0) return false;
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
