package org.luckyraven.gangland.copsncrooks.jail.commissary;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings.Commissary.Item;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.commissary.CommissaryView.BuyResult;
import org.luckyraven.keystone.inventory.InventoryService;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-4: the commissary sells the configured snacks for wallet money. {@code buy} is the whole transaction (charge,
 * give, tell); {@code open} only builds the Keystone menu around it.
 */
@DisplayName("CommissaryView - buying snacks with wallet money")
class CommissaryViewTest {

	private static final Item BREAD = new Item("Bread", "BREAD", 1, 50.0);

	private DetainmentEconomyContract economy;
	private JailMessages              messages;
	private JailSettings              settings;
	private CommissaryView            view;
	private Player                    player;
	private PlayerInventory           inventory;

	@BeforeEach
	void setUp() {
		economy  = mock(DetainmentEconomyContract.class);
		messages = mock(JailMessages.class);
		when(messages.format(any(JailMessages.Key.class), anyMap()))
				.thenAnswer(invocation -> "M:" + invocation.getArgument(0));
		settings = JailTestSupport.shipped();
		view     = new CommissaryView(mock(JavaPlugin.class), mock(InventoryService.class), economy, () -> settings,
		                              messages);

		player    = mock(Player.class);
		inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.SUCCESS);
	}

	private ItemStack given() {
		ArgumentCaptor<ItemStack> stack = ArgumentCaptor.forClass(ItemStack.class);
		verify(inventory).addItem(stack.capture());
		return stack.getValue();
	}

	@Test
	@DisplayName("Bread 50: the wallet is charged 50 and one BREAD is added")
	void buyChargesAndGives() {
		assertEquals(BuyResult.BOUGHT, view.buy(player, BREAD));

		verify(economy).tryCharge(player, 50.0);
		ItemStack stack = given();
		assertEquals(Material.BREAD, stack.getType());
		assertEquals(1, stack.getAmount());
		verify(player).sendMessage("M:" + JailMessages.Key.COMMISSARY_BOUGHT);
	}

	@Test
	@DisplayName("an entry with Amount 3 gives a stack of three for the one price")
	void amountIsHonoured() {
		view.buy(player, new Item("Cooked_Beef", "COOKED_BEEF", 3, 120.0));

		verify(economy).tryCharge(player, 120.0);
		assertEquals(3, given().getAmount());
		assertEquals(Material.COOKED_BEEF, given().getType());
	}

	@Test
	@DisplayName("insufficient funds: nothing is given and the player is told")
	void insufficientFundsGivesNothing() {
		when(economy.tryCharge(player, 50.0)).thenReturn(ChargeResult.INSUFFICIENT_FUNDS);

		assertEquals(BuyResult.INSUFFICIENT_FUNDS, view.buy(player, BREAD));

		verify(inventory, never()).addItem(any(ItemStack[].class));
		verify(player).sendMessage("M:" + JailMessages.Key.COMMISSARY_INSUFFICIENT);
	}

	@Test
	@DisplayName("no economy (charge error): nothing is given and the player is told it is closed")
	void economyMissingRefuses() {
		when(economy.tryCharge(player, 50.0)).thenReturn(ChargeResult.ECONOMY_ERROR);

		assertEquals(BuyResult.ECONOMY_ERROR, view.buy(player, BREAD));

		verify(inventory, never()).addItem(any(ItemStack[].class));
		verify(player).sendMessage("M:" + JailMessages.Key.COMMISSARY_NO_ECONOMY);
	}

	@Test
	@DisplayName("an inventory that cannot hold it: the leftover drops at his feet, nothing is lost")
	void fullInventoryDropsTheLeftover() {
		World world = mock(World.class);
		Location feet = new Location(world, 1, 64, 1);
		when(player.getLocation()).thenReturn(feet);
		ItemStack leftover = new ItemStack(Material.BREAD, 1);
		when(inventory.addItem(any(ItemStack[].class))).thenReturn(new HashMap<>(Map.of(0, leftover)));

		assertEquals(BuyResult.BOUGHT, view.buy(player, BREAD));

		verify(world).dropItemNaturally(feet, leftover);
	}

	@Test
	@DisplayName("a full inventory where the player's location has no world does not throw")
	void fullInventoryWithNullWorldDoesNotThrow() {
		when(player.getLocation()).thenReturn(new Location(null, 1, 64, 1));
		when(inventory.addItem(any(ItemStack[].class))).thenReturn(new HashMap<>(Map.of(0, new ItemStack(Material.BREAD, 1))));

		assertEquals(BuyResult.BOUGHT, view.buy(player, BREAD));
	}

	@Test
	@DisplayName("the commissary switched off: nothing is charged and nothing is given")
	void disabledSellsNothing() {
		settings = new JailSettings(true, false, settings.quarry(),
		                            new JailSettings.Commissary(false, List.of(BREAD)), settings.yard());

		assertEquals(BuyResult.UNAVAILABLE, view.buy(player, BREAD));

		verify(economy, never()).tryCharge(any(Player.class), anyDouble());
		verify(inventory, never()).addItem(any(ItemStack[].class));
	}

	@Test
	@DisplayName("an entry whose material does not exist is never charged for")
	void unknownMaterialIsNeverCharged() {
		assertEquals(BuyResult.UNAVAILABLE, view.buy(player, new Item("Mystery", "NOT_A_MATERIAL", 1, 10.0)));

		verify(economy, never()).tryCharge(any(Player.class), anyDouble());
	}

	@Test
	@DisplayName("enabled() follows the settings live: on by default, off with the commissary or the master switch off")
	void enabledFollowsSettings() {
		assertTrue(view.enabled());

		settings = new JailSettings(true, false, settings.quarry(),
		                            new JailSettings.Commissary(false, List.of(BREAD)), settings.yard());
		assertFalse(view.enabled());

		settings = new JailSettings(false, false, settings.quarry(),
		                            new JailSettings.Commissary(true, List.of(BREAD)), settings.yard());
		assertFalse(view.enabled());
	}

	@Test
	@DisplayName("the paperwork button's name and lore come from the messages")
	void buttonTextComesFromTheMessages() {
		assertEquals("M:" + JailMessages.Key.COMMISSARY_BUTTON_NAME, view.buttonName());
		assertEquals(List.of("M:" + JailMessages.Key.COMMISSARY_BUTTON_LORE), view.buttonLore());
	}
}
