package org.luckyraven.gangland.npcshops.command.banker;

import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.gangland.npcshops.banker.BankerManager;
import org.luckyraven.gangland.npcshops.banker.BankerNpc;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.gangland.file.configuration.Messages;

class BankerEditNameCommand extends SubArgument {

	private static final double TARGET_RANGE = 5D;

	private final JavaPlugin      plugin;
	private final BankerManager bankerManager;
	private final TextPrompts   prompts;

	protected BankerEditNameCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent,
	                                BankerManager bankerManager, TextPrompts prompts) {
		super(plugin, "name", tree, parent);
		this.plugin      = plugin;
		this.bankerManager = bankerManager;
		this.prompts      = prompts;
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			if (!(sender instanceof Player player)) return;

			BankerNpc banker = bankerManager.findTargetedBanker(player, TARGET_RANGE);
			if (banker == null) {
				player.sendMessage(Messages.BANKER_LOOK_AT.toString()
				                                          .replace("%range%", String.valueOf((int) TARGET_RANGE)));
				return;
			}

			openNameAnvil(player, banker);
		};
	}

	private void openNameAnvil(Player admin, BankerNpc banker) {
		String current = banker.getData().getDisplayName();

		prompts.prompt(admin)
		       .title("Banker Name")
		       .icon(new ItemStack(Material.NAME_TAG))
		       .initialText(current == null ? "" : current)
		       .onSubmit((player, text) -> {
			       if (text.isBlank()) {
				       admin.sendMessage(Messages.BANKER_NAME_EMPTY.toString());
				       return PromptResponse.keepOpen();
			       }

			       if (bankerManager.rename(banker.getData().getId(), text)) {
				       admin.sendMessage(Messages.BANKER_RENAMED.toString().replace("%name%", text));
			       }
			       return PromptResponse.close();
		       })
		       .open();
	}

}
