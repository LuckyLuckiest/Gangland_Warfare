package org.luckyraven.gangland.npcshops.command.trader;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.gangland.npcshops.command.trader.edit.TraderEditCommand;
import org.luckyraven.gangland.npcshops.trader.TraderManager;
import org.luckyraven.gangland.npcshops.trader.trait.TraderTraitRegistry;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.shop.ShopRegistry;

import java.util.Map;

@CommandHandler
public class TraderCommand extends Command {

	private final TraderManager       traderManager;
	private final ShopRegistry        shopRegistry;
	private final TraderTraitRegistry traitRegistry;
	private final TextPrompts         prompts;

	public TraderCommand(JavaPlugin plugin, TraderManager traderManager, ShopRegistry shopRegistry,
	                     TraderTraitRegistry traitRegistry, TextPrompts prompts) {
		super(plugin, "trader", true, "traders");
		this.traderManager = traderManager;
		this.shopRegistry  = shopRegistry;
		this.traitRegistry = traitRegistry;
		this.prompts       = prompts;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("trader"))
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
		getArgument().addSubArgument(new TraderCreateCommand(getPlugin(), getArgumentTree(), getArgument(),
		                                                     traderManager, shopRegistry, traitRegistry));
		getArgument().addSubArgument(new TraderEditCommand(getPlugin(), getArgumentTree(), getArgument(),
		                                                   traderManager, shopRegistry, traitRegistry,
		                                                   prompts));
		getArgument().addSubArgument(new TraderRemoveCommand(getPlugin(), getArgumentTree(), getArgument(),
		                                                     traderManager));
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Trader");
	}

}
