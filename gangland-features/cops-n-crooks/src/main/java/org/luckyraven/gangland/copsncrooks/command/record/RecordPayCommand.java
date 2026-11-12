package org.luckyraven.gangland.copsncrooks.command.record;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /glw record pay [district]}: pays a district bounty off at a police station (0.22.0, P-REC-6). The money
 * goes nowhere: only {@code tryCharge} is ever called on the economy.
 *
 * @since 0.22.0
 */
@CustomLog
class RecordPayCommand extends SubArgument {

	private final CriminalRecord              record;
	private final RecordSettings.Source       settings;
	private final RecordMessages              messages;
	private final StationRegistry             stations;
	private final PlaceNames                  places;
	private final DetainmentEconomyContract   economy;

	RecordPayCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, CriminalRecord record,
	                 RecordSettings.Source settings, RecordMessages messages, StationRegistry stations,
	                 PlaceNames places, DetainmentEconomyContract economy) {
		super(plugin, "pay", tree, parent);

		this.record   = record;
		this.settings = settings;
		this.messages = messages;
		this.stations = stations;
		this.places   = places;
		this.economy  = economy;

		addSubArgument(new OptionalArgument(plugin, tree, action(), this::openDistricts));
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			if (!(sender instanceof Player player)) {
				sender.sendMessage(messages.format(RecordMessages.Key.NEEDS_PLAYER, Map.of()));
				return;
			}

			pay(player, args.length > 2 ? args[2] : null);
		};
	}

	/** The work: station check, district choice, charge, mark PAID, answer the player. */
	void pay(Player player, @Nullable String district) {
		RecordSettings config = settings.get();
		if (!config.enabled()) {
			tell(player, RecordMessages.Key.PAY_NOTHING, Map.of());
			return;
		}

		Location here    = player.getLocation();
		Station  station = stations.nearest(here);
		if (station == null || Math.hypot(station.getX() - here.getX(), station.getZ() - here.getZ()) >
		                       config.payoffStationRadius()) {
			tell(player, RecordMessages.Key.PAY_NOT_AT_STATION,
			     Map.of("radius", plain(config.payoffStationRadius())));
			return;
		}

		UUID         uuid = player.getUniqueId();
		List<String> open = record.openDistricts(uuid);
		String       chosen = choose(open, district, here);
		if (chosen == null) {
			tell(player, RecordMessages.Key.PAY_NOTHING, Map.of());
			return;
		}

		long   amount = Math.round(record.districtBounty(uuid, chosen) * config.payoffMultiplier());
		String shown  = String.format(Locale.US, "%,d", amount);
		if (amount > 0) {
			ChargeResult result = economy.tryCharge(player, (double) amount);
			if (result == ChargeResult.INSUFFICIENT_FUNDS) {
				tell(player, RecordMessages.Key.PAY_INSUFFICIENT, Map.of("district", chosen, "amount", shown));
				return;
			}
			if (result == ChargeResult.ECONOMY_ERROR) {
				tell(player, RecordMessages.Key.PAY_ECONOMY_ERROR, Map.of());
				return;
			}
		}

		record.pay(uuid, chosen);
		tell(player, RecordMessages.Key.PAY_DONE, Map.of("district", chosen, "amount", shown));
		log.debug("RECORD paid {} district={} amount={}", player.getName(), chosen, amount);
	}

	/** The named open district (any case), else the standing one when open, else the largest; null when none. */
	private @Nullable String choose(List<String> open, @Nullable String district, Location here) {
		if (district != null) {
			return open.stream().filter(name -> name.equalsIgnoreCase(district)).findFirst().orElse(null);
		}

		String standing = places.withTag(here, PlaceRegion.TAG_DISTRICT).map(PlaceRegion::name).orElse(null);
		if (standing != null && open.contains(standing)) {
			return standing;
		}

		return open.isEmpty() ? null : open.get(0);
	}

	private void tell(Player player, RecordMessages.Key key, Map<String, String> values) {
		player.sendMessage(messages.format(key, values));
	}

	private static String plain(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
	}

	/** Tab completion: the sender's districts with an open bounty; empty for a non-player. */
	List<String> openDistricts(CommandSender sender) {
		return sender instanceof Player player ? record.openDistricts(player.getUniqueId()) : List.of();
	}
}
