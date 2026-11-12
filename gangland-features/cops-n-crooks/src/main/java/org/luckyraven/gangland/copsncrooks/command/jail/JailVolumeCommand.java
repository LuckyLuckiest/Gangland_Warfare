package org.luckyraven.gangland.copsncrooks.command.jail;

import lombok.CustomLog;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes.Part;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelection;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelections;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /glw jail volume <jailId> <part>}: stores the setup-wand selection of the admin as that part of
 * the jail. The selection is only read.
 *
 * @since 0.22.0
 */
@CustomLog
class JailVolumeCommand extends SubArgument {

	private final JavaPlugin      plugin;
	private final Tree<Argument>  tree;
	private final JailRegistry    jails;
	private final JailVolumes     volumes;
	private final SetupSelections selections;
	private final JailMessages    messages;

	protected JailVolumeCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, JailRegistry jails,
	                            JailVolumes volumes, SetupSelections selections, JailMessages messages) {
		super(plugin, "volume", tree, parent);

		this.plugin     = plugin;
		this.tree       = tree;
		this.jails      = jails;
		this.volumes    = volumes;
		this.selections = selections;
		this.messages   = messages;

		this.volumeArguments();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			sender.sendMessage(messages.usage("/glw jail volume <jailId> <part>"));
		};
	}

	private void volumeArguments() {
		OptionalArgument idArg = new OptionalArgument(plugin, tree, action(), sender -> jails.getCells()
				.stream()
				.map(jail -> String.valueOf(jail.getId()))
				.toList());

		OptionalArgument partArg = new OptionalArgument(plugin, tree, (argument, sender, args) -> {
			apply(sender, args[2], args[3]);
		}, sender -> Arrays.stream(Part.values()).map(Part::lower).toList());

		idArg.addSubArgument(partArg);
		this.addSubArgument(idArg);
	}

	/** The whole command once both operands are typed: replies to {@code sender}, saves nothing on a refusal. */
	void apply(CommandSender sender, String rawJailId, String rawPart) {
		if (!(sender instanceof Player admin)) {
			sender.sendMessage(messages.format(JailMessages.Key.NOT_PLAYER, Map.of()));
			return;
		}

		int id;
		try {
			id = Integer.parseInt(rawJailId);
		} catch (NumberFormatException e) {
			sender.sendMessage(messages.format(JailMessages.Key.BAD_ID, Map.of("value", rawJailId)));
			return;
		}

		if (jails.getJail(id) == null) {
			sender.sendMessage(messages.format(JailMessages.Key.UNKNOWN_JAIL, Map.of("id", rawJailId)));
			return;
		}

		Part part;
		try {
			part = Part.valueOf(rawPart.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			sender.sendMessage(messages.format(JailMessages.Key.UNKNOWN_PART, Map.of()));
			return;
		}

		SetupSelection selection = selections.peek(admin.getUniqueId());
		if (selection == null || selection.getPos1() == null || selection.getPos2() == null) {
			sender.sendMessage(messages.format(JailMessages.Key.INCOMPLETE_SELECTION, Map.of()));
			return;
		}

		try {
			volumes.save(id, part, selection.getPos1(), selection.getPos2());
		} catch (IllegalArgumentException e) {
			sender.sendMessage(messages.format(JailMessages.Key.INCOMPLETE_SELECTION, Map.of()));
			return;
		}

		sender.sendMessage(messages.format(JailMessages.Key.VOLUME_SAVED,
		                                   Map.of("part", part.lower(), "id", String.valueOf(id))));
		log.info("JAIL volume {} {}", id, part.lower());
	}
}
