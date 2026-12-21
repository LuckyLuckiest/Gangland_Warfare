package org.luckyraven.gangland.command.sub.furniture;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.model.furniture.Furniture;
import org.luckyraven.keystone.model.furniture.FurnitureService;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.List;
import java.util.Locale;

/**
 * {@code /glw furniture remove [id]}: with no id, takes away the piece nearest to the player within three blocks; with
 * an id (the full UUID or a unique prefix of at least four characters, as {@code list} shows it), takes away that piece
 * from anywhere, console included, even when its world is not loaded. Keystone stands up a player sitting on it.
 */
class FurnitureRemoveCommand extends SubArgument {

	private static final double RADIUS     = 3;
	private static final int    MIN_PREFIX = 4;

	private final JavaPlugin       gangland;
	private final Tree<Argument>   tree;
	private final FurnitureService service;
	private final ModelService     models;

	FurnitureRemoveCommand(JavaPlugin gangland, Tree<Argument> tree, Argument parent, FurnitureService service,
	                       ModelService models) {
		super(gangland, "remove", tree, parent);

		this.gangland = gangland;
		this.tree     = tree;
		this.service  = service;
		this.models   = models;

		addId();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			if (!(sender instanceof Player player)) {
				sender.sendMessage(Messages.NOT_PLAYER.toString());
				return;
			}

			service.removeNearest(player.getLocation(), RADIUS).ifPresentOrElse(
					furniture -> player.sendMessage(removed(furniture)),
					() -> player.sendMessage(Messages.FURNITURE_NOTHING_NEAR.toString()));
		};
	}

	private void addId() {
		Argument id = new OptionalArgument(gangland, tree, (argument, sender, args) -> removeById(sender, args[2]),
		                                   sender -> service.all().stream().map(FurnitureListCommand::shortId).toList());

		this.addSubArgument(id);
	}

	private void removeById(CommandSender sender, String raw) {
		String prefix = raw.toLowerCase(Locale.ROOT);

		if (prefix.length() < MIN_PREFIX) {
			sender.sendMessage(Messages.FURNITURE_ID_TOO_SHORT.toString());
			return;
		}

		List<Furniture> matches = service.all()
				.stream()
				.filter(piece -> piece.id().toString().startsWith(prefix))
				.toList();

		if (matches.isEmpty()) {
			sender.sendMessage(Messages.FURNITURE_ID_UNKNOWN.toString().replace("%id%", raw));
			return;
		}

		if (matches.size() > 1) {
			// two pieces can share the short id, so the full ids are what tells them apart
			sender.sendMessage(Messages.FURNITURE_ID_AMBIGUOUS.toString().replace("%id%", raw));
			for (Furniture piece : matches)
				sender.sendMessage(FurnitureListCommand.line(piece, piece.id().toString(), service, models));
			return;
		}

		service.remove(matches.get(0).id()).ifPresentOrElse(
				furniture -> sender.sendMessage(removed(furniture)),
				() -> sender.sendMessage(Messages.FURNITURE_ID_UNKNOWN.toString().replace("%id%", raw)));
	}

	private static String removed(Furniture furniture) {
		return FurnitureListCommand.where(Messages.FURNITURE_REMOVED.toString(), furniture);
	}

}
