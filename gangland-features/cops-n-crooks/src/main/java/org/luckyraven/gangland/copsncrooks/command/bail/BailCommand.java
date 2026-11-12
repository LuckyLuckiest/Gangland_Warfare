package org.luckyraven.gangland.copsncrooks.command.bail;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailResult;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * {@code /glw bail <player>}: pay the bail of a jailed friend from your own wallet.
 *
 * @since 0.22.0
 */
@CommandHandler
public final class BailCommand extends Command {

	private final BailService       bailService;
	private final DetainmentService detainmentService;
	private final CommandMessages   messages;

	public BailCommand(JavaPlugin plugin, BailService bailService, DetainmentService detainmentService,
	                   CommandMessages messages) {
		super(plugin, "bail", false);

		this.bailService       = bailService;
		this.detainmentService = detainmentService;
		this.messages          = messages;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("bail"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();
		getHelpInfo().addAll(list);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender sender, String[] arguments) {
		sender.sendMessage(messages.usage("/glw bail <player>"));
	}

	@Override
	protected void initializeArguments() {
		getArgument().addSubArgument(getPlayerArg());
	}

	private Argument getPlayerArg() {
		return new OptionalArgument(getPlugin(), getArgumentTree(),
		                            (argument, sender, args) -> pay(sender, args[1]),
		                            sender -> completions());
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Bail");
	}

	/** The command's work: pays the bail of the online player named {@code targetName} and answers both sides. */
	void pay(CommandSender sender, String targetName) {
		if (!(sender instanceof Player payer)) {
			sender.sendMessage(messages.format(CommandMessages.Key.NOT_PLAYER, Map.of()));
			return;
		}

		Player target = Bukkit.getPlayerExact(targetName);
		if (target == null) {
			refuse(payer, CommandMessages.Key.PLAYER_NOT_FOUND, Map.of("player", targetName));
			return;
		}

		// the quote is read before the charge: a successful release deletes the row the price is computed from
		double cost   = bailService.computeCost(target);
		String price  = String.format(Locale.ROOT, "%,d", Math.round(cost));
		String symbol = Objects.toString(Settings.getMoneySymbol(), ""); // Map.of rejects nulls
		String name   = target.getName();

		BailResult result = bailService.tryPayBailFor(payer, target);
		switch (result) {
			case SUCCESS:
				payer.sendMessage(messages.format(CommandMessages.Key.BAIL_PAID,
				                                  Map.of("target", name, "cost", price, "money_symbol", symbol)));
				target.sendMessage(messages.format(CommandMessages.Key.BAIL_RECEIVED, Map.of("payer", payer.getName())));
				break;
			case SELF:
				refuse(payer, CommandMessages.Key.BAIL_SELF, Map.of());
				break;
			case TARGET_NOT_JAILED:
			case NOT_JAILED:
				refuse(payer, CommandMessages.Key.BAIL_TARGET_NOT_JAILED, Map.of("target", name));
				break;
			case TARGET_OFFLINE:
				refuse(payer, CommandMessages.Key.PLAYER_NOT_FOUND, Map.of("player", targetName));
				break;
			case PAYER_RESTRAINED:
				refuse(payer, CommandMessages.Key.BAIL_PAYER_RESTRAINED, Map.of());
				break;
			case COOLDOWN:
				refuse(payer, CommandMessages.Key.BAIL_COOLDOWN, Map.of());
				break;
			case TARGET_CAP:
				refuse(payer, CommandMessages.Key.BAIL_TARGET_CAP, Map.of("target", name));
				break;
			case INSUFFICIENT_FUNDS:
				refuse(payer, CommandMessages.Key.BAIL_INSUFFICIENT_FUNDS, Map.of("cost", price, "money_symbol", symbol));
				break;
			case ECONOMY_ERROR:
				refuse(payer, CommandMessages.Key.BAIL_ECONOMY_ERROR, Map.of());
				break;
			case DISABLED:
				refuse(payer, CommandMessages.Key.BAIL_DISABLED, Map.of());
				break;
			default:
				break;
		}
	}

	/** Answers the payer alone with the line for {@code key}; the friend is never told about a refusal. */
	private void refuse(Player payer, CommandMessages.Key key, Map<String, String> values) {
		payer.sendMessage(messages.format(key, values));
	}

	/** Tab completion: the names of the online players that are JAILED. */
	List<String> completions() {
		return Bukkit.getOnlinePlayers()
				.stream()
				.filter(detainmentService::isJailed)
				.map(Player::getName)
				.toList();
	}
}
