package org.luckyraven.gangland.copsncrooks.command.record;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RapSheet;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /glw record [player]} shows the rap sheet, {@code /glw record pay [district]} pays a district off (0.22.0,
 * P-REC-5, P-REC-6).
 *
 * @since 0.22.0
 */
@CommandHandler
public final class RecordCommand extends Command {

	/** The permission to see another player's sheet. */
	public static final String OTHERS_PERMISSION = "gangland.command.record.others";

	private final CriminalRecord              record;
	private final RecordSettings.Source       settings;
	private final RecordMessages              messages;
	private final StationRegistry             stations;
	private final PlaceNames                  places;
	private final DetainmentEconomyContract   economy;
	private final Sheet                       sheet;

	public RecordCommand(JavaPlugin plugin, CriminalRecord record, RecordSettings.Source settings,
	                     RecordMessages messages, StationRegistry stations, PlaceNames places,
	                     DetainmentEconomyContract economy) {
		super(plugin, "record", false);

		this.record   = record;
		this.settings = settings;
		this.messages = messages;
		this.stations = stations;
		this.places   = places;
		this.economy  = economy;
		this.sheet    = new Sheet(record, settings, messages, stations);

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("record"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();
		getHelpInfo().addAll(list);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender sender, String[] arguments) {
		sheet.show(sender, arguments.length > 1 ? arguments[1] : null);
	}

	@Override
	protected void initializeArguments() {
		Argument payArg = new RecordPayCommand(getPlugin(), getArgumentTree(), getArgument(), record, settings,
		                                       messages, stations, places, economy);
		Argument playerArg = new OptionalArgument(getPlugin(), getArgumentTree(),
		                                          (argument, sender, args) -> sheet.show(sender, args[1]),
		                                          this::playerNames);

		getArgument().addAllSubArguments(List.of(payArg, playerArg));
	}

	/** Every online name for those who may see others' sheets, otherwise only the sender's own name. */
	private List<String> playerNames(CommandSender sender) {
		List<String> names = new ArrayList<>();
		if (sender.hasPermission(OTHERS_PERMISSION)) {
			for (Player player : Bukkit.getOnlinePlayers()) {
				names.add(player.getName());
			}
		} else if (sender instanceof Player player) {
			names.add(player.getName());
		}
		return names;
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Record");
	}

	/** The sheet view: kept apart from the command tree so it can be used and tested alone. */
	static final class Sheet {

		private final CriminalRecord        record;
		private final RecordSettings.Source settings;
		private final RecordMessages        messages;
		private final StationRegistry       stations;

		Sheet(CriminalRecord record, RecordSettings.Source settings, RecordMessages messages,
		      StationRegistry stations) {
			this.record   = record;
			this.settings = settings;
			this.messages = messages;
			this.stations = stations;
		}

		/** Sends the rap sheet of {@code targetName} (null = the viewer) to {@code viewer}. */
		void show(CommandSender viewer, @Nullable String targetName) {
			UUID   id;
			String shownName;

			if (targetName == null || viewer instanceof Player me && me.getName().equalsIgnoreCase(targetName)) {
				if (!(viewer instanceof Player self)) {
					viewer.sendMessage(messages.format(RecordMessages.Key.NEEDS_PLAYER, Map.of()));
					return;
				}
				id        = self.getUniqueId();
				shownName = self.getName();
			} else {
				if (!viewer.hasPermission(OTHERS_PERMISSION)) {
					viewer.sendMessage(messages.format(RecordMessages.Key.NO_PERMISSION_OTHERS, Map.of()));
					return;
				}

				Player online = Bukkit.getPlayerExact(targetName);
				if (online != null) {
					id        = online.getUniqueId();
					shownName = online.getName();
				} else {
					OfflinePlayer offline = Bukkit.getOfflinePlayer(targetName);
					if (offline == null || !offline.hasPlayedBefore()) {
						viewer.sendMessage(messages.format(RecordMessages.Key.PLAYER_NOT_FOUND,
						                                   Map.of("player", targetName)));
						return;
					}
					id        = offline.getUniqueId();
					shownName = offline.getName() != null ? offline.getName() : targetName;
				}
			}

			RecordSettings config = settings.get();
			List<CriminalRecord.District> districts = config.enabled() ? record.districts(id) : List.of();
			Station station = viewer instanceof Player player ? stations.nearest(player.getLocation()) : null;

			for (String line : RapSheet.lines(messages, shownName, districts, config,
			                                  station != null ? station.getName() : null)) {
				viewer.sendMessage(line);
			}
		}
	}
}
