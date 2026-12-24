package org.luckyraven.gangland.item.listener.unique;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
import org.luckyraven.gangland.item.event.PlayerItemInitEvent;
import org.luckyraven.gangland.item.support.PerStackNbtAccessor;
import org.luckyraven.gangland.item.unique.UniqueItem;
import org.luckyraven.gangland.item.unique.UniqueItemKeys;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T-26 (phase H23): on join, the unique items NBTAPI wrote are converted in the inventory and the ender chest, on the
 * main thread (inside the scheduler hop the asynchronous {@link PlayerItemInitEvent} needs), and before
 * {@code giveItems} decides whether the player already holds each item.
 */
@DisplayName("LoadUniqueItem - join converts old unique items before granting (T-26)")
class LoadUniqueItemJoinConversionTest {

	private PerStackNbtAccessor accessor;
	private UniqueItemRegistry  registry;
	private JavaPlugin          plugin;
	private LoadUniqueItem      listener;
	private Player              player;
	private PlayerInventory     inventory;
	private Inventory           enderChest;
	private ItemStack           inInventory;
	private ItemStack           inEnderChest;
	private ItemStack           foreign;

	@BeforeEach
	void setUp() {
		setUp(false);
	}

	private void setUp(boolean allowDuplicates) {
		accessor = new PerStackNbtAccessor();
		accessor.migrateAnswer = true;
		NbtBridge.install(accessor);

		UniqueItem phone = UniqueItem.builder()
		                             .uniqueItem("phone").material(Material.COMPASS).name("phone").inventorySlot(0)
		                             .addOnJoin(true).addToInventory(true).allowDuplicates(allowDuplicates).build();
		registry = mock(UniqueItemRegistry.class);
		when(registry.getUniqueItem("phone")).thenReturn(phone);
		when(registry.getUniqueItems()).thenReturn(Map.of("phone", phone));

		plugin     = mock(JavaPlugin.class);
		listener   = new LoadUniqueItem(registry, plugin);
		player     = mock(Player.class);
		inventory  = mock(PlayerInventory.class);
		enderChest = mock(Inventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(player.getEnderChest()).thenReturn(enderChest);

		inInventory  = tagged("phone");
		inEnderChest = tagged("phone");
		foreign      = tagged("radio");
		when(inventory.getContents()).thenReturn(new ItemStack[]{null, foreign, inInventory});
		when(enderChest.getContents()).thenReturn(new ItemStack[]{inEnderChest});
	}

	@AfterEach
	void tearDown() {
		NbtBridge.reset();
	}

	private ItemStack tagged(String key) {
		ItemStack stack = mock(ItemStack.class);
		when(stack.getType()).thenReturn(Material.COMPASS);
		accessor.put(stack, UniqueItemKeys.UNIQUE_ITEM_KEY, key);
		return stack;
	}

	private List<ItemStack> migrated() {
		return accessor.migrations.stream().map(Map.Entry::getKey).toList();
	}

	@Test
	@DisplayName("sync join: the inventory and the ender chest are converted, the foreign stack is not")
	void join_convertsInventoryAndEnderChest() {
		listener.onJoinGiveItem(new PlayerItemInitEvent(player, false));

		assertEquals(List.of(inInventory, inEnderChest), migrated());
		verify(inventory).setItem(2, inInventory);
		verify(enderChest).setItem(0, inEnderChest);
	}

	@Test
	@DisplayName("async join: nothing is converted before the hop; inside it, the conversion runs before giveItems")
	void join_async_convertsInsideTheHop_beforeGiveItems() {
		// Duplicates allowed, so giveItems reaches placement (getSize) although the player holds a phone.
		setUp(true);

		try (BukkitStatics bukkit = BukkitStatics.install()) {
			BukkitScheduler scheduler = bukkit.scheduler();
			doReturn(null).when(scheduler).runTask(eq(plugin), any(Runnable.class));

			listener.onJoinGiveItem(new PlayerItemInitEvent(player, true));
			assertTrue(accessor.migrations.isEmpty(), "converted off the main thread: " + migrated());

			ArgumentCaptor<Runnable> submitted = ArgumentCaptor.forClass(Runnable.class);
			verify(scheduler).runTask(eq(plugin), submitted.capture());
			submitted.getValue().run();
		}

		assertEquals(List.of(inInventory, inEnderChest), migrated());
		InOrder order = inOrder(enderChest, inventory);
		order.verify(inventory).setItem(2, inInventory);
		order.verify(enderChest).setItem(0, inEnderChest);
		order.verify(inventory).getSize();
	}

	@Test
	@DisplayName("a player with no ender chest (null) still gets the inventory converted and the grant")
	void join_nullEnderChest_isTolerated() {
		when(player.getEnderChest()).thenReturn(null);

		listener.onJoinGiveItem(new PlayerItemInitEvent(player, false));

		assertEquals(List.of(inInventory), migrated());
	}
}
