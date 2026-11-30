package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.data.gang.GangMembership;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Tells the prisoner's online gang mates and allies where he is being taken (P-TRANS-3), at the start of a leg and
 * every {@code Transport.Alert.Interval_Seconds} after.
 *
 * @since 0.22.0
 */
public class TransportAlerts {

	private final Supplier<TransportSettings>                  settings;
	private final GangMembership                               gangs;
	private final Supplier<Collection<? extends Player>>       online;
	private final Function<UUID, Player>                       prisoners;
	private final TransportMessages                            messages;
	private final LongSupplier                                 clock;

	public TransportAlerts(Supplier<TransportSettings> settings, GangMembership gangs,
	                       Supplier<Collection<? extends Player>> online, Function<UUID, Player> prisoners,
	                       TransportMessages messages, LongSupplier clock) {
		this.settings  = settings;
		this.gangs     = gangs;
		this.online    = online;
		this.prisoners = prisoners;
		this.messages  = messages;
		this.clock     = clock;
	}

	/** Sends the alert now and stamps {@code leg.lastAlertAt}. */
	public void announce(TransportLeg leg) {
		send(leg);
	}

	/** Sends the alert when {@code Alert.Interval_Seconds} have passed since the last one. */
	public void tick(TransportLeg leg) {
		long intervalMs = settings.get().alertIntervalSeconds() * 1000L;
		if (clock.getAsLong() - leg.getLastAlertAt() < intervalMs) {
			return;
		}
		send(leg);
	}

	private void send(TransportLeg leg) {
		if (!settings.get().alertEnabled()) {
			return;
		}
		Player prisoner = prisoners.apply(leg.getPrisonerId());
		if (prisoner == null) {
			return;
		}
		UUID prisonerId = leg.getPrisonerId();
		Location where  = prisoner.getLocation();
		for (Player player : online.get()) {
			UUID id = player.getUniqueId();
			if (id.equals(prisonerId) || !gangs.alliedOrSame(prisonerId, id)) {
				continue;
			}
			Map<String, String> values = new HashMap<>();
			values.put("player", prisoner.getName());
			values.put("station", leg.getStation().getName());
			values.put("x", String.valueOf(where.getBlockX()));
			values.put("z", String.valueOf(where.getBlockZ()));
			player.sendMessage(messages.format(TransportMessages.Key.ALERT, values));
		}
		leg.setLastAlertAt(clock.getAsLong());
	}
}
