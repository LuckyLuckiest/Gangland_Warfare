package org.luckyraven.gangland.npcshops.banker.view;

import com.cryptomorin.xseries.XMaterial;
import lombok.RequiredArgsConstructor;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract.RenameInfo;
import org.luckyraven.gangland.npcshops.banker.message.BankerMessageContract;
import org.luckyraven.keystone.sound.SoundEffect;
import org.luckyraven.keystone.inventory.flow.MenuFlow;
import org.luckyraven.keystone.inventory.flow.Panel;

/**
 * Text prompt for renaming the bank account. Not a {@link Panel} itself — it has no inventory of its own; the whole
 * interaction is one text prompt. Invoked from {@link BankerMenuView}'s RENAME click with the active flow so it
 * can be suspended for the prompt and resumed (returning to the menu panel) when the prompt ends.
 */
@RequiredArgsConstructor
public final class BankerRenameAccountView {

	private static final SoundEffect SOUND_CONFIRM = new SoundEffect(SoundEffect.SoundType.VANILLA,
	                                                                               "ENTITY_PLAYER_LEVELUP", 1.0f, 1.2f);
	private static final SoundEffect SOUND_DENY    = new SoundEffect(SoundEffect.SoundType.VANILLA,
	                                                                               "ENTITY_VILLAGER_NO", 0.8f, 1.0f);

	private final JavaPlugin            plugin;
	private final BankerEconomyContract economy;
	private final BankerMessageContract messages;
	private final TextPrompts           prompts;

	public void open(MenuFlow<BankerFlowSession> flow, Player viewer) {
		RenameInfo info = economy.renameInfo(viewer);
		if (!info.hasAccount()) {
			viewer.sendMessage(messages.noAccount());
			playSoundNextTick(viewer, SOUND_DENY);
			return;
		}
		if (!info.canAfford()) {
			viewer.sendMessage(messages.renameCannotAfford(info.fee()));
			playSoundNextTick(viewer, SOUND_DENY);
			return;
		}

		flow.suspend();
		prompts.prompt(viewer)
		       .title("Rename (Fee: $" + info.fee().toPlainString() + ")")
		       .icon(material(XMaterial.NAME_TAG, Material.NAME_TAG))
		       .initialText(info.currentName() == null ? "" : info.currentName())
		       .onSubmit((player, typed) -> {
			       String text = typed.trim();

			       BankerEconomyContract.Result result = economy.tryRenameAccount(viewer, text);
			       String msg = switch (result) {
				       case SUCCESS -> {
					       playSoundNextTick(viewer, SOUND_CONFIRM);
					       yield messages.renameSuccess(info.currentName(), text);
				       }
				       case NAME_EMPTY -> messages.renameNameEmpty();
				       case NAME_UNCHANGED -> messages.renameNameUnchanged();
				       case NO_ACCOUNT -> messages.noAccount();
				       case CANNOT_AFFORD_RENAME -> messages.renameCannotAfford(info.fee());
				       default -> null;
			       };
			       if (msg != null) viewer.sendMessage(msg);
			       if (result != BankerEconomyContract.Result.SUCCESS
			           && result != BankerEconomyContract.Result.NAME_EMPTY
			           && result != BankerEconomyContract.Result.NAME_UNCHANGED) {
				       playSoundNextTick(viewer, SOUND_DENY);
			       }

			       // Stay open on NAME_EMPTY / NAME_UNCHANGED so the player can correct the entry without re-opening.
			       if (result == BankerEconomyContract.Result.NAME_EMPTY
			           || result == BankerEconomyContract.Result.NAME_UNCHANGED) {
				       return PromptResponse.keepOpen();
			       }

			       return PromptResponse.close();
		       })
		       .onClose(player -> {
			       flow.resume();
			       flow.switchTo(BankerFlowSession.PANEL_MENU);
		       })
		       .open();
	}

	private ItemStack material(XMaterial preferred, Material fallback) {
		ItemStack stack = preferred.parseItem();
		return stack != null ? stack : new ItemStack(fallback);
	}

	private void playSoundNextTick(Player player, SoundEffect sound) {
		Bukkit.getScheduler().runTask(plugin, () -> sound.playSound(player));
	}

}
