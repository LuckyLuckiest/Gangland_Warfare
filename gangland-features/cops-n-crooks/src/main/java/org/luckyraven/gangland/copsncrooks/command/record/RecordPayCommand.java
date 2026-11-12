package org.luckyraven.gangland.copsncrooks.command.record;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.List;

/**
 * {@code /glw record pay [district]}: pays a district bounty off at a police station (0.22.0, P-REC-6). TDD skeleton.
 *
 * @since 0.22.0
 */
class RecordPayCommand extends SubArgument {

	RecordPayCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, CriminalRecord record,
	                 RecordSettings.Source settings, RecordMessages messages, StationRegistry stations,
	                 PlaceNames places, DetainmentEconomyContract economy) {
		super(plugin, "pay", tree, parent);
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			throw new UnsupportedOperationException("TDD stub");
		};
	}

	/** The work: station check, district choice, charge, mark PAID, answer the player. */
	void pay(Player player, @Nullable String district) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Tab completion: the sender's districts with an open bounty; empty for a non-player. */
	List<String> openDistricts(CommandSender sender) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
