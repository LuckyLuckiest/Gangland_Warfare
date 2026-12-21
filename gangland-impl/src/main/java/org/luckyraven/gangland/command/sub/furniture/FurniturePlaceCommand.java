package org.luckyraven.gangland.command.sub.furniture;

import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.ModelsFile;
import org.luckyraven.gangland.util.GanglandChatUtil;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.model.furniture.Furniture;
import org.luckyraven.keystone.model.furniture.FurnitureService;
import org.luckyraven.keystone.result.Result;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.List;

/** {@code /glw furniture place <model>}: puts the model on the block the player looks at, facing the player. */
class FurniturePlaceCommand extends SubArgument {

	private static final double REACH = 5;

	private final JavaPlugin       gangland;
	private final Tree<Argument>   tree;
	private final FurnitureService service;
	private final ModelsFile       modelsFile;

	FurniturePlaceCommand(JavaPlugin gangland, Tree<Argument> tree, Argument parent, FurnitureService service,
	                      ModelsFile modelsFile) {
		super(gangland, "place", tree, parent);

		this.gangland   = gangland;
		this.tree       = tree;
		this.service    = service;
		this.modelsFile = modelsFile;

		addModel();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> sender.sendMessage(
				GanglandChatUtil.setArguments(Messages.ARGUMENTS_MISSING.toString(), "<model>"));
	}

	private void addModel() {
		Argument model = new OptionalArgument(gangland, tree, (argument, sender, args) -> {
			if (!(sender instanceof Player player)) {
				sender.sendMessage(Messages.NOT_PLAYER.toString());
				return;
			}

			String modelId = args[2];

			Location spot = FurnitureService.spotLookedAt(player, REACH).orElse(null);
			if (spot == null) {
				player.sendMessage(Messages.FURNITURE_LOOK_AT_BLOCK.toString());
				return;
			}

			Result<Furniture> result = service.place(modelId, spot,
			                                         FurnitureService.facingYaw(player.getLocation().getYaw()));

			if (result.isOk()) {
				player.sendMessage(Messages.FURNITURE_PLACED.toString().replace("%model%", modelId));
				return;
			}

			player.sendMessage(failure(result.faultOpt().map(Fault::code).orElse("")).replace("%model%", modelId));
		}, sender -> List.copyOf(modelsFile.ids()));

		this.addSubArgument(model);
	}

	private static String failure(String code) {
		return switch (code) {
			case "model.unknown" -> Messages.FURNITURE_UNKNOWN_MODEL.toString();
			case "model.display.unavailable" -> Messages.FURNITURE_UNSUPPORTED.toString();
			default -> Messages.FURNITURE_PLACE_FAILED.toString();
		};
	}

}
