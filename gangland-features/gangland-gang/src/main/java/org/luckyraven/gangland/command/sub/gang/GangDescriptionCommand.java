package org.luckyraven.gangland.command.sub.gang;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.gang.Gang;
import org.luckyraven.gangland.gang.GangManager;
import org.luckyraven.gangland.gang.member.MemberManager;
import org.luckyraven.gangland.gang.permission.GangPermissions;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;


import org.luckyraven.keystone.bean.Qualifier;

class GangDescriptionCommand extends SubArgument {

	private final UserManager<Player> userManager;
	private final MemberManager       memberManager;
	private final GangManager         gangManager;
	private final TextPrompts         prompts;

	protected GangDescriptionCommand(JavaPlugin gangland, Tree<Argument> tree, Argument parent,
	                                 @Qualifier("online") UserManager<Player> userManager, MemberManager memberManager,
	                                 GangManager gangManager, TextPrompts prompts) {
		super(gangland, new String[]{"desc", "description"}, tree, parent, "description");

		this.userManager   = userManager;
		this.memberManager = memberManager;
		this.gangManager   = gangManager;
		this.prompts       = prompts;
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> {
			Player       player = (Player) sender;
			User<Player> user   = userManager.getUser(player);

			if (user == null || !mayDescribe(player, user)) return;

			Gang gang = gangManager.getGang(user.getGangId());

			prompts.prompt(player)
			       .title("Gang description")
			       .initialText(gang.getDescription())
			       .onSubmit(this::changeDescription)
			       .open();
		};
	}

	/** Asked again at the answer: he may have left the gang or lost the rank while the question was open. */
	private boolean mayDescribe(Player player, User<Player> user) {
		if (!user.hasGang()) {
			player.sendMessage(Messages.MUST_CREATE_GANG.toString());
			return false;
		}

		// GR-03: any member could rewrite the gang description.
		if (!GangPermissions.allows(memberManager.getMember(player.getUniqueId()), player,
		                            GangPermissions.DESCRIPTION)) {
			user.sendMessage(GangPermissions.refusal(GangPermissions.DESCRIPTION));
			return false;
		}

		return true;
	}

	private PromptResponse changeDescription(Player player, String output) {
		User<Player> user = userManager.getUser(player);

		if (user == null) return PromptResponse.keepOpen();
		if (!mayDescribe(player, user)) return PromptResponse.close();

		Gang   gang = gangManager.getGang(user.getGangId());
		String old  = gang.getDescription();

		// no change
		if (output.isEmpty() || output.equals(old)) {
			player.sendMessage(Messages.GANG_DESCRIPTION_NO_CHANGE.toString());
			return PromptResponse.keepOpen();
		}

		// change the gang description
		gang.setDescription(output);

		player.sendMessage(Messages.GANG_DESCRIPTION_CHANGE.toString()
		                                                   .replace("%old_desc%", old)
		                                                   .replace("%new_desc%", output));
		return PromptResponse.close();
	}

}
