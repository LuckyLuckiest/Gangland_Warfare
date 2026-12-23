package org.luckyraven.gangland.gadget.command;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.gadget.car.garage.Garage;
import org.luckyraven.gangland.gadget.car.garage.GarageMechanics;
import org.luckyraven.gangland.gadget.car.garage.GarageMenu;
import org.luckyraven.gangland.gadget.car.garage.GarageRegistry;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.util.GanglandChatUtil;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * {@code /glw garage pos1 | pos2 | create <name> | mechanic <name> | remove <name> | list | tp <name>}: the admin's
 * tools for a garage. The corners are taken at his feet and kept until he creates a garage or the server stops.
 *
 * <p>{@code /glw garage open} opens the menu of the garage the player stands in, as its mechanic does.
 *
 * @since 0.24.0
 */
@CustomLog
@CommandHandler
public final class GarageCommand extends Command {

	private final GarageRegistry  garages;
	private final GarageMechanics mechanics;
	private final GarageMenu      menu;
	private final GarageMessages  messages;

	private final Map<UUID, Location> firstCorners  = new HashMap<>();
	private final Map<UUID, Location> secondCorners = new HashMap<>();

	public GarageCommand(JavaPlugin plugin, GarageRegistry garages, GarageMechanics mechanics,
	                     GarageMenu menu, GarageMessages messages) {
		super(plugin, "garage", true);

		this.garages   = garages;
		this.mechanics = mechanics;
		this.menu      = menu;
		this.messages  = messages;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("garage"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();

		getHelpInfo().addAll(list);
	}

	/**
	 * {@code open} is the one word a player may use without the admin's {@code gangland.command.garage}: with Citizens it
	 * needs its own permission only, and without Citizens, when no mechanic can be clicked, none.
	 */
	@Override
	public void runExecute(String commandPrefix, CommandSender sender, String[] args) {
		if (args.length != 2 || !args[1].equalsIgnoreCase("open") || !(sender instanceof Player player)) {
			super.runExecute(commandPrefix, sender, args);
		} else if (NpcSupport.available() && !player.hasPermission(getPermission() + ".open")) {
			player.sendMessage(Messages.COMMAND_NO_PERM.toString());
		} else {
			open(player);
		}
	}

	@Override
	protected void onExecute(Argument argument, CommandSender commandSender, String[] arguments) {
		help(commandSender, 1);
	}

	@Override
	protected void initializeArguments() {
		getArgument().addAllSubArguments(List.of(
				node("pos1", (argument, sender, args) -> corner((Player) sender, 1, firstCorners)),
				node("pos2", (argument, sender, args) -> corner((Player) sender, 2, secondCorners)),
				named("create", false, this::create),
				named("mechanic", true, onGarage(this::mechanic)),
				named("remove", true, onGarage(this::remove)),
				node("list", (argument, sender, args) -> list(sender)),
				node("open", (argument, sender, args) -> open((Player) sender)),
				named("tp", true, onGarage(this::teleport))));
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Garage");
	}

	/** {@code /glw garage <word>} with the permission {@code gangland.command.garage.<word>}. */
	private Argument node(String word, TriConsumer<Argument, CommandSender, String[]> action) {
		return new Argument(getPlugin(), new String[]{word}, getArgumentTree(), action, getPermission() + "." + word);
	}

	/** {@code /glw garage <word> <name>}; {@code complete} offers the names of the garages there are. */
	private Argument named(String word, boolean complete, BiConsumer<Player, String> action) {
		Argument node = node(word, (argument, sender, args) -> sender.sendMessage(
				GanglandChatUtil.setArguments(Messages.ARGUMENTS_MISSING.toString(), "<name>")));
		node.addSubArgument(new OptionalArgument(
				getPlugin(), getArgumentTree(), (argument, sender, args) -> action.accept((Player) sender, args[2]),
				sender -> complete ? garages.all().stream().map(Garage::name).toList() : List.of("<name>")));
		return node;
	}

	/** Looks the named garage up first; an unknown name is told and nothing else happens. */
	private BiConsumer<Player, String> onGarage(BiConsumer<Player, Garage> action) {
		return (admin, name) -> {
			Garage garage = garages.get(name);
			if (garage == null) admin.sendMessage(messages.unknownGarage(name));
			else action.accept(admin, garage);
		};
	}

	private void corner(Player admin, int number, Map<UUID, Location> corners) {
		Location at = admin.getLocation();
		corners.put(admin.getUniqueId(), at);
		log.debug("CAR_EVENT garage corner {} corner={} at={},{},{}", admin.getName(), number, at.getBlockX(),
		          at.getBlockY(), at.getBlockZ());
		admin.sendMessage(messages.cornerSet(number, at.getBlockX(), at.getBlockY(), at.getBlockZ()));
	}

	private void create(Player admin, String name) {
		Location first  = firstCorners.get(admin.getUniqueId());
		Location second = secondCorners.get(admin.getUniqueId());
		if (first == null || second == null) {
			admin.sendMessage(messages.cornersMissing());
			return;
		}
		if (!first.getWorld().equals(second.getWorld())) {
			admin.sendMessage(messages.cornersInTwoWorlds());
			return;
		}
		Garage taken = garages.get(name);
		if (taken != null) {
			admin.sendMessage(messages.garageNameTaken(taken.name()));
			return;
		}

		Garage garage = garages.create(name, first, second);
		firstCorners.remove(admin.getUniqueId());
		secondCorners.remove(admin.getUniqueId());
		log.debug("CAR_EVENT garage create {} garage={} id={} world={} box={},{},{}..{},{},{}", admin.getName(),
		          garage.name(), garage.id(), garage.world(), garage.box().minX(), garage.box().minY(),
		          garage.box().minZ(), garage.box().maxX(), garage.box().maxY(), garage.box().maxZ());
		admin.sendMessage(messages.garageCreated(garage.name()));
	}

	private void mechanic(Player admin, Garage garage) {
		Location at = admin.getLocation();
		if (!garage.contains(at)) {
			admin.sendMessage(messages.mechanicOutside(garage.name()));
			return;
		}

		boolean standing = mechanics.place(garages.placeMechanic(garage, at));
		log.debug("CAR_EVENT garage mechanic {} garage={} standing={}", admin.getName(), garage.name(), standing);
		admin.sendMessage(standing ? messages.mechanicPlaced(garage.name())
		                           : messages.mechanicWithoutCitizens(garage.name()));
	}

	private void remove(Player admin, Garage garage) {
		mechanics.remove(garage);
		garages.remove(garage);
		log.debug("CAR_EVENT garage remove {} garage={} id={}", admin.getName(), garage.name(), garage.id());
		admin.sendMessage(messages.garageRemoved(garage.name()));
	}

	private void list(CommandSender sender) {
		List<Garage> all = garages.all();
		if (all.isEmpty()) sender.sendMessage(messages.noGarages());
		for (Garage garage : all) sender.sendMessage(messages.garageEntry(garage));
	}

	private void open(Player player) {
		Garage garage = garages.at(player.getLocation());
		if (garage == null) player.sendMessage(messages.notInside());
		else menu.open(player, garage);
	}

	private void teleport(Player admin, Garage garage) {
		Location to = garage.centre();
		if (to == null) {
			admin.sendMessage(messages.garageWorldMissing(garage));
			return;
		}

		to.setYaw(admin.getLocation().getYaw());
		to.setPitch(admin.getLocation().getPitch());
		admin.teleport(to);
		log.debug("CAR_EVENT garage tp {} garage={}", admin.getName(), garage.name());
		admin.sendMessage(messages.garageTeleported(garage.name()));
	}

}
