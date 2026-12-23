package org.luckyraven.gangland.command.sub;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.gangland.bootstrap.PeriodicalUpdates;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.file.configuration.ModelsFile;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.diagnostics.Diagnostics;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.gangland.util.GanglandChatUtil;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

@CustomLog
@CommandHandler
public final class ReloadCommand extends Command {

	private final Gangland gangland;

	public ReloadCommand(Gangland gangland) {
		super(gangland, "reload", false, "rl");

		this.gangland = gangland;

		var list = getCommands().entrySet()
				.stream()
				.filter(entry -> entry.getKey().startsWith("reload"))
				.sorted(Map.Entry.comparingByKey())
				.map(Map.Entry::getValue)
				.toList();
		getHelpInfo().addAll(list);
	}

	@Override
	protected void onExecute(Argument argument, CommandSender commandSender, String[] arguments) {
		reloadProcess("", () -> gangland.getReloadPlugin().reload(), true);
	}

	@Override
	protected void initializeArguments() {
		Argument files = new Argument(getPlugin(), new String[]{"files", "file"}, getArgumentTree(),
		                              (argument, sender, args) -> {
										  reloadProcess("files", () -> gangland.getReloadPlugin().filesReload(),
			                                            true);
									  });

		GanglandContext context = gangland.getContext();

		Argument inventory = new Argument(getPlugin(), "inventory", getArgumentTree(), (argument, sender, args) -> {
			reloadProcess("inventory", () -> {
				context.get(PeriodicalUpdates.class).resetCache();
				gangland.getReloadPlugin().inventoryReload();
			}, false);
		});

		Argument models = new Argument(getPlugin(), "models", getArgumentTree(), (argument, sender, args) -> {
			reloadProcess("models", (BooleanSupplier) () -> reloadModels(context), false);
		});

		Argument cleanup = new Argument(getPlugin(), "cleanup", getArgumentTree(), (argument, sender, args) -> {
			reloadProcess("cleanup", () -> {
				context.get(PeriodicalUpdates.class).getCleanupService().forceCleanup();
			}, false);
		});

		List<Argument> arguments = new ArrayList<>();

		arguments.add(files);
		arguments.add(inventory);
		arguments.add(models);
		arguments.add(cleanup);

		getArgument().addAllSubArguments(arguments);
	}

	@Override
	protected void help(CommandSender sender, int page) {
		getHelpInfo().displayHelp(sender, page, "Reload");
	}

	/**
	 * Re-reads models.yml, says how many models are loaded, then one line per fault with its severity, source line, path
	 * and message. False when models.yml did not parse and the old definitions stay in use.
	 */
	private boolean reloadModels(GanglandContext context) {
		String      permission = getPermission();
		ModelsFile  file       = context.get(ModelsFile.class);
		List<Fault> faults;

		try {
			faults = file.reload();
		} catch (IOException exception) {
			// A YAML syntax error: the old definitions stay loaded; snakeyaml's text names the line and column.
			Fault fault = Fault.userError("yaml.parse", exception.getMessage().replaceAll("\\s+", " ").trim())
			                   .cause(exception)
			                   .with("severity", "ERROR")
			                   .with("path", "models.yml")
			                   .build();
			Diagnostics hub = Diagnostics.activeFor(ReloadCommand.class);
			if (hub != null) hub.report(fault);
			GanglandChatUtil.sendToOperators(permission, formatFault(fault));
			GanglandChatUtil.sendToOperators(permission, "&cmodels.yml was not reloaded; the old models stay in use.");
			return false;
		}

		GanglandChatUtil.sendToOperators(permission, String.format("&7Models loaded: &a%d", file.loadedCount()));

		for (Fault fault : faults) GanglandChatUtil.sendToOperators(permission, formatFault(fault));
		return true;
	}

	/** One chat line: severity, then the models.yml line and column when known, then the path and the message. */
	static String formatFault(Fault fault) {
		String severity = fault.context().getOrDefault("severity", "ERROR");
		String colour   = severity.equals("WARNING") ? "&e" : "&c";
		String path     = fault.context().get("path");
		String where    = fault.source() == null ? "" : fault.source() + " ";

		return String.format("%s[%s] %s%s&7: %s", colour, severity, where, path == null ? fault.code() : path,
		                     fault.message());
	}

	private void reloadProcess(String process, Runnable runnable, boolean forceUpdate) {
		reloadProcess(process, () -> {
			runnable.run();
			return true;
		}, forceUpdate);
	}

	/** As above; a body that returns false said why itself, so the completion line is not sent. */
	private void reloadProcess(String process, BooleanSupplier body, boolean forceUpdate) {
		String permission = getPermission();
		String reloading  = String.format("&bReloading&7 the plugin%s%s...", process.isEmpty() ? "" : " ", process);

		GanglandChatUtil.sendToOperators(permission, reloading);

		PeriodicalUpdates updates = forceUpdate
		                            ? gangland.getContext().get(PeriodicalUpdates.class)
		                            : null;

		if (updates == null) {
			runReloadBody(permission, body);
			return;
		}

		// Wait for every async repository upsert to finish before wiping caches and reloading. Otherwise
		// loadAll() in the reload pass can race the pending writes, repopulate caches from stale DB state,
		// and the next auto-save tick then overwrites the fresh DB rows with that stale cache.
		updates.forceUpdate(
				() -> Bukkit.getScheduler().runTask(getPlugin(), () -> runReloadBody(permission, body)));
	}

	private void runReloadBody(String permission, BooleanSupplier body) {
		try {
			if (!body.getAsBoolean()) return;

			String reloadComplete = "&aReload has been completed.";

			GanglandChatUtil.sendToOperators(permission, reloadComplete);
		} catch (Throwable throwable) {
			String reloadIssue = "&cThere was a problem reloading the plugin!";

			GanglandChatUtil.sendToOperators(permission, reloadIssue);
			log.error(throwable.getMessage(), throwable);
		}
	}

}
