package org.luckyraven.gangland.sign.extension;

import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Lets a runtime module refuse an item at the core's sell signs ({@code sell} and {@code item-sell}): the sign only
 * compares what an item is, not the state its module keeps on it. A module registers an implementation as a bean.
 */
@FunctionalInterface
public interface SignSaleCheck {

	/**
	 * Looks at one stack of the item the sign buys.
	 *
	 * @return what the player is told when {@code held} may not be sold, {@code null} when it may or when it is not
	 *         this module's item.
	 */
	@Nullable String refusal(ItemStack held);
}
