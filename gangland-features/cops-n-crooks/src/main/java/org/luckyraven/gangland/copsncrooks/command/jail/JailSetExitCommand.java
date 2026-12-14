package org.luckyraven.gangland.copsncrooks.command.jail;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.jail.JailExitService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.Map;

/**
 * Sets a jail exit location:
 * <ul>
 *   <li>{@code /glw jail setexit} — sets the global (universal) exit used by every jail that has no specific exit.</li>
 *   <li>{@code /glw jail setexit <jailId>} — sets the exit for that specific jail, overriding the global.</li>
 * </ul>
 * Players released from a jail resolve their teleport in this order: per-jail exit → global exit → configured
 * fallback waypoint → any waypoint → release on the spot.
 */
@CustomLog
class JailSetExitCommand extends SubArgument {

	private final JavaPlugin        plugin;
	private final Tree<Argument>  tree;
	private final JailRegistry    jailRegistry;
	private final JailExitService jailExitService;
	private final CommandMessages commandMessages;
	private final StationRegistry stations;
	private final CopSpawnManager copSpawnManager;
	private final JailVolumes     jailVolumes;

	protected JailSetExitCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, JailRegistry jailRegistry,
	                             JailExitService jailExitService, CommandMessages commandMessages,
	                             StationRegistry stations, CopSpawnManager copSpawnManager,
	                             JailVolumes jailVolumes) {
		super(plugin, "setexit", tree, parent);

		this.plugin          = plugin;
		this.tree            = tree;
		this.jailRegistry    = jailRegistry;
		this.jailExitService = jailExitService;
		this.commandMessages = commandMessages;
		this.stations        = stations;
		this.copSpawnManager = copSpawnManager;
		this.jailVolumes     = jailVolumes;

		specificJail();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		// No-arg form: set the global/universal exit.
		return (argument, sender, args) -> {
			if (!(sender instanceof Player player)) {
				sender.sendMessage(commandMessages.format(CommandMessages.Key.NOT_PLAYER, Map.of()));
				return;
			}

			jailExitService.setGlobalExit(player.getLocation());
			sender.sendMessage(commandMessages.format(CommandMessages.Key.JAIL_EXIT_SET_GLOBAL, Map.of()));
		};
	}

	private void specificJail() {
		Argument jailIdArg = new OptionalArgument(plugin, tree, (argument, sender, args) -> {
			if (!(sender instanceof Player player)) {
				sender.sendMessage(commandMessages.format(CommandMessages.Key.NOT_PLAYER, Map.of()));
				return;
			}

			String rawId = args[2];
			// a non-numeric id is a bad operand, not an unknown jail
			Integer jailId = CommandMessages.parseId(commandMessages, sender, rawId);
			if (jailId == null) {
				return;
			}

			Jail jail = jailRegistry.getJail(jailId);
			if (jail == null) {
				sender.sendMessage(commandMessages.format(CommandMessages.Key.JAIL_UNKNOWN, Map.of("id", rawId)));
				return;
			}

			Location location = player.getLocation();
			jailExitService.setExit(jailId, location);

			sender.sendMessage(commandMessages.format(CommandMessages.Key.JAIL_EXIT_SET,
                                                      Map.of("id", String.valueOf(jailId))));
			placeSpawners(player, jailId, location);
		}, sender -> {
			List<String> ids = new ArrayList<>();
			for (Jail jail : jailRegistry.getCells()) ids.add(String.valueOf(jail.getId()));
			return ids;
		});

		this.addSubArgument(jailIdArg);
	}

	/** 0.23.2 (D-08): the first station linked to the jail that has no spawner gets two beside the exit. */
	private void placeSpawners(Player player, int jailId, Location exit) {
		Station station = stations.all().stream()
				.filter(candidate -> Integer.valueOf(jailId).equals(candidate.getJailId()))
				.filter(candidate -> copSpawnManager.spawnersOf(candidate.getId()).isEmpty())
				.min(Comparator.comparingInt(Station::getId)).orElse(null);
		if (station == null) return;

		List<String> at = new ArrayList<>();
		for (int side = -1; side <= 1; side += 2) {
			Location spot = spot(exit, side);
			copSpawnManager.setSpawnerLocation(spot);
			copSpawnManager.assignStation(copSpawnManager.ID, station.getId());
			at.add(spot.getBlockX() + "," + spot.getBlockY() + "," + spot.getBlockZ());
		}

		player.sendMessage(commandMessages.format(CommandMessages.Key.JAIL_EXIT_SPAWNERS,
		                                          Map.of("count", "2", "station", station.getName())));
		log.debug("EXIT_SPAWNERS jail={} station={} placed={} at={}", jailId, station.getId(), 2, String.join(";", at));
	}

	/** Two blocks to the exit's left or right (offsets rounded), nearest standable level, never inside a CELLS volume. */
	private Location spot(Location exit, int side) {
		World world = exit.getWorld();
		if (world == null) return exit.clone();

		double yaw = Math.toRadians(exit.getYaw());
		int dx = (int) Math.round(side * 2 * -Math.cos(yaw));
		int dz = (int) Math.round(side * 2 * -Math.sin(yaw));
		int x  = exit.getBlockX() + dx;
		int z  = exit.getBlockZ() + dz;

		for (int dy : new int[]{0, 1, -1, 2, -2}) {
			int y = exit.getBlockY() + dy;
			if (!standable(world, x, y, z)) continue;

			Location candidate = exit.clone().add(dx, dy, dz);
			if (!inAnyCells(candidate)) return candidate;
		}
		return exit.clone();
	}

	private boolean standable(World world, int x, int y, int z) {
		return world.getBlockAt(x, y, z).isPassable() && world.getBlockAt(x, y + 1, z).isPassable()
				&& !world.getBlockAt(x, y - 1, z).isPassable();
	}

	private boolean inAnyCells(Location at) {
		for (Jail jail : jailRegistry.getCells()) {
			if (jailVolumes.contains(jail.getId(), JailVolumes.Part.CELLS, at)) return true;
		}
		return false;
	}
}
