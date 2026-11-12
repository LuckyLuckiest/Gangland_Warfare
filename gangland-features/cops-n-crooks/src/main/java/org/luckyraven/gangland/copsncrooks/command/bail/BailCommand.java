package org.luckyraven.gangland.copsncrooks.command.bail;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.command.argument.Argument;

import java.util.List;
import java.util.Map;

/**
 * {@code /glw bail <player>}: pay the bail of a jailed friend from your own wallet.
 *
 * @since 0.22.0
 */
@CommandHandler
public final class BailCommand extends Command {

	private final BailService       bailService;
	private final DetainmentService detainmentService;
	private final CommandMessages   messages;

	public BailCommand(JavaPlugin plugin, BailService bailService, DetainmentService detainmentService,
	                   CommandMessages messages) {
		super(plugin, "bail", false);

		this.bailService       = bailService;
		this.detainmentService = detainmentService;
		this.messages          = messages;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("bail"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();
		getHelpInfo().addAll(list);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender sender, String[] arguments) {
		sender.sendMessage(messages.usage("/glw bail <player>"));
	}

	@Override
	protected void initializeArguments() {
		// TDD stub: the green chunk chains an OptionalArgument player node with completions()
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Bail");
	}

	/** The command's work: pays the bail of the online player named {@code targetName} and answers both sides. */
	void pay(CommandSender sender, String targetName) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Tab completion: the names of the online players that are JAILED. */
	List<String> completions() {
		return List.of();
	}
}
