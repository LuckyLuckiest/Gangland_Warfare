package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.Map;

/**
 * {@code /glw hunter send <player>} (permission {@code gangland.hunter.send}, op): sends a tier-1 bounty hunter posse after
 * an online player now (P-HUNT-8, an admin test hook). Chained {@code OptionalArgument} with online-player completion.
 *
 * @since 0.22.0
 */
class HunterSendCommand extends SubArgument {

	/** The permission the command, and {@link #send}, require. */
	static final String PERMISSION = "gangland.hunter.send";

	private final HunterDispatcher dispatcher;
	private final HunterMessages   messages;

	HunterSendCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, HunterDispatcher dispatcher,
	                  HunterMessages messages) {
		super(plugin, "send", tree, parent);
		setPermission(PERMISSION);

		this.dispatcher = dispatcher;
		this.messages   = messages;

		// ponytail: suggestions are the live online names only, no offline/cache lookup
		OptionalArgument player = new OptionalArgument(plugin, tree, action(), sender -> Bukkit.getOnlinePlayers()
				.stream()
				.map(Player::getName)
				.toList());
		this.addSubArgument(player);
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> send(sender, args.length > 2 ? args[2] : null);
	}

	/** The command's work: permission, online target, dispatch, answer the sender. */
	void send(CommandSender sender, @Nullable String playerName) {
		if (!sender.hasPermission(PERMISSION)) {
			sender.sendMessage(messages.format(HunterMessages.Key.SEND_NO_PERMISSION, Map.of()));
			return;
		}

		if (playerName == null) {
			sender.sendMessage(messages.format(HunterMessages.Key.SEND_USAGE, Map.of()));
			return;
		}

		Player target = Bukkit.getPlayerExact(playerName);
		if (target == null || !target.isOnline()) {
			sender.sendMessage(messages.format(HunterMessages.Key.SEND_PLAYER_NOT_FOUND, Map.of("player", playerName)));
			return;
		}

		boolean sent = dispatcher.dispatchNow(target);
		HunterMessages.Key key = sent ? HunterMessages.Key.SEND_SENT : HunterMessages.Key.SEND_FAILED;
		sender.sendMessage(messages.format(key, Map.of("player", target.getName())));
	}
}
