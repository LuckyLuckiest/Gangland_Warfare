package org.luckyraven.gangland.npcshops.command.trader.edit;

import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.gangland.npcshops.trader.TraderManager;
import org.luckyraven.gangland.npcshops.trader.TraderNpc;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.gangland.file.configuration.Messages;

class TraderEditNameCommand extends SubArgument {

	private static final double TARGET_RANGE = 5D;

	private final JavaPlugin      plugin;
	private final TraderManager traderManager;
	private final TextPrompts   prompts;

	protected TraderEditNameCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent,
	                                TraderManager traderManager, TextPrompts prompts) {
		super(plugin, "name", tree, parent);
		this.plugin      = plugin;
		this.traderManager = traderManager;
		this.prompts      = prompts;
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			if (!(sender instanceof Player player)) return;

			TraderNpc trader = traderManager.findTargetedTrader(player, TARGET_RANGE);
			if (trader == null) {
				player.sendMessage(Messages.TRADER_LOOK_AT.toString()
				                                          .replace("%range%", String.valueOf((int) TARGET_RANGE)));
				return;
			}

			openNameAnvil(player, trader);
		};
	}

	private void openNameAnvil(Player admin, TraderNpc trader) {
		String current = trader.getData().getDisplayName();

		prompts.prompt(admin)
		       .title("Trader Name")
		       .icon(new ItemStack(Material.NAME_TAG))
		       .initialText(current == null ? "" : current)
		       .onSubmit((player, text) -> {
			       if (text.isBlank()) {
				       admin.sendMessage(Messages.TRADER_NAME_EMPTY.toString());
				       return PromptResponse.keepOpen();
			       }

			       if (traderManager.rename(trader.getData().getId(), text)) {
				       admin.sendMessage(Messages.TRADER_RENAMED.toString().replace("%name%", text));
			       }
			       return PromptResponse.close();
		       })
		       .open();
	}

}
