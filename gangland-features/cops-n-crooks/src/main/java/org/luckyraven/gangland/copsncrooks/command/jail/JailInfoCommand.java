package org.luckyraven.gangland.copsncrooks.command.jail;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.GanglandApi;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;

import java.util.List;
import java.util.Map;

class JailInfoCommand extends SubArgument {

	private final JavaPlugin       plugin;
	private final Tree<Argument>   tree;
	private final JailRegistry     jailRegistry;
	private final CommandMessages  messages;
	/** 0.22.0 jail: the volume lines; null = none (the pre-0.22 constructor). */
	private final JailVolumes      volumes;
	private final JailMessages     jailMessages;

	protected JailInfoCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, JailRegistry jailRegistry,
	                          CommandMessages messages) {
		this(plugin, tree, parent, jailRegistry, messages, null, null);
	}

	/** @since 0.22.0 */
	protected JailInfoCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent, JailRegistry jailRegistry,
	                          CommandMessages messages, JailVolumes volumes, JailMessages jailMessages) {
		super(plugin, "info", tree, parent);

		this.volumes      = volumes;
		this.jailMessages = jailMessages;

		this.plugin       = plugin;
		this.tree         = tree;
		this.jailRegistry = jailRegistry;
		this.messages     = messages;

		this.idArgument();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			sender.sendMessage(messages.usage("/glw jail info <id>"));
		};
	}

	/**
	 * {@code /glw jail info <id>} once the id is typed: the header, the location line and (0.22.0) the volumes of the
	 * jail.
	 */
	void showInfo(CommandSender sender, String rawId) {
		Integer id = CommandMessages.parseId(messages, sender, rawId);
		if (id == null) {
			return;
		}

		Jail jail = jailRegistry.getJail(id);

		if (jail == null) {
			sender.sendMessage(messages.format(CommandMessages.Key.JAIL_UNKNOWN, Map.of("id", rawId)));
			return;
		}

		String tpCommand = String.format("/%s jail teleport %d", GanglandApi.SHORT_PREFIX, id);
		String header    = messages.format(CommandMessages.Key.JAIL_INFO_HEADER, Map.of("id", String.valueOf(id)));

		String tp        = messages.format(CommandMessages.Key.JAIL_INFO_TP, Map.of());

		var message = new ComponentBuilder(header)
				.append(tp)
				.event(new ClickEvent(ClickEvent.Action.RUN_COMMAND, tpCommand))
				.create();

		sender.spigot().sendMessage(message);

		String capacity = jail.getJailedPlayersId().size() + "/" + jail.getMaxCapacity();
		sender.sendMessage(messages.format(CommandMessages.Key.JAIL_INFO_LINE,
		                                   location(jail.getLocation(), capacity)));

		if (volumes == null) {
			return;
		}

		List<JailVolumes.Part> parts = volumes.list(id);
		if (parts.isEmpty()) {
			sender.sendMessage(jailMessages.format(JailMessages.Key.INFO_NO_VOLUMES, Map.of()));
			return;
		}

		String names = String.join(", ", parts.stream().map(JailVolumes.Part::lower).toList());
		sender.sendMessage(jailMessages.format(JailMessages.Key.INFO_VOLUMES, Map.of("volumes", names)));
	}

	private void idArgument() {
		Argument idArg = new OptionalArgument(plugin, tree, (argument, sender, args) -> {
			showInfo(sender, args[2]);
		}, sender -> {
			return jailRegistry.getCells()
					.stream().map(jail -> String.valueOf(jail.getId())).toList();
		});

		this.addSubArgument(idArg);
	}

	private static Map<String, String> location(Location location, String capacity) {
		String world = location.getWorld() != null ? location.getWorld().getName() : "?";

		return Map.of("world", world,
		              "x", String.valueOf(location.getBlockX()),
		              "y", String.valueOf(location.getBlockY()),
		              "z", String.valueOf(location.getBlockZ()),
		              "capacity", capacity);
	}
}
