package org.luckyraven.gangland.copsncrooks.command.jail;

import java.util.Map;
import lombok.CustomLog;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.gangland.copsncrooks.jail.JailExitService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;

@CustomLog
class JailRemoveCommand extends SubArgument {

	private final JavaPlugin       plugin;
	private final Tree<Argument> tree;
	private final JailService    jailService;
	private final JailRegistry   jailRegistry;
	private final CommandMessages commandMessages;
	private final JailVolumes     jailVolumes;
	private final JailExitService jailExitService;
	private final StationRegistry stations;

	protected JailRemoveCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent,
	                            JailService jailService,
	                            JailRegistry jailRegistry, CommandMessages commandMessages,
	                            JailVolumes jailVolumes, JailExitService jailExitService,
	                            StationRegistry stations) {
		super(plugin, "remove", tree, parent);

		this.plugin     = plugin;
		this.tree         = tree;
		this.jailService  = jailService;
		this.jailRegistry = jailRegistry;
		this.commandMessages = commandMessages;
		this.jailVolumes     = jailVolumes;
		this.jailExitService = jailExitService;
		this.stations        = stations;

		idArgument();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			sender.sendMessage(commandMessages.usage("/glw jail remove <id>"));
		};
	}

	private void idArgument() {
		Argument idArg = new OptionalArgument(plugin, tree, (argument, sender, args) -> {
			String idStr = args[2];
			Integer id = CommandMessages.parseId(commandMessages, sender, idStr);
			if (id == null) {
				return;
			}

			if (jailRegistry.getJail(id) == null) {
				sender.sendMessage(commandMessages.format(CommandMessages.Key.JAIL_UNKNOWN, Map.of("id", idStr)));
				return;
			}

			jailService.removeJail(id);

			sender.sendMessage(commandMessages.format(CommandMessages.Key.JAIL_REMOVED,
                                                      Map.of("id", String.valueOf(id))));

				int volumes = jailVolumes.removeAll(id);
				boolean hadExit = jailExitService.hasExit(id);
				jailExitService.removeExit(id);
				int links = 0;
				for (Station station : stations.all()) {
					if (!id.equals(station.getJailId())) continue;

					stations.linkJail(station.getId(), null);
					links++;
				}

				sender.sendMessage(commandMessages.format(CommandMessages.Key.JAIL_REMOVED_CLEANUP,
				                                          Map.of("volumes", String.valueOf(volumes),
				                                                 "links", String.valueOf(links))));
				log.debug("JAIL removed {} volumes={} exit={} links={}", id, volumes, hadExit, links);
		}, sender -> {
			return jailRegistry.getCells()
					.stream().map(jail -> String.valueOf(jail.getId())).toList();
		});

		this.addSubArgument(idArg);
	}
}
