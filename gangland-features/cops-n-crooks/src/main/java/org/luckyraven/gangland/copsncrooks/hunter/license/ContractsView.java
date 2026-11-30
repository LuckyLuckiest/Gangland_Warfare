package org.luckyraven.gangland.copsncrooks.hunter.license;

import com.cryptomorin.xseries.XMaterial;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.chest.ChestMenuBuilder;
import org.luckyraven.keystone.inventory.component.FillComponent;
import org.luckyraven.keystone.inventory.component.ItemComponent;
import org.luckyraven.keystone.item.ItemBuilder;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The contract list of {@code /glw hunter contracts} (0.22.0, P-LIC-2): a Keystone chest menu with one head per
 * eligible target; clicking one takes the contract.
 *
 * @since 0.22.0
 */
public final class ContractsView {

	// ponytail: 45 heads cap (five rows); paging when a server has more eligible targets than that
	private static final int MAX_ENTRIES = 45;

	private final InventoryService inventoryService;
	private final Contracts        contracts;
	private final HunterCompass    compass;
	private final HunterMessages   messages;

	public ContractsView(InventoryService inventoryService, Contracts contracts, HunterCompass compass,
	                     HunterMessages messages) {
		this.inventoryService = inventoryService;
		this.contracts        = contracts;
		this.compass          = compass;
		this.messages         = messages;
	}

	/** Opens the list for {@code hunter}; a hunter with no eligible target is told so instead. */
	public void open(Player hunter) {
		List<Contracts.Entry> entries = contracts.eligibleTargets(hunter);
		if (entries.isEmpty()) {
			hunter.sendMessage(messages.format(HunterMessages.Key.CONTRACT_NONE, Map.of()));
			return;
		}

		List<Contracts.Entry> shown = entries.subList(0, Math.min(entries.size(), MAX_ENTRIES));
		ChestMenuBuilder menu = ChestMenu.builder(inventoryService)
		                                 .title(messages.format(HunterMessages.Key.CONTRACT_TITLE, Map.of()))
		                                 .rows((shown.size() + 8) / 9);

		int slot = 0;
		for (Contracts.Entry entry : shown) {
			ItemBuilder head = new ItemBuilder(head(entry.target()));
			head.setDisplayName(messages.format(HunterMessages.Key.CONTRACT_ENTRY_NAME, Map.of("player", entry.name())))
			    .setLore(messages.format(HunterMessages.Key.CONTRACT_ENTRY_LORE,
			                             Map.of("money_symbol", Objects.toString(Settings.getMoneySymbol(), ""),
			                                    "amount", Settings.formatAmount(entry.posted()))));
			menu.slot(slot++, ItemComponent.of(head).onAnyClick(ctx -> pick(ctx.player(), entry.target())));
		}

		menu.fill(FillComponent.of(Material.BLACK_STAINED_GLASS_PANE).name(" "));
		menu.build().open(hunter);
	}

	/** A click on a target's head: takes the contract, answers the hunter, gives the compass on success. */
	void pick(Player hunter, UUID target) {
		Contracts.Take result = contracts.take(hunter, target);
		if (result == Contracts.Take.TAKEN) {
			Player player = Bukkit.getPlayer(target);
			String name = player != null ? player.getName() : "?";
			hunter.sendMessage(messages.format(HunterMessages.Key.CONTRACT_TAKEN, Map.of("player", name)));
			compass.give(hunter);
		} else {
			hunter.sendMessage(messages.format(refusal(result), Map.of()));
		}
		hunter.closeInventory();
	}

	private static HunterMessages.Key refusal(Contracts.Take result) {
		switch (result) {
			case ALREADY_HAVE_ONE:
				return HunterMessages.Key.CONTRACT_HAVE_ONE;
			case NOT_ELIGIBLE:
				return HunterMessages.Key.CONTRACT_NOT_ELIGIBLE;
			case ON_COOLDOWN:
				return HunterMessages.Key.CONTRACT_COOLDOWN;
			case NOT_LICENSED:
				return HunterMessages.Key.LICENSE_REQUIRED;
			case DISABLED:
				return HunterMessages.Key.LICENSE_DISABLED;
			default:
				throw new IllegalStateException("No refusal line for " + result);
		}
	}

	private static ItemStack head(UUID owner) {
		ItemStack head = XMaterial.PLAYER_HEAD.parseItem();
		ItemStack stack = head != null ? head : new ItemStack(Material.PLAYER_HEAD);
		ItemMeta meta = stack.getItemMeta();
		if (meta instanceof SkullMeta) {
			((SkullMeta) meta).setOwningPlayer(Bukkit.getOfflinePlayer(owner));
			stack.setItemMeta(meta);
		}
		return stack;
	}
}
