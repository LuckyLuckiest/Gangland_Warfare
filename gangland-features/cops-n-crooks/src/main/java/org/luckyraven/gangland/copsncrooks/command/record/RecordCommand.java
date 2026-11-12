package org.luckyraven.gangland.copsncrooks.command.record;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.command.argument.Argument;

/**
 * {@code /glw record [player]} shows the rap sheet, {@code /glw record pay [district]} pays a district off (0.22.0,
 * P-REC-5, P-REC-6). TDD skeleton: not yet annotated {@code @CommandHandler}.
 *
 * @since 0.22.0
 */
public final class RecordCommand extends Command {

	/** The permission to see another player's sheet. */
	public static final String OTHERS_PERMISSION = "gangland.command.record.others";

	public RecordCommand(JavaPlugin plugin, CriminalRecord record, RecordSettings.Source settings,
	                     RecordMessages messages, StationRegistry stations, PlaceNames places,
	                     DetainmentEconomyContract economy) {
		super(plugin, "record", false);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender sender, String[] arguments) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected void initializeArguments() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Record");
	}

	/** The sheet view: kept apart from the command tree so it can be used and tested alone. */
	static final class Sheet {

		Sheet(CriminalRecord record, RecordSettings.Source settings, RecordMessages messages,
		      StationRegistry stations) {
		}

		/** Sends the rap sheet of {@code targetName} (null = the viewer) to {@code viewer}. */
		void show(CommandSender viewer, @Nullable String targetName) {
			throw new UnsupportedOperationException("TDD stub");
		}
	}
}
