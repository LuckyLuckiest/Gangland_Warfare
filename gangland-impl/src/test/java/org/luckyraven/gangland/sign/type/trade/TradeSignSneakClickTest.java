package org.luckyraven.gangland.sign.type.trade;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.item.configuration.UniqueItemAddon;
import org.luckyraven.keystone.message.MessageProvider;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.keystone.item.ItemSerializerRegistry;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.keystone.sign.aspect.AspectResult;
import org.luckyraven.keystone.sign.bulk.BulkSignHandler;
import org.luckyraven.keystone.sign.model.ParsedSign;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A confirmed sneak click calls {@code executeBulkAction} with no check before it, and both signs move the money before
 * the item. The check is keystone-sign's (KS-SG-10); this pins it on the real signs with a real account.
 */
@DisplayName("BuySign/SellSign: a confirmed sneak click moves money and item together or not at all")
class TradeSignSneakClickTest {

	private static final SignType TYPE = new SignType("[trade]", "TRADE");

	@SuppressWarnings("unchecked")
	private final UserManager<Player> userManager = mock(UserManager.class);
	private final ItemParser          itemParser  = mock(ItemParser.class);
	private final Player              player      = mock(Player.class);
	private final PlayerInventory     inventory   = mock(PlayerInventory.class);
	private final ParsedSign          parsed      = mock(ParsedSign.class);
	private final EconomyHandler      economy     = new EconomyHandler(new BigDecimal("1000"), null, false);

	@BeforeEach
	void setUp() {
		MessageProvider provider = mock(MessageProvider.class);
		when(provider.getString(anyString())).thenAnswer(call -> call.getArgument(0));
		Messages.init(provider);

		when(itemParser.parse("diamond")).thenAnswer(call -> new ItemStack(Material.DIAMOND));
		when(parsed.getContent()).thenReturn("diamond");
		when(parsed.getPrice()).thenReturn(900D);
		when(parsed.getAmount()).thenReturn(1);

		@SuppressWarnings("unchecked")
		User<Player> user = mock(User.class);
		when(user.getEconomy()).thenReturn(economy);
		when(userManager.getUser(player)).thenReturn(user);
		when(player.getInventory()).thenReturn(inventory);
	}

	private SellSign sell() {
		SellSign sign = new SellSign(userManager, mock(UniqueItemAddon.class), mock(ItemSerializerRegistry.class),
		                             itemParser, TYPE);
		sign.createDefinition();
		return sign;
	}

	private BuySign buy() {
		BuySign sign = new BuySign(userManager, mock(UniqueItemAddon.class), mock(ItemSerializerRegistry.class),
		                           itemParser, TYPE);
		sign.createDefinition();
		return sign;
	}

	private List<AspectResult> sneakClick(BulkSignHandler sign, ItemStack... storage) {
		when(inventory.getStorageContents()).thenReturn(storage);
		return sign.executeBulkAction(player, parsed);
	}

	private void assertRefused(List<AspectResult> results, String reason) {
		assertBalance("1000");
		assertEquals(List.of(reason), results.stream().map(AspectResult::getMessage).toList());
		assertFalse(results.get(0).isSuccess());
		verify(inventory, never()).setStorageContents(any());
		verify(inventory, never()).addItem(any(ItemStack[].class));
	}

	private void assertBalance(String expected) {
		assertEquals(0, new BigDecimal(expected).compareTo(economy.getAmount()), "balance is " + economy.getAmount());
	}

	@Test
	@DisplayName("sell: a player without the item is paid nothing")
	void sell_withoutTheItem() {
		assertRefused(sneakClick(sell(), null, new ItemStack(Material.STONE, 64)), "You don't have enough diamond!");
	}

	@Test
	@DisplayName("buy: a player with a full inventory is charged nothing")
	void buy_fullInventory() {
		assertRefused(sneakClick(buy(), new ItemStack(Material.STONE, 64)), "Your inventory is full!");
	}

	@Test
	@DisplayName("sell: a player with the item is paid once and loses it")
	void sell_withTheItem() {
		// the real isSimilar needs a server's item factory
		ItemStack diamond = new ItemStack(Material.DIAMOND) {
			@Override
			public boolean isSimilar(ItemStack other) {
				return other.getType() == Material.DIAMOND;
			}
		};
		ItemStack[] storage = {null, diamond};

		assertTrue(sneakClick(sell(), storage).stream().allMatch(AspectResult::isSuccess));

		assertBalance("1900");
		assertNull(storage[1]);
	}

	@Test
	@DisplayName("buy: a player with room is charged once and gets the item")
	void buy_withRoom() {
		when(inventory.addItem(any(ItemStack[].class))).thenReturn(new HashMap<>());

		assertTrue(sneakClick(buy(), (ItemStack) null).stream().allMatch(AspectResult::isSuccess));

		assertBalance("100");
		verify(inventory).addItem(any(ItemStack[].class));
	}
}
