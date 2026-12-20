package org.luckyraven.gangland.command.sub.furniture;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.model.furniture.FurnitureService;
import org.luckyraven.keystone.util.TriConsumer;

/** {@code /glw furniture remove}: takes away the piece of furniture nearest to the player, within three blocks. */
class FurnitureRemoveCommand extends SubArgument {

	private static final double RADIUS = 3;

	private final FurnitureService service;

	FurnitureRemoveCommand(JavaPlugin gangland, Tree<Argument> tree, Argument parent, FurnitureService service) {
		super(gangland, "remove", tree, parent);

		this.service = service;
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			Player player = (Player) sender;

			service.removeNearest(player.getLocation(), RADIUS).ifPresentOrElse(
					furniture -> player.sendMessage(
							Messages.FURNITURE_REMOVED.toString().replace("%model%", furniture.modelId())),
					() -> player.sendMessage(Messages.FURNITURE_NOTHING_NEAR.toString()));
		};
	}

}
