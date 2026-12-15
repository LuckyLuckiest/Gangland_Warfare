package org.luckyraven.gangland.copsncrooks.detainment.inventory;

import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Snapshots a player's inventory on jail intake, restores it on legitimate release, and clears the snapshot when
 * consumed. Implementations are responsible for persistence.
 */
public interface SeizedInventoryService {

	/**
	 * Captures the player's current inventory (main + armour + offhand) and stores it. The caller is responsible for
	 * clearing the live inventory afterwards.
	 */
	Result snapshot(Player player);

	/** What {@link #snapshot} did (0.23.2). */
	enum Result {
		/** The inventory was serialized and stored; the caller may clear the live inventory. */
		STORED,
		/** The inventory could not be serialized; nothing was stored, the caller must leave the inventory alone. */
		FAILED,
		/** An earlier unreturned snapshot of this player exists and was kept; the caller must leave the inventory alone. */
		HELD
	}

	/**
	 * Restores a previously captured snapshot into the player's inventory and clears the stored snapshot. No-op if no
	 * snapshot exists.
	 *
	 * @return {@code true} if a snapshot existed and was restored
	 */
	boolean restore(Player player);

	/**
	 * Returns whether a seized snapshot currently exists for this player.
	 */
	boolean has(UUID playerId);

	/**
	 * Discards any stored snapshot without restoring items (e.g. admin-chose to confiscate).
	 */
	void clear(UUID playerId);

	/**
	 * Marks the next {@link #restore} of this player to keep the stacks that do not fit instead of dropping them (the
	 * release pipeline calls {@link #dropOverflow} once the player stands at the exit). Default: no-op.
	 *
	 * @since 0.23.2
	 */
	default void deferOverflow(Player player) {
	}

	/**
	 * Drops, at the player's feet, what a deferred restore kept and ends the deferral. Default: no-op.
	 *
	 * @since 0.23.2
	 */
	default void dropOverflow(Player player) {
	}
}
