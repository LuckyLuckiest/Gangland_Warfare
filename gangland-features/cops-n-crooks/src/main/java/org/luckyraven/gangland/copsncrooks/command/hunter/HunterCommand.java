package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.license.ContractsView;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.command.argument.Argument;

import java.util.Map;

/**
 * {@code /glw hunter}: the root of the bounty hunter commands of 0.22.0 ({@code send}, {@code license},
 * {@code contracts}).
 *
 * @since 0.22.0
 */
@CommandHandler
public final class HunterCommand extends Command {

	private final HunterDispatcher dispatcher;
	private final HunterMessages   messages;
	private final LicenseService   licenses;
	private final ContractsView    view;

	public HunterCommand(JavaPlugin plugin, HunterDispatcher dispatcher, HunterMessages messages,
	                     LicenseService licenses, ContractsView view) {
		super(plugin, "hunter", false);

		this.dispatcher = dispatcher;
		this.messages   = messages;
		this.licenses   = licenses;
		this.view       = view;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("hunter"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();
		getHelpInfo().addAll(list);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender commandSender, String[] arguments) {
		help(commandSender, 1);
	}

	@Override
	protected void initializeArguments() {
		getArgument().addSubArgument(new HunterSendCommand(getPlugin(), getArgumentTree(), getArgument(), dispatcher,
		                                                   messages));
		getArgument().addSubArgument(new HunterLicenseCommand(getPlugin(), getArgumentTree(), getArgument(), licenses,
		                                                      messages));
		getArgument().addSubArgument(new HunterContractsCommand(getPlugin(), getArgumentTree(), getArgument(), licenses,
		                                                        view, messages));
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Hunter");
	}
}
