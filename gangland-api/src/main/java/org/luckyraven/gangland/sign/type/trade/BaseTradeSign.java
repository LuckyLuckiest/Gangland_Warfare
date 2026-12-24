package org.luckyraven.gangland.sign.type.trade;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.luckyraven.gangland.item.ItemKind;
import org.luckyraven.gangland.item.configuration.UniqueItemAddon;
import org.luckyraven.gangland.item.unique.UniqueItem;
import org.luckyraven.gangland.sign.aspect.ItemTransferAspect;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.keystone.item.ItemSerializerRegistry;
import org.luckyraven.keystone.item.spi.ItemDefinitions;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.keystone.sign.type.Sign;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;

public abstract class BaseTradeSign implements Sign {

	/**
	 * Resolves line 3 of a trade sign. Checks the unique-item registry first by the raw content (backward compatible
	 * with every placed sign that stores a bare unique-item key with no type prefix, exactly as the deleted
	 * {@code getUniqueOrMaterialItem} did), then falls through to the full {@link ItemParser} grammar — which covers
	 * a bare material name ({@code DIAMOND_SWORD}, via {@code ItemConverterRegistry#resolve}'s material fallback)
	 * and any prefixed definition string ({@code weapon:rifle}, {@code unique:x}, {@code car:y}, {@code money:…}).
	 */
	protected ItemStack getDefinedItem(String content, UniqueItemAddon uniqueItemAddon, ItemParser itemParser) {
		UniqueItem uniqueItem = uniqueItemAddon.getUniqueItem(content);

		if (uniqueItem != null) return uniqueItem.buildItem();

		return itemParser.parse(content);
	}

	/**
	 * The item half of a sell sign. A stack {@code refusal} has a reason against is left with the player: it counts as
	 * not held, and when the trade fails over it the reason is what the player is told.
	 */
	protected static ItemTransferAspect takeItem(ItemTransferAspect.ItemProvider provider,
	                                             ItemTransferAspect.ItemSimilarityChecker sameItem,
	                                             Function<ItemStack, String> refusal) {
		return new ItemTransferAspect(provider, ItemTransferAspect.TransferType.TAKE,
		                              (player, held, traded) -> sameItem.isSimilar(player, held, traded) &&
		                                                        refusal.apply(held) == null) {
			@Override
			public String failureReason(Player player, ParsedSign sign) {
				ItemStack traded = provider.getItem(sign);
				if (traded == null) return super.failureReason(player, sign);

				return Arrays.stream(player.getInventory().getStorageContents())
				             .filter(held -> held != null && sameItem.isSimilar(player, held, traded))
				             .map(refusal)
				             .filter(Objects::nonNull)
				             .findFirst()
				             .orElseGet(() -> super.failureReason(player, sign));
			}
		};
	}

	/**
	 * Similarity check shared by {@link BuySign} and {@link SellSign}: two stacks trade as the same item if they
	 * describe to the same {@link ItemDefinitions} string <em>and</em>, when that description is the
	 * {@link ItemKind#MATERIAL material} catch-all tier (which carries no identity beyond the raw
	 * {@link org.bukkit.Material}), they also pass {@link ItemStack#isSimilar} — otherwise a
	 * {@code [SELL] DIAMOND_SWORD} sign would take any enchanted, renamed or damaged sword along with a plain one.
	 * Falls back to {@code isSimilar} entirely when either stack does not describe (outside the serializer
	 * vocabulary).
	 */
	protected static boolean sameTradeDefinition(ItemSerializerRegistry serializers, ItemStack a, ItemStack b) {
		String descriptionA = ItemDefinitions.describe(serializers, a);
		String descriptionB = ItemDefinitions.describe(serializers, b);

		if (descriptionA == null || descriptionB == null) {
			return a != null && b != null && a.isSimilar(b);
		}

		if (!descriptionA.equals(descriptionB)) {
			return false;
		}

		if (descriptionA.startsWith(ItemKind.MATERIAL.label() + ":")) {
			return a.isSimilar(b);
		}

		return true;
	}
}
