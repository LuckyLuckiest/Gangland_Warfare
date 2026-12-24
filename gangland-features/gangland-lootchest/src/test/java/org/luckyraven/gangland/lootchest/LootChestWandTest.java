package org.luckyraven.gangland.lootchest;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.item.nbt.ItemNbtAccessor;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.item.nbt.NbtType;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pins docket LS-30: the loot-chest admin wand must resolve which item to edit from the exact hotbar slot its
 * config menu was opened from ({@code wandSlot}, captured once by {@link LootChestWand#openConfigInventory} and
 * threaded through every nested write), never from whatever the player currently has selected. Before the fix, the
 * write path re-resolved its target via {@code getItemInMainHand()} on every save, so a player who put the wand
 * away and picked up something else after opening the config menu had their edit silently misdirected onto — or
 * away from — the wrong item.
 *
 * <p>Every write in {@link LootChestWand} funnels through the private {@code setWandNBT}, which calls the real
 * {@code ItemBuilder.addTag} (through Keystone's {@link ItemBuilder}/{@code NbtBridge}
 * seam, so these tests run without a server). Historically it called NBTAPI directly, and {@code
 * mockStatic(NBT.class)} also fails here (Byte Buddy cannot retransform the class without {@code
 * com.mojang.authlib.GameProfile}, which isn't a dependency of this module). So this test pins the part of the fix
 * that <em>is</em> reachable without touching NBT-API: {@link LootChestWand#updateWandLore}'s target-resolution
 * guard, which every write (including the {@code setWandNBT} call this test never reaches) sits behind. The slot
 * that opened the config session no longer holds a wand (simulating the player having put it away), while the
 * player's current main hand — a different slot — now holds a perfectly valid one; the fixed code must resolve its
 * target from {@code getItem(wandSlot)} alone and bail out, never falling back to {@code getItemInMainHand()}.
 */
@DisplayName("LootChestWand — LS-30: target resolution stays pinned to the captured wandSlot")
class LootChestWandTest {

	private static final int WAND_SLOT         = 3;
	private static final int CURRENT_HELD_SLOT = 7;

	// Not needed for the fix's own early-return path (it bails out before any ItemMeta touch), but keeps a
	// reverted-code red run from dying on an unrelated Bukkit.getItemFactory() NPE instead of the actual
	// getItemInMainHand()/setItem(wandSlot) interaction assertions below.
	@BeforeAll
	static void bootstrapBukkitRegistry() {
		BukkitRegistryFixture.install();
	}

	@BeforeEach
	void setUp() {
		NbtBridge.install(new PerStackNbtAccessor());
	}

	@AfterEach
	void tearDown() {
		NbtBridge.reset();
	}

	@Test
	@DisplayName("updateWandLore resolves its target from the captured wandSlot, never from the current main hand")
	void updateWandLore_resolvesTargetFromCapturedWandSlot_notFromCurrentMainHand() throws Exception {
		LootChestWand wand = new LootChestWand(mock(JavaPlugin.class), mock(LootChestManager.class), "glw");

		// wandSlot (where the config menu was opened) no longer holds a wand — the player put it away.
		ItemStack notAWand = new ItemStack(Material.DIRT);
		// Whatever the player currently has selected IS a valid wand — the buggy pre-fix code would target this.
		ItemStack wandInMainHand = taggedWandItem();

		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getItem(WAND_SLOT)).thenReturn(notAWand);
		when(inventory.getHeldItemSlot()).thenReturn(CURRENT_HELD_SLOT);
		when(inventory.getItemInMainHand()).thenReturn(wandInMainHand);

		invokeUpdateWandLore(wand, player, WAND_SLOT);

		// The fixed code resolves its target purely from getItem(wandSlot); since that slot no longer holds a
		// wand it must bail out immediately and never consult — let alone write to — the current main hand.
		verify(inventory).getItem(WAND_SLOT);
		verify(inventory, never()).getItemInMainHand();
		verify(inventory, never()).setItemInMainHand(any());
		verify(inventory, never()).setItem(eq(WAND_SLOT), any());
	}

	@Test
	@DisplayName("setWandNBT resolves its target from the captured wandSlot, never from the current main hand")
	void setWandNBT_resolvesTargetFromCapturedWandSlot_notFromCurrentMainHand() throws Exception {
		LootChestWand wand = new LootChestWand(mock(JavaPlugin.class), mock(LootChestManager.class), "glw");

		ItemStack notAWand      = new ItemStack(Material.DIRT);
		ItemStack wandInMainHand = taggedWandItem();

		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getItem(WAND_SLOT)).thenReturn(notAWand);
		when(inventory.getHeldItemSlot()).thenReturn(CURRENT_HELD_SLOT);
		when(inventory.getItemInMainHand()).thenReturn(wandInMainHand);

		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.TIER_ID.toString(), "gold");

		// setWandNBT bails out (never reaches NBT.modify, which needs a live server) once getItem(wandSlot) shows
		// the captured slot no longer holds a wand — it must never fall back to the current main hand.
		verify(inventory).getItem(WAND_SLOT);
		verify(inventory, never()).getItemInMainHand();
	}

	@Test
	@DisplayName("handleInvSizeChange resolves its target from the captured wandSlot, never from the current main hand")
	void handleInvSizeChange_resolvesTargetFromCapturedWandSlot_notFromCurrentMainHand() throws Exception {
		LootChestWand wand = new LootChestWand(mock(JavaPlugin.class), mock(LootChestManager.class), "glw");

		ItemStack notAWand      = new ItemStack(Material.DIRT);
		ItemStack wandInMainHand = taggedWandItem();

		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getItem(WAND_SLOT)).thenReturn(notAWand);
		when(inventory.getHeldItemSlot()).thenReturn(CURRENT_HELD_SLOT);
		when(inventory.getItemInMainHand()).thenReturn(wandInMainHand);

		invokeHandleInvSizeChange(wand, player, true, "BLACK_STAINED_GLASS_PANE", " ", WAND_SLOT);

		// handleInvSizeChange bails out (never reaches setWandNBT/openConfigInventory) once getItem(wandSlot)
		// shows the captured slot no longer holds a wand — it must never fall back to the current main hand.
		verify(inventory).getItem(WAND_SLOT);
		verify(inventory, never()).getItemInMainHand();
	}

	@Test
	@DisplayName("openConfigInventory resolves its target from the freshly-captured wandSlot, never from getItemInMainHand()")
	void openConfigInventory_resolvesTargetFromCapturedWandSlot_notFromGetItemInMainHand() {
		LootChestWand wand = new LootChestWand(mock(JavaPlugin.class), mock(LootChestManager.class), "glw");

		ItemStack notAWand = new ItemStack(Material.DIRT);

		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getHeldItemSlot()).thenReturn(WAND_SLOT);
		when(inventory.getItem(WAND_SLOT)).thenReturn(notAWand);

		wand.openConfigInventory(player, "BLACK_STAINED_GLASS_PANE", " ");

		// openConfigInventory captures wandSlot once via getHeldItemSlot(), then reads the held item through
		// getItem(wandSlot) — the LS-30 fix's entry point. It must never call getItemInMainHand() itself; every
		// later read/write in this class re-derives from the same captured wandSlot, never a fresh main-hand read.
		verify(inventory).getItem(WAND_SLOT);
		verify(inventory, never()).getItemInMainHand();
	}

	@Test
	@DisplayName("setWandNBT writes through the item tags: every wand setting reads back")
	void setWandNBT_everySettingReadsBack() throws Exception {
		LootChestWand wand = new LootChestWand(mock(JavaPlugin.class), mock(LootChestManager.class), "glw");

		ItemStack wandStack = taggedWandItem();

		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getItem(WAND_SLOT)).thenReturn(wandStack);

		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.LOOT_TABLE_ID.toString(), "armory");
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.TIER_ID.toString(), "gold");
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.RESPAWN_TIME.toString(), 900L);
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.INVENTORY_SIZE.toString(), 54);
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.CONFIGURED.toString(), true);
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.DISPLAY_NAME.toString(), "&cVault");

		ItemBuilder read = new ItemBuilder(wandStack);
		assertEquals("armory", read.getStringTagData(LootChestWandTag.LOOT_TABLE_ID.toString()));
		assertEquals("gold", read.getStringTagData(LootChestWandTag.TIER_ID.toString()));
		assertEquals(900L, ((Number) read.getTagData(LootChestWandTag.RESPAWN_TIME.toString())).longValue());
		assertEquals(54, read.getIntegerTagData(LootChestWandTag.INVENTORY_SIZE.toString()));
		assertEquals(Boolean.TRUE, read.getTagData(LootChestWandTag.CONFIGURED.toString()));
		assertEquals("&cVault", read.getStringTagData(LootChestWandTag.DISPLAY_NAME.toString()));
	}

	@Test
	@DisplayName("T-27: an old wand (tags in the NBTAPI root only) takes every edit and keeps no stale root copy")
	void setWandNBT_oldWandReadsBackAndDropsTheRootCopy() throws Exception {
		OldRootNbtAccessor tags = new OldRootNbtAccessor();
		NbtBridge.reset();
		NbtBridge.install(tags);

		LootChestWand wand      = new LootChestWand(mock(JavaPlugin.class), mock(LootChestManager.class), "glw");
		ItemStack     wandStack = new ItemStack(Material.STICK);
		Map<String, Object> root = tags.rootOf(wandStack);
		root.put(LootChestWandTag.WAND_KEY.toString(), true);
		root.put(LootChestWandTag.CONFIGURED.toString(), false);
		root.put(LootChestWandTag.LOOT_TABLE_ID.toString(), "old");
		root.put(LootChestWandTag.TIER_ID.toString(), "old");
		root.put(LootChestWandTag.RESPAWN_TIME.toString(), 300L);
		root.put(LootChestWandTag.INVENTORY_SIZE.toString(), 27);
		root.put(LootChestWandTag.DISPLAY_NAME.toString(), "&eLoot Chest");

		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getItem(WAND_SLOT)).thenReturn(wandStack);

		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.LOOT_TABLE_ID.toString(), "armory");
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.TIER_ID.toString(), "gold");
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.RESPAWN_TIME.toString(), 900L);
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.INVENTORY_SIZE.toString(), 54);
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.CONFIGURED.toString(), true);
		invokeSetWandNBT(wand, player, WAND_SLOT, LootChestWandTag.DISPLAY_NAME.toString(), "&cVault");

		ItemBuilder read = new ItemBuilder(wandStack);
		assertEquals("armory", read.getStringTagData(LootChestWandTag.LOOT_TABLE_ID.toString()));
		assertEquals("gold", read.getStringTagData(LootChestWandTag.TIER_ID.toString()));
		assertEquals(900L, ((Number) read.getTagData(LootChestWandTag.RESPAWN_TIME.toString())).longValue());
		assertEquals(54, read.getIntegerTagData(LootChestWandTag.INVENTORY_SIZE.toString()));
		assertEquals(Boolean.TRUE, read.getTagData(LootChestWandTag.CONFIGURED.toString()));
		assertEquals("&cVault", read.getStringTagData(LootChestWandTag.DISPLAY_NAME.toString()));
		// every edited setting left the root; only the untouched wand marker is still old
		assertEquals(Map.of(LootChestWandTag.WAND_KEY.toString(), true), root);
	}

	private static void invokeUpdateWandLore(LootChestWand wand, Player player, int wandSlot) throws Exception {
		Method method = LootChestWand.class.getDeclaredMethod("updateWandLore", Player.class, int.class);
		method.setAccessible(true);
		method.invoke(wand, player, wandSlot);
	}

	private static void invokeSetWandNBT(LootChestWand wand, Player player, int wandSlot, String key, Object value)
			throws Exception {
		Method method = LootChestWand.class.getDeclaredMethod("setWandNBT", Player.class, int.class, String.class,
		                                                      Object.class);
		method.setAccessible(true);
		method.invoke(wand, player, wandSlot, key, value);
	}

	private static void invokeHandleInvSizeChange(LootChestWand wand, Player player, boolean increase,
	                                              String fillMaterial, String fillName, int wandSlot)
			throws Exception {
		Method method = LootChestWand.class.getDeclaredMethod("handleInvSizeChange", Player.class, boolean.class,
		                                                      String.class, String.class, int.class);
		method.setAccessible(true);
		method.invoke(wand, player, increase, fillMaterial, fillName, wandSlot);
	}

	/** Same tag shape {@link LootChestWand#createWand()} stamps, built by hand to dodge {@code XMaterial}. */
	private static ItemStack taggedWandItem() {
		ItemStack stack = new ItemStack(Material.STICK);
		new ItemBuilder(stack).addTag(LootChestWandTag.WAND_KEY.toString(), true)
		                      .addTag(LootChestWandTag.CONFIGURED.toString(), false)
		                      .addTag(LootChestWandTag.LOOT_TABLE_ID.toString(), "")
		                      .addTag(LootChestWandTag.TIER_ID.toString(), "")
		                      .addTag(LootChestWandTag.RESPAWN_TIME.toString(), 300L)
		                      .addTag(LootChestWandTag.INVENTORY_SIZE.toString(), 27)
		                      .addTag(LootChestWandTag.DISPLAY_NAME.toString(), "&eLoot Chest");
		return stack;
	}

	/**
	 * Minimal {@link ItemNbtAccessor} double keyed by stack <em>identity</em>, unlike {@code keystone-testkit}'s
	 * {@code RecordingNbtAccessor}, which keys by tag name alone and so cannot keep {@code notAWand} and {@code
	 * wandInMainHand}'s tag state apart — this test needs two independently-built stacks to carry independent tag
	 * state at once. See {@code ItemDefinitionSimilarityTest}'s javadoc for the same finding.
	 */
	private static final class PerStackNbtAccessor implements ItemNbtAccessor {

		private final Map<ItemStack, Map<String, Object>> storage = new IdentityHashMap<>();

		private Map<String, Object> tagsOf(ItemStack stack) {
			return storage.computeIfAbsent(stack, s -> new HashMap<>());
		}

		@Override
		public boolean isAvailable() {
			return true;
		}

		@Override
		public boolean has(ItemStack stack, String tag) {
			return tagsOf(stack).containsKey(tag);
		}

		@Override
		@Nullable
		public Object get(ItemStack stack, String tag) {
			return tagsOf(stack).get(tag);
		}

		@Override
		@Nullable
		public String getString(ItemStack stack, String tag) {
			Object value = tagsOf(stack).get(tag);
			return value == null ? null : String.valueOf(value);
		}

		@Override
		public int getInt(ItemStack stack, String tag) {
			Object value = tagsOf(stack).get(tag);
			return value instanceof Number number ? number.intValue() : 0;
		}

		@Override
		public void set(ItemStack stack, String tag, NbtType type, @Nullable Object value) {
			tagsOf(stack).put(tag, value);
		}

		@Override
		public void remove(ItemStack stack, String tag) {
			tagsOf(stack).remove(tag);
		}

		@Override
		@Nullable
		public String describe(ItemStack stack) {
			return "recorded" + tagsOf(stack);
		}
	}

	/**
	 * T-27: a double with Keystone 2.0.0's two stores per stack - the old NBTAPI root and the new PDC. A read takes the
	 * PDC value over the root one; a write goes to the PDC and drops the root copy, as {@code NativeNbtAccessor} does.
	 */
	private static final class OldRootNbtAccessor implements ItemNbtAccessor {

		private final Map<ItemStack, Map<String, Object>> root = new IdentityHashMap<>();
		private final Map<ItemStack, Map<String, Object>> pdc  = new IdentityHashMap<>();

		Map<String, Object> rootOf(ItemStack stack) {
			return root.computeIfAbsent(stack, s -> new HashMap<>());
		}

		private Map<String, Object> pdcOf(ItemStack stack) {
			return pdc.computeIfAbsent(stack, s -> new HashMap<>());
		}

		@Nullable
		private Object lookup(ItemStack stack, String tag) {
			Object value = pdcOf(stack).get(tag);
			return value != null ? value : rootOf(stack).get(tag);
		}

		@Override
		public boolean isAvailable() {
			return true;
		}

		@Override
		public boolean has(ItemStack stack, String tag) {
			return lookup(stack, tag) != null;
		}

		@Override
		@Nullable
		public Object get(ItemStack stack, String tag) {
			return lookup(stack, tag);
		}

		@Override
		@Nullable
		public String getString(ItemStack stack, String tag) {
			Object value = lookup(stack, tag);
			return value == null ? null : String.valueOf(value);
		}

		@Override
		public int getInt(ItemStack stack, String tag) {
			return lookup(stack, tag) instanceof Number number ? number.intValue() : 0;
		}

		@Override
		public void set(ItemStack stack, String tag, NbtType type, @Nullable Object value) {
			pdcOf(stack).put(tag, value);
			rootOf(stack).remove(tag);
		}

		@Override
		public void remove(ItemStack stack, String tag) {
			pdcOf(stack).remove(tag);
			rootOf(stack).remove(tag);
		}

		@Override
		@Nullable
		public String describe(ItemStack stack) {
			return "root" + rootOf(stack) + " pdc" + pdcOf(stack);
		}
	}

}
