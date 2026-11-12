package org.luckyraven.gangland.copsncrooks.events.police;

import lombok.Getter;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;

import java.util.UUID;

/**
 * A player was admitted to jail (0.16.1 T-187). The arrest of a player at zero stars, a searched one, fires no wanted end,
 * so the chase is ended through this event instead.
 */
@Getter
public class ArrestedEvent extends Event {

	private static final HandlerList handler = new HandlerList();

	private final Player      player;
	/** 0.22.0: how the arrest happened; {@link ArrestOrigin#CUFFED} for the one-argument constructor. */
	private final ArrestOrigin origin;
	/** 0.22.0: the licensed bounty hunter who captured the player; null for every other arrest. */
	@Nullable
	private final UUID        captor;
	/** 0.22.0: what the charge sheet actually took from the wallet; 0 when no sheet was charged. */
	private final double      finePaid;

	public ArrestedEvent(Player player) {
		this.player   = player;
		this.origin   = ArrestOrigin.CUFFED;
		this.captor   = null;
		this.finePaid = 0;
	}

	/** @since 0.22.0 */
	public ArrestedEvent(Player player, ArrestOrigin origin, @Nullable UUID captor, double finePaid) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public static HandlerList getHandlerList() {
		return handler;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return handler;
	}
}
