package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

/**
 * {@code /glw hunter send <player>} (permission {@code gangland.hunter.send}, op): sends a tier-1 bounty hunter posse after
 * an online player now (P-HUNT-8, an admin test hook). Chained {@code OptionalArgument} with online-player completion.
 *
 * @since 0.22.0
 */
class HunterSendCommand extends SubArgument {

	/** The permission the command, and {@link #send}, require. */
	static final String PERMISSION = "gangland.hunter.send";

	HunterSendCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, HunterDispatcher dispatcher,
	                  HunterMessages messages) {
		super(plugin, "send", tree, parent);
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> send(sender, args.length > 2 ? args[2] : null);
	}

	/** The command's work: permission, online target, dispatch, answer the sender. */
	void send(CommandSender sender, @Nullable String playerName) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
