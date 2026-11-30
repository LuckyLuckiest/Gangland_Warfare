package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.license.ContractsView;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.Map;

/**
 * {@code /glw hunter contracts} (0.22.0, P-LIC-2): opens the list of bounty contracts a licensed hunter can take.
 *
 * @since 0.22.0
 */
class HunterContractsCommand extends SubArgument {

	private final LicenseService licenses;
	private final ContractsView  view;
	private final HunterMessages messages;

	HunterContractsCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, LicenseService licenses,
	                       ContractsView view, HunterMessages messages) {
		super(plugin, "contracts", tree, parent);
		this.licenses = licenses;
		this.view     = view;
		this.messages = messages;
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> run(sender);
	}

	/** The command's work: players only, licence required, then open the list. */
	void run(CommandSender sender) {
		if (!(sender instanceof Player hunter)) {
			sender.sendMessage(messages.format(HunterMessages.Key.LICENSE_PLAYERS_ONLY, Map.of()));
			return;
		}
		if (!licenses.enabled()) {
			hunter.sendMessage(messages.format(HunterMessages.Key.LICENSE_DISABLED, Map.of()));
			return;
		}
		if (!licenses.isLicensed(hunter.getUniqueId())) {
			hunter.sendMessage(messages.format(HunterMessages.Key.LICENSE_REQUIRED, Map.of()));
			return;
		}
		view.open(hunter);
	}
}
