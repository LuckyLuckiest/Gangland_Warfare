package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

/**
 * {@code /glw hunter license} (0.22.0, P-LIC-1): buys a bounty hunter licence, or shows when yours runs out.
 *
 * @since 0.22.0
 */
class HunterLicenseCommand extends SubArgument {

	private final LicenseService licenses;
	private final HunterMessages messages;

	HunterLicenseCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, LicenseService licenses,
	                     HunterMessages messages) {
		super(plugin, "license", tree, parent);
		this.licenses = licenses;
		this.messages = messages;
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> run(sender);
	}

	/** The command's work: players only, then buy or show the expiry. */
	void run(CommandSender sender) {
		if (!(sender instanceof Player player)) {
			sender.sendMessage(messages.format(HunterMessages.Key.LICENSE_PLAYERS_ONLY, Map.of()));
			return;
		}
		LicenseService.Receipt receipt = licenses.buy(player);
		switch (receipt.result()) {
			case BOUGHT -> player.sendMessage(messages.format(HunterMessages.Key.LICENSE_BOUGHT, dated(receipt)));
			case ALREADY_LICENSED -> player.sendMessage(messages.format(HunterMessages.Key.LICENSE_ACTIVE, dated(receipt)));
			case INSUFFICIENT_FUNDS, ECONOMY_ERROR ->
					player.sendMessage(messages.format(HunterMessages.Key.LICENSE_NO_FUNDS, Map.of()));
			case DISABLED -> player.sendMessage(messages.format(HunterMessages.Key.LICENSE_DISABLED, Map.of()));
		}
	}

	/** The receipt's expiry as a {@code date} value (server zone, ISO yyyy-MM-dd). */
	private Map<String, String> dated(LicenseService.Receipt receipt) {
		String date = LocalDate.ofInstant(Instant.ofEpochMilli(receipt.expiresAt()), ZoneId.systemDefault()).toString();
		return Map.of("date", date);
	}
}
