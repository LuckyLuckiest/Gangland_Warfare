package org.luckyraven.gangland.copsncrooks.command.cuff;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.keystone.bean.command.CommandHandler;

import java.util.Map;

@CommandHandler
public final class CuffCommand extends Command {

	private final DetainmentService detainmentService;
	private final TransitService    transitService;
	private final TransportService  transportService;
	private final CommandMessages   commandMessages;

	public CuffCommand(JavaPlugin plugin, DetainmentService detainmentService, TransitService transitService,
	                   TransportService transportService, CommandMessages commandMessages) {
		super(plugin, "cuff", false);

		this.detainmentService = detainmentService;
		this.transitService    = transitService;
		this.transportService  = transportService;
		this.commandMessages   = commandMessages;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("cuff"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();
		getHelpInfo().addAll(list);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender commandSender, String[] arguments) {
		commandSender.sendMessage(commandMessages.usage("/glw cuff <player>"));
	}

	@Override
	protected void initializeArguments() {
		Argument playerArg = getPlayerArg();

		getArgument().addSubArgument(playerArg);
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Cuff");
	}

	/** The shipped cuff, as a method the tests can call; 0.23.2 adds the transit (TDD skeleton: not yet). */
	public void cuff(CommandSender sender, String playerStr) {
		Player target = Bukkit.getPlayer(playerStr);

		if (target == null) {
			sender.sendMessage(commandMessages.format(CommandMessages.Key.PLAYER_NOT_FOUND,
			                                          Map.of("player", playerStr)));
			return;
		}

		if (detainmentService.isHandcuffed(target)) {
			sender.sendMessage(commandMessages.format(CommandMessages.Key.CUFF_ALREADY_CUFFED, Map.of()));
			return;
		}

		detainmentService.handcuff(target);

		sender.sendMessage(commandMessages.format(CommandMessages.Key.CUFF_HANDCUFFED,
		                                          Map.of("target", target.getName())));
	}

	private Argument getPlayerArg() {
		return new OptionalArgument(getPlugin(), getArgumentTree(), (argument, sender, args) -> {
			cuff(sender, args[1]);
		}, sender -> Bukkit.getOnlinePlayers()
				.stream().filter(player -> !detainmentService.isHandcuffed(player)).map(Player::getName).toList());
	}
}
