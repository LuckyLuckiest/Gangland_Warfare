package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

/**
 * {@code /glw hunter license} (0.22.0, P-LIC-1): buys a bounty hunter licence, or shows when yours runs out.
 *
 * @since 0.22.0
 */
class HunterLicenseCommand extends SubArgument {

	HunterLicenseCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, LicenseService licenses,
	                     HunterMessages messages) {
		super(plugin, "license", tree, parent);
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> run(sender);
	}

	/** The command's work: players only, then buy or show the expiry. */
	void run(CommandSender sender) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
