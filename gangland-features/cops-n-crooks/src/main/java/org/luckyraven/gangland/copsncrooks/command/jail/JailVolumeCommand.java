package org.luckyraven.gangland.copsncrooks.command.jail;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelections;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.util.TriConsumer;

/**
 * {@code /glw jail volume <jailId> <cells|quarry|yard>}: stores the setup-wand selection of the admin as that part of
 * the jail (TDD skeleton, cnc22 jail). The selection is only read.
 *
 * @since 0.22.0
 */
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
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			throw new UnsupportedOperationException("TDD stub");
		};
	}

	/** The whole command once both operands are typed: replies to {@code sender}, saves nothing on a refusal. */
	void apply(CommandSender sender, String rawJailId, String rawPart) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
