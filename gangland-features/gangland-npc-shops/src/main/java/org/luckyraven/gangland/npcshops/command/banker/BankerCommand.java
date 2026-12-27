package org.luckyraven.gangland.npcshops.command.banker;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.gangland.npcshops.banker.BankerManager;
import org.luckyraven.keystone.bean.command.CommandHandler;

import java.util.Map;

@CommandHandler
public class BankerCommand extends Command {

	private final BankerManager bankerManager;
	private final TextPrompts   prompts;

	public BankerCommand(JavaPlugin plugin, BankerManager bankerManager, TextPrompts prompts) {
		super(plugin, "banker", true, "bankers");
		this.bankerManager = bankerManager;
		this.prompts       = prompts;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("banker"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();
		getHelpInfo().addAll(list);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender sender, String[] args) {
		help(sender, 1);
	}

	@Override
	protected void initializeArguments() {
		getArgument().addSubArgument(new BankerCreateCommand(getPlugin(), getArgumentTree(), getArgument(),
		                                                     bankerManager));
		getArgument().addSubArgument(new BankerEditCommand(getPlugin(), getArgumentTree(), getArgument(),
		                                                   bankerManager, prompts));
		getArgument().addSubArgument(new BankerRemoveCommand(getPlugin(), getArgumentTree(), getArgument(),
		                                                     bankerManager));
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Banker");
	}

}
