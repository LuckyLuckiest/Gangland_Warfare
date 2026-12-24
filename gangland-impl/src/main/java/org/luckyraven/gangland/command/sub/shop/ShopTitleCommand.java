package org.luckyraven.gangland.command.sub.shop;

import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.keystone.shop.ShopDefinition;
import org.luckyraven.keystone.shop.ShopRegistry;
import org.luckyraven.gangland.util.GanglandChatUtil;

import java.util.ArrayList;
import java.util.Locale;

class ShopTitleCommand extends SubArgument {

	private final JavaPlugin       gangland;
	private final Tree<Argument> tree;
	private final ShopRegistry   shopRegistry;
	private final TextPrompts    prompts;

	protected ShopTitleCommand(JavaPlugin gangland, Tree<Argument> tree, Argument parent, ShopRegistry shopRegistry,
	                           TextPrompts prompts) {
		super(gangland, "title", tree, parent);

		this.gangland     = gangland;
		this.tree         = tree;
		this.shopRegistry = shopRegistry;
		this.prompts      = prompts;

		registerArguments();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> sender.sendMessage(
				GanglandChatUtil.setArguments(Messages.ARGUMENTS_MISSING.toString(), "<key>"));
	}

	private void registerArguments() {
		Argument keyArg = new OptionalArgument(gangland, tree, (argument, sender, args) -> {
			if (!(sender instanceof Player player)) {
				sender.sendMessage(Messages.SHOP_ONLY_PLAYERS.toString());
				return;
			}

			String         raw = args[2].toLowerCase(Locale.ROOT);
			ShopDefinition def = shopRegistry.get(raw);
			if (def == null) {
				player.sendMessage(Messages.SHOP_NOT_DEFINED.toString().replace("%shop%", raw));
				return;
			}

			openTitleAnvil(player, def);
		}, sender -> new ArrayList<>(shopRegistry.keys()));

		this.addSubArgument(keyArg);
	}

	private void openTitleAnvil(Player admin, ShopDefinition def) {
		prompts.prompt(admin)
		       .title("Shop Title")
		       .icon(new ItemStack(Material.NAME_TAG))
		       .initialText(def.getTitle())
		       .onSubmit((who, text) -> {
			       if (text.isBlank()) {
				       admin.sendMessage(Messages.SHOP_TITLE_EMPTY.toString());
				       return PromptResponse.keepOpen();
			       }

			       // saved whole, so from the shop as it is now: it may have been edited since the question
			       ShopDefinition now = shopRegistry.get(def.getKey());
			       if (now == null) {
				       admin.sendMessage(Messages.SHOP_NOT_DEFINED.toString().replace("%shop%", def.getKey()));
				       return PromptResponse.close();
			       }

			       shopRegistry.save(now.withTitle(text));
			       admin.sendMessage(Messages.SHOP_TITLE_SET.toString()
			                                                .replace("%shop%", def.getKey())
			                                                .replace("%title%", text));
			       return PromptResponse.close();
		       })
		       .open();
	}

}
