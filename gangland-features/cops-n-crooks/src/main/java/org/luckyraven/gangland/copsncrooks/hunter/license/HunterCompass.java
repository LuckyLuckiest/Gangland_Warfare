package org.luckyraven.gangland.copsncrooks.hunter.license;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.luckyraven.keystone.bean.BeanLifecycle;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The tracking compass of a contract (0.22.0, P-LIC-3): a tagged compass whose target is the contract target's
 * {@link LastReported} spot, refreshed every {@code Compass_Update_Seconds}, never his live position. A one-period
 * synchronous timer also expires contracts; the compass goes when the contract ends.
 *
 * @since 0.22.0
 */
@CustomLog
public final class HunterCompass implements BeanLifecycle {

	/** The compass item: how it is made and how it is told from any other compass. */
	public interface Items {

		ItemStack create();

		boolean isCompass(ItemStack item);
	}

	public HunterCompass(JavaPlugin plugin, Supplier<HunterSettings.License> settings, Contracts contracts,
	                     LastReported lastReported, Function<UUID, Player> onlinePlayers, HunterMessages messages,
	                     Items items) {
	}

	/** Gives the hunter the tagged compass (once) and points it at the target's last reported spot, if any. */
	public void give(Player hunter) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Takes every tagged compass out of the hunter's inventory. */
	public void remove(Player hunter) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** One timer period: expire contracts, then point every hunter's compass at his target's last reported spot. */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onClear() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
