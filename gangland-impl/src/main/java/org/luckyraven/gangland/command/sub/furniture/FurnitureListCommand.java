package org.luckyraven.gangland.command.sub.furniture;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.sub.permissions.PermissionsCommand;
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

/**
 * {@code /glw furniture list [page]}: every saved piece, for the console and players, with its short id, model, world,
 * block coordinates and state, so staff can remove any one of them by id from anywhere.
 */
class FurnitureListCommand extends SubArgument {

	/** Characters of the UUID a line shows and the id completes to. */
	static final int SHORT_ID = 8;

	private final JavaPlugin       gangland;
	private final Tree<Argument>   tree;
	private final FurnitureService service;
	private final ModelService     models;

	FurnitureListCommand(JavaPlugin gangland, Tree<Argument> tree, Argument parent, FurnitureService service,
	                     ModelService models) {
		super(gangland, "list", tree, parent);

		this.gangland = gangland;
		this.tree     = tree;
		this.service  = service;
		this.models   = models;

		addPage();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> send(sender, 1);
	}

	private void addPage() {
		Argument page = new OptionalArgument(gangland, tree,
		                                     (argument, sender, args) -> send(sender,
		                                                                      PermissionsCommand.parsePage(args[2])),
		                                     sender -> List.of("[page]"));

		this.addSubArgument(page);
	}

	private void send(CommandSender sender, int page) {
		List<Furniture> pieces = List.copyOf(service.all());

		if (pieces.isEmpty()) {
			sender.sendMessage(Messages.FURNITURE_LIST_EMPTY.toString());
			return;
		}

		int size = PermissionsCommand.PAGE_SIZE;
		int max  = (pieces.size() + size - 1) / size;
		if (page < 1 || page > max) {
			sender.sendMessage(Messages.PERMISSION_PAGE_OUT_OF_RANGE.toString()
					                   .replace("%page%", String.valueOf(page))
					                   .replace("%max%", String.valueOf(max)));
			return;
		}

		PermissionsCommand.sendHeader(sender, "Furniture", page, max);

		int end = Math.min(page * size, pieces.size());
		for (Furniture piece : pieces.subList((page - 1) * size, end)) {
			sender.sendMessage(line(piece, shortId(piece), service, models));
		}
	}

	static String shortId(Furniture piece) {
		return piece.id().toString().substring(0, SHORT_ID);
	}

	/** One list line; {@code id} is the short id in the list, the full one where short ids could collide. */
	static String line(Furniture piece, String id, FurnitureService service, ModelService models) {
		return where(Messages.FURNITURE_LIST_LINE.toString(), piece).replace("%id%", id)
		                                                            .replace("%state%", state(piece, service, models));
	}

	/** Fills {@code %model% %world% %x% %y% %z%}: the world's name, or the words for a world that is not loaded. */
	static String where(String message, Furniture piece) {
		World world = Bukkit.getWorld(piece.world());
		String name = world == null ? Messages.FURNITURE_STATE_WORLD_NOT_LOADED.toString() : world.getName();

		return message.replace("%model%", piece.modelId())
		              .replace("%world%", name)
		              .replace("%x%", String.valueOf((int) Math.floor(piece.x())))
		              .replace("%y%", String.valueOf((int) Math.floor(piece.y())))
		              .replace("%z%", String.valueOf((int) Math.floor(piece.z())));
	}

	private static String state(Furniture piece, FurnitureService service, ModelService models) {
		if (service.isDrawn(piece.id())) return Messages.FURNITURE_STATE_DRAWN.toString();
		if (Bukkit.getWorld(piece.world()) == null) return Messages.FURNITURE_STATE_WORLD_NOT_LOADED.toString();
		if (!models.has(piece.modelId())) return Messages.FURNITURE_STATE_MODEL_MISSING.toString();
		return Messages.FURNITURE_STATE_NOT_DRAWN.toString();
	}

}
