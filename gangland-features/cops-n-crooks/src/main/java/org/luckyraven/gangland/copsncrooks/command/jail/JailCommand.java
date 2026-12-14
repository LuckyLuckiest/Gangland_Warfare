package org.luckyraven.gangland.copsncrooks.command.jail;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.integration.detainment.DetainmentSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailExitService;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelections;
import org.luckyraven.keystone.bean.command.CommandHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@CommandHandler
public final class JailCommand extends Command {

	private final JailService        jailService;
	private final JailRegistry       jailRegistry;
	private final DetainmentService  detainmentService;
	private final DetainmentRegistry detainmentRegistry;
	private final JailIntakeService  jailIntakeService;
	private final ReleasePipeline    releasePipeline;
	private final JailExitService    jailExitService;
	private final DetainmentSettings detainmentSettings;
	private final CommandMessages    commandMessages;
	private final JailVolumes        jailVolumes;
	private final SetupSelections    setupSelections;
	private final JailMessages       jailMessages;
	private final StationRegistry    stations;
	private final CopSpawnManager    copSpawnManager;

	public JailCommand(JavaPlugin plugin,
	                   JailService jailService,
	                   JailRegistry jailRegistry,
	                   DetainmentService detainmentService,
	                   DetainmentRegistry detainmentRegistry,
	                   JailIntakeService jailIntakeService,
	                   ReleasePipeline releasePipeline,
	                   JailExitService jailExitService,
	                   DetainmentSettings detainmentSettings,
	                   CommandMessages commandMessages,
	                   JailVolumes jailVolumes,
	                   SetupSelections setupSelections,
	                   JailMessages jailMessages,
	                   StationRegistry stations,
	                   CopSpawnManager copSpawnManager) {
		super(plugin, "jail", false);

		this.jailService        = jailService;
		this.jailRegistry       = jailRegistry;
		this.detainmentService  = detainmentService;
		this.detainmentRegistry = detainmentRegistry;
		this.jailIntakeService  = jailIntakeService;
		this.releasePipeline    = releasePipeline;
		this.jailExitService    = jailExitService;
		this.detainmentSettings = detainmentSettings;
		this.commandMessages    = commandMessages;
		this.jailVolumes        = jailVolumes;
		this.setupSelections    = setupSelections;
		this.jailMessages       = jailMessages;
		this.stations           = stations;
		this.copSpawnManager    = copSpawnManager;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("jail"))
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
		Argument createArg = new JailCreateCommand(getPlugin(), getArgumentTree(), getArgument(), jailService,
		                                           jailRegistry, detainmentSettings, commandMessages);
		Argument removeArg = new JailRemoveCommand(getPlugin(), getArgumentTree(), getArgument(), jailService,
		                                           jailRegistry, commandMessages, jailVolumes, jailExitService,
		                                           stations);
		Argument playerArg = new JailThrowCommand(getPlugin(), getArgumentTree(), getArgument(), detainmentService,
		                                          detainmentRegistry, jailIntakeService, commandMessages);
		Argument releaseArg = new JailReleaseCommand(getPlugin(), getArgumentTree(), getArgument(),
		                                             detainmentService, releasePipeline, commandMessages);
		Argument listArg     = new JailListCommand(getPlugin(), getArgumentTree(), getArgument(), jailRegistry,
		                                           commandMessages);
		Argument infoArg     = new JailInfoCommand(getPlugin(), getArgumentTree(), getArgument(), jailRegistry,
		                                           commandMessages, jailVolumes, jailMessages);
		Argument teleportArg = new JailTeleportCommand(getPlugin(), getArgumentTree(), getArgument(), jailRegistry,
		                                               commandMessages);
		Argument setExitArg = new JailSetExitCommand(getPlugin(), getArgumentTree(), getArgument(), jailRegistry,
		                                             jailExitService, commandMessages, stations, copSpawnManager,
		                                             jailVolumes);
		Argument volumeArg = new JailVolumeCommand(getPlugin(), getArgumentTree(), getArgument(), jailRegistry,
		                                           jailVolumes, setupSelections, jailMessages);

		List<Argument> arguments = new ArrayList<>();

		arguments.add(createArg);
		arguments.add(removeArg);
		arguments.add(playerArg);
		arguments.add(releaseArg);
		arguments.add(listArg);
		arguments.add(infoArg);
		arguments.add(teleportArg);
		arguments.add(setExitArg);
		arguments.add(volumeArg);

		getArgument().addAllSubArguments(arguments);
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Jail");
	}
}
