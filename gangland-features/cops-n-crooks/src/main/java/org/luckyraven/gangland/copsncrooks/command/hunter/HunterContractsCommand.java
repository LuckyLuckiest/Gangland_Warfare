package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.license.ContractsView;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

/**
 * {@code /glw hunter contracts} (0.22.0, P-LIC-2): opens the list of bounty contracts a licensed hunter can take.
 *
 * @since 0.22.0
 */
class HunterContractsCommand extends SubArgument {

	HunterContractsCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, LicenseService licenses,
	                       ContractsView view, HunterMessages messages) {
		super(plugin, "contracts", tree, parent);
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> run(sender);
	}

	/** The command's work: players only, licence required, then open the list. */
	void run(CommandSender sender) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
