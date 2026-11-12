package org.luckyraven.gangland.copsncrooks.jail.commissary;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.keystone.inventory.InventoryService;

import java.util.List;
import java.util.function.Supplier;

/**
 * The jail commissary: a Keystone chest menu (opened from the paperwork menu) selling the
 * {@code Jail.Commissary.Items} for wallet money (TDD skeleton, cnc22 jail).
 *
 * @since 0.22.0
 */
public class CommissaryView {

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
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The display name of the Commissary button of the paperwork menu. */
	public String buttonName() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The lore of the Commissary button of the paperwork menu. */
	public List<String> buttonLore() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Opens the menu for {@code player} and authorises it through {@code DetainmentGuiAccess}. */
	public void open(Player player) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * Charges {@code item.price()} to the wallet of {@code player} and gives {@code item.amount()} of
	 * {@code item.material()}; what does not fit in the inventory drops at his feet. Nothing is given unless the
	 * charge succeeded. Tells the player the result.
	 */
	public BuyResult buy(Player player, JailSettings.Commissary.Item item) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
