package org.luckyraven.gangland.gadget.listener.car;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared mutable state crossing the {@code CarDamageListener}/{@code CarWeaponDamageListener} split (§8 Risk 4/C2,
 * WS7 G5). Both sets used to be private fields on the single {@code CarDamageListener}; now constructed once (the
 * only new {@code @Bean} this gate adds) and injected into both listeners. Read/consume goes through this class's
 * own methods, never a raw field access from either listener — centralizing this is what keeps the token race
 * GD-27 (§8 Risk 5) from getting structurally worse after the split, even though it doesn't fix the race itself.
 *
 * <p>The later sets are about one click with a weapon in hand, which Bartizan and the car listeners both hear: who is
 * {@code entering}, whose {@code shots} went off and what a swing {@code struck} in this tick. {@code
 * CarEntityInteractListener} shares it too.
 */
public class CarDamageState {

	/** A held right click is repeated every 4 ticks, and 2 more for a late packet. */
	private static final long HELD_TRIGGER_MILLIS = 300L;

	private final Set<UUID>   pendingRightClickInteract   = ConcurrentHashMap.newKeySet();
	private final Set<UUID>   recentWeaponExplosionDamage = ConcurrentHashMap.newKeySet();
	private final Set<UUID>   entering                    = ConcurrentHashMap.newKeySet();
	private final Set<UUID>   shots                       = ConcurrentHashMap.newKeySet();
	private final Set<Strike> struck                      = ConcurrentHashMap.newKeySet();

	/** When each player last fired, or went on holding the trigger ({@link #isFiring}), in milliseconds. */
	private final Map<UUID, Long> firing = new ConcurrentHashMap<>();

	private record Strike(UUID player, UUID car) {

	}

	public void markPendingRightClickInteract(UUID playerUUID) {
		pendingRightClickInteract.add(playerUUID);
	}

	/** Removes and returns whether {@code playerUUID} was pending — the "consume" read. */
	public boolean consumePendingRightClickInteract(UUID playerUUID) {
		return pendingRightClickInteract.remove(playerUUID);
	}

	public void removePendingRightClickInteract(UUID playerUUID) {
		pendingRightClickInteract.remove(playerUUID);
	}

	/** The player got into a car with a weapon in hand: the same click must not fire it. */
	public void markEntering(UUID playerUUID) {
		entering.add(playerUUID);
	}

	public boolean isEntering(UUID playerUUID) {
		return entering.contains(playerUUID);
	}

	public void removeEntering(UUID playerUUID) {
		entering.remove(playerUUID);
	}

	/** This player fired a weapon that is no melee weapon in this tick. True = the first such shot. */
	public boolean markShot(UUID playerUUID) {
		return shots.add(playerUUID);
	}

	public boolean hasShot(UUID playerUUID) {
		return shots.contains(playerUUID);
	}

	public void removeShot(UUID playerUUID) {
		shots.remove(playerUUID);
	}

	/** This player fired at {@code now}, or his trigger is still held then. */
	public void markFiring(UUID playerUUID, long now) {
		firing.put(playerUUID, now);
	}

	/** Whether a right click at {@code now} may only be the repeat of a button he has held since his last shot. */
	public boolean isFiring(UUID playerUUID, long now) {
		Long last = firing.get(playerUUID);
		return last != null && now - last <= HELD_TRIGGER_MILLIS;
	}

	/**
	 * This player's held weapon struck this car in this tick. False = it already did, so this is another ray of the same
	 * swing, or the second event of the same click.
	 */
	public boolean markStruck(UUID playerUUID, UUID car) {
		return struck.add(new Strike(playerUUID, car));
	}

	public void removeStruck(UUID playerUUID, UUID car) {
		struck.remove(new Strike(playerUUID, car));
	}

	public void markRecentWeaponExplosionDamage(UUID entityUUID) {
		recentWeaponExplosionDamage.add(entityUUID);
	}

	/** Removes and returns whether {@code entityUUID} was marked — the "consume" read. */
	public boolean consumeRecentWeaponExplosionDamage(UUID entityUUID) {
		return recentWeaponExplosionDamage.remove(entityUUID);
	}
}
