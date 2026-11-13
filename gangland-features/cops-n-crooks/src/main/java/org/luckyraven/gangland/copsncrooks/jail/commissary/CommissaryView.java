package org.luckyraven.gangland.copsncrooks.jail.commissary;

import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.DetainmentGuiAccess;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.chest.ChestMenuBuilder;
import org.luckyraven.keystone.inventory.component.FillComponent;
import org.luckyraven.keystone.inventory.component.ItemComponent;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The jail commissary: a Keystone chest menu (opened from the paperwork menu) selling the
 * {@code Jail.Commissary.Items} for wallet money.
 *
 * @since 0.22.0
 */
@CustomLog
public class CommissaryView {

	private static final int ROWS      = 3;
	private static final int COLUMNS   = 9;
	/** First slot of the middle row. */
	private static final int ROW_START = 9;

	/** The outcome of one purchase. */
	public enum BuyResult {
		BOUGHT,
		INSUFFICIENT_FUNDS,
		/** No economy, or the charge failed. */
		ECONOMY_ERROR,
		/** The commissary is switched off. */
		UNAVAILABLE
	}

	private final JavaPlugin                plugin;
	private final InventoryService          inventoryService;
	private final DetainmentEconomyContract economy;
	private final Supplier<JailSettings>    settings;
	private final JailMessages              messages;

	public CommissaryView(JavaPlugin plugin, InventoryService inventoryService, DetainmentEconomyContract economy,
	                      Supplier<JailSettings> settings, JailMessages messages) {
		this.plugin           = plugin;
		this.inventoryService = inventoryService;
		this.economy          = economy;
		this.settings         = settings;
		this.messages         = messages;
	}

	/** The commissary is switched on ({@code JailSettings#commissaryActive()}). */
	public boolean enabled() {
		return settings.get().commissaryActive();
	}

	/** The display name of the Commissary button of the paperwork menu. */
	public String buttonName() {
		return messages.format(JailMessages.Key.COMMISSARY_BUTTON_NAME, Map.of());
	}

	/** The lore of the Commissary button of the paperwork menu. */
	public List<String> buttonLore() {
		return List.of(messages.format(JailMessages.Key.COMMISSARY_BUTTON_LORE, Map.of()));
	}

	/** Opens the menu for {@code player} and authorises it through {@code DetainmentGuiAccess}. */
	public void open(Player player) {
		List<JailSettings.Commissary.Item> items = settings.get().commissary().items();

		ChestMenuBuilder builder = ChestMenu.builder(inventoryService)
		                                    .title(ChatUtil.color(messages.format(JailMessages.Key.COMMISSARY_TITLE,
		                                                                          Map.of())))
		                                    .rows(ROWS);

		int count = Math.min(items.size(), COLUMNS);
		int start = ROW_START + (COLUMNS - count) / 2;
		for (int i = 0; i < count; i++) {
			JailSettings.Commissary.Item item = items.get(i);
			ItemStack stack = stackOf(item);
			if (stack == null) {
				continue;
			}

			ItemBuilder icon = new ItemBuilder(stack);
			icon.setDisplayName(ChatUtil.color("&f" + item.id().replace('_', ' ')))
			    .setLore(ChatUtil.color(messages.format(JailMessages.Key.COMMISSARY_ITEM_LORE,
			                                            Map.of("price", formatPrice(item.price())))));
			builder.slot(start + i, ItemComponent.of(icon).onAnyClick(ctx -> buy(ctx.player(), item)));
		}

		builder.fill(FillComponent.of(Material.BLACK_STAINED_GLASS_PANE).name(" "));

		DetainmentGuiAccess.authorize(player.getUniqueId());
		builder.build().open(player);
	}

	/**
	 * Charges {@code item.price()} to the wallet of {@code player} and gives {@code item.amount()} of
	 * {@code item.material()}; what does not fit in the inventory drops at his feet. Nothing is given unless the
	 * charge succeeded. Tells the player the result.
	 */
	public BuyResult buy(Player player, JailSettings.Commissary.Item item) {
		if (!enabled()) {
			return BuyResult.UNAVAILABLE;
		}

		ItemStack stack = stackOf(item);
		if (stack == null) {
			return BuyResult.UNAVAILABLE;
		}

		switch (economy.tryCharge(player, item.price())) {
			case SUCCESS:
				break;
			case INSUFFICIENT_FUNDS:
				player.sendMessage(messages.format(JailMessages.Key.COMMISSARY_INSUFFICIENT, Map.of()));
				return BuyResult.INSUFFICIENT_FUNDS;
			default:
				player.sendMessage(messages.format(JailMessages.Key.COMMISSARY_NO_ECONOMY, Map.of()));
				return BuyResult.ECONOMY_ERROR;
		}

		Map<Integer, ItemStack> leftovers = player.getInventory().addItem(stack);
		if (!leftovers.isEmpty()) {
			Location feet  = player.getLocation();
			World    world = feet.getWorld();
			if (world != null) {
				leftovers.values().forEach(leftover -> world.dropItemNaturally(feet, leftover));
			}
		}

		player.sendMessage(messages.format(JailMessages.Key.COMMISSARY_BOUGHT,
		                                   Map.of("item", item.id(), "price", formatPrice(item.price()))));
		double price = item.price();
		log.info("COMMISSARY {} item={} price={}", player.getName(), item.id(),
		         price == Math.rint(price) ? String.valueOf((long) price) : String.valueOf(price));
		return BuyResult.BOUGHT;
	}

	/** The stack {@code item} sells, or null for an unknown material or an unusable amount. */
	private static @Nullable ItemStack stackOf(JailSettings.Commissary.Item item) {
		ItemStack stack = XMaterial.matchXMaterial(item.material()).map(XMaterial::parseItem).orElse(null);
		if (stack == null || stack.getType().isAir()) {
			return null;
		}

		stack.setAmount(item.amount());
		return stack;
	}

	private static String formatPrice(double price) {
		return String.format("%,.2f", price);
	}
}
