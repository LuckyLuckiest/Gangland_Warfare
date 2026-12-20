package org.luckyraven.gangland.command.sub.furniture;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.file.configuration.ModelsFile;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.model.furniture.FurnitureService;

import java.util.List;
import java.util.Map;

/**
 * Staff commands over Keystone's {@link FurnitureService}: Gangland holds no furniture logic of its own, only the
 * two verbs that place and remove a piece.
 */
@CommandHandler
public final class FurnitureCommand extends Command {

	private final FurnitureService service;
	private final ModelsFile       modelsFile;

	public FurnitureCommand(JavaPlugin gangland, FurnitureService service, ModelsFile modelsFile) {
		super(gangland, "furniture", true);

		this.service    = service;
		this.modelsFile = modelsFile;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("furniture"))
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
		Argument place  = new FurniturePlaceCommand(getPlugin(), getArgumentTree(), getArgument(), service, modelsFile);
		Argument remove = new FurnitureRemoveCommand(getPlugin(), getArgumentTree(), getArgument(), service);

		getArgument().addAllSubArguments(List.of(place, remove));
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Furniture");
	}

}
