package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventory;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
import org.luckyraven.gangland.item.unique.UniqueItem;
import org.luckyraven.keystone.item.nbt.ItemNbtAccessor;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.io.IOException;
import java.io.NotSerializableException;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, P-QP02-3 (T-1195): a release returns the seized items AND keeps what the player gained in
 * jail. The inventory is a stateful fake with the real Spigot 1.16 shape ({@code getContents()} = 36 storage + 4 armour
 * + offhand, so the armour and the offhand must not be counted twice), the stacks are serializable fakes so the real
 * snapshot/restore code runs without a server. {@link FakeInventory} and {@link Stack} are shared by the other
 * cnc232-arrest tests.
 */
@DisplayName("GanglandSeizedInventoryService - release merges what was gained in jail")
public class GanglandSeizedInventoryMergeTest {

	private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-00000000a232");

	private final IRepository<SeizedInventory> repository = mock(IRepository.class);
	private final World                        world      = mock(World.class);
	private final Location                     feet       = new Location(world, 1, 64, 1);
	private final FakeInventory                inv        = new FakeInventory();
	private final Player                       player     = mock(Player.class);

	private final UniqueItemRegistry           registry   = registry();
	private GanglandSeizedInventoryService service;

	/** A registry holding one unique item, the phone: {@code uniqueItem} "phone" on a COMPASS. */
	public static UniqueItemRegistry registry() {
		UniqueItemRegistry registry = mock(UniqueItemRegistry.class);
		UniqueItem phone = UniqueItem.builder().uniqueItem("phone").material(Material.COMPASS).name("phone").build();
		when(registry.getUniqueItem("phone")).thenReturn(phone);
		return registry;
	}

	/**
	 * A tag reader over {@link Stack#tag()}: an empty tag is no tag, {@code "int:..."} is a {@code uniqueItem} that is
	 * not text (it reads as {@code ""}, as the real accessor answers), and the part before {@code '|'} is the
	 * {@code uniqueItem} text, so {@code "phone|old"} is a phone that is not {@code isSimilar} to {@code "phone"}.
	 * {@code migrate} answers false: the fake converts nothing.
	 */
	public static ItemNbtAccessor stackTags() {
		ItemNbtAccessor accessor = mock(ItemNbtAccessor.class);
		when(accessor.has(any(), eq("uniqueItem"))).thenAnswer(
				call -> call.getArgument(0) instanceof Stack stack && !stack.tag().isEmpty());
		when(accessor.getString(any(), eq("uniqueItem"))).thenAnswer(call -> {
			if (!(call.getArgument(0) instanceof Stack stack) || stack.tag().isEmpty()) return null;
			if (stack.tag().startsWith("int:")) return "";
			int bar = stack.tag().indexOf('|');
			return bar < 0 ? stack.tag() : stack.tag().substring(0, bar);
		});
		return accessor;
	}

	/** A value-equal, serializable ItemStack stand-in: Bukkit's own serialization needs a running server. */
	public static class Stack extends ItemStack implements Serializable {

		private static final long serialVersionUID = 1L;

		private final Material material;
		private       int      amount;
		private final String   tag;

		public Stack(Material material, int amount, String tag) {
			super();
			this.material = material;
			this.amount   = amount;
			this.tag      = tag;
		}

		public Stack(Material material, int amount) {
			this(material, amount, "");
		}

		public String tag() {
			return tag;
		}

		@Override
		public Material getType() {
			return material;
		}

		@Override
		public int getAmount() {
			return amount;
		}

		@Override
		public void setAmount(int amount) {
			this.amount = amount;
		}

		@Override
		public int getMaxStackSize() {
			return 64;
		}

		@Override
		public boolean isSimilar(ItemStack stack) {
			return stack instanceof Stack other && other.material == material && other.tag.equals(tag);
		}

		@Override
		public boolean equals(Object object) {
			return object instanceof Stack other && isSimilar(other) && other.amount == amount;
		}

		@Override
		public int hashCode() {
			return material.hashCode() * 31 + amount;
		}

		@Override
		public Stack clone() {
			return new Stack(material, amount, tag);
		}

		@Override
		public String toString() {
			return material + "x" + amount + (tag.isEmpty() ? "" : "#" + tag);
		}
	}

	/** A stack that cannot be written: the snapshot of an inventory holding one fails to serialize. */
	public static final class Bomb extends Stack {

		private static final long serialVersionUID = 1L;

		public Bomb() {
			super(Material.TNT, 1);
		}

		private void writeObject(ObjectOutputStream out) throws IOException {
			throw new NotSerializableException("bomb");
		}
	}

	/**
	 * A PlayerInventory mock backed by arrays, with the 1.16 layout: slots 0-35 storage, 36-39 boots..helmet, 40
	 * offhand. {@code getContents()} returns all 41 (null for an empty slot), {@code getItemInOffHand()} never null.
	 */
	public static final class FakeInventory {

		public final ItemStack[]     items  = new ItemStack[36];
		public final ItemStack[]     armour = new ItemStack[4];
		public       ItemStack       offhand;
		public final PlayerInventory mock   = mock(PlayerInventory.class);

		public FakeInventory() {
			when(mock.getContents()).thenAnswer(call -> contents());
			when(mock.getStorageContents()).thenAnswer(call -> items.clone());
			when(mock.getArmorContents()).thenAnswer(call -> armour.clone());
			when(mock.getItemInOffHand()).thenAnswer(
					call -> offhand == null ? new Stack(Material.AIR, 0) : offhand);
			when(mock.getItem(anyInt())).thenAnswer(call -> get(call.getArgument(0)));
			when(mock.firstEmpty()).thenAnswer(call -> {
				for (int i = 0; i < items.length; i++) {
					if (items[i] == null) return i;
				}
				return -1;
			});
			org.mockito.Mockito.doAnswer(call -> {
				set(call.getArgument(0), call.getArgument(1));
				return null;
			}).when(mock).setItem(anyInt(), any());
			org.mockito.Mockito.doAnswer(call -> {
				ItemStack[] all = call.getArgument(0);
				for (int i = 0; i < 41; i++) set(i, i < all.length ? all[i] : null);
				return null;
			}).when(mock).setContents(any());
			org.mockito.Mockito.doAnswer(call -> {
				ItemStack[] all = call.getArgument(0);
				for (int i = 0; i < 4; i++) armour[i] = i < all.length ? all[i] : null;
				return null;
			}).when(mock).setArmorContents(any());
			org.mockito.Mockito.doAnswer(call -> {
				offhand = call.getArgument(0);
				return null;
			}).when(mock).setItemInOffHand(any());
			org.mockito.Mockito.doAnswer(call -> {
				java.util.Arrays.fill(items, null);
				java.util.Arrays.fill(armour, null);
				offhand = null;
				return null;
			}).when(mock).clear();
			when(mock.addItem(any(ItemStack[].class))).thenAnswer(call -> add(call.getArguments()));
		}

		private ItemStack[] contents() {
			ItemStack[] all = new ItemStack[41];
			System.arraycopy(items, 0, all, 0, 36);
			System.arraycopy(armour, 0, all, 36, 4);
			all[40] = offhand;
			return all;
		}

		private ItemStack get(int slot) {
			return slot < 36 ? items[slot] : slot < 40 ? armour[slot - 36] : offhand;
		}

		private void set(int slot, ItemStack stack) {
			if (slot < 36) items[slot] = stack;
			else if (slot < 40) armour[slot - 36] = stack;
			else offhand = stack;
		}

		/** The real addItem: top up similar partial stacks, then the first empty storage slot; the rest comes back. */
		private Map<Integer, ItemStack> add(Object[] arguments) {
			Map<Integer, ItemStack> left = new HashMap<>();
			Object[]                stacks = arguments.length == 1 && arguments[0] instanceof Object[] nested ?
			                                 nested : arguments;
			for (int n = 0; n < stacks.length; n++) {
				ItemStack stack     = (ItemStack) stacks[n];
				int       remaining = stack.getAmount();
				for (int i = 0; i < items.length && remaining > 0; i++) {
					if (items[i] != null && items[i].isSimilar(stack) && items[i].getAmount() < 64) {
						int moved = Math.min(64 - items[i].getAmount(), remaining);
						items[i].setAmount(items[i].getAmount() + moved);
						remaining -= moved;
					}
				}
				for (int i = 0; i < items.length && remaining > 0; i++) {
					if (items[i] == null) {
						ItemStack placed = stack.clone();
						placed.setAmount(Math.min(64, remaining));
						items[i] = placed;
						remaining -= placed.getAmount();
					}
				}
				if (remaining > 0) {
					ItemStack rest = stack.clone();
					rest.setAmount(remaining);
					left.put(n, rest);
				}
			}
			return left;
		}

		/** Item count per material over storage, armour and offhand, each slot once. */
		public Map<Material, Integer> totals() {
			Map<Material, Integer> totals = new TreeMap<>();
			for (ItemStack stack : contents()) {
				if (stack == null || stack.getType() == Material.AIR) continue;
				totals.merge(stack.getType(), stack.getAmount(), Integer::sum);
			}
			return totals;
		}

		public int count(Material material) {
			return totals().getOrDefault(material, 0);
		}
	}

	@BeforeEach
	void setUp() {
		NbtBridge.install(stackTags());
		when(repository.loadAll()).thenReturn(List.of());
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		when(player.getInventory()).thenReturn(inv.mock);
		when(player.getWorld()).thenReturn(world);
		when(player.getLocation()).thenReturn(feet);
		service = new GanglandSeizedInventoryService(repository, registry);
	}

	@AfterEach
	void tearDown() {
		NbtBridge.reset();
	}

	/** Seizes the current inventory and empties it, as the intake does. */
	private void seizeAndClear() {
		service.snapshot(player);
		inv.mock.clear();
	}

	@Test
	@DisplayName("items gained in jail are kept next to the seized ones (T-1195)")
	void release_keepsItemsGainedInJail() {
		inv.items[0] = new Stack(Material.IRON_SWORD, 1);
		inv.items[1] = new Stack(Material.DIRT, 32);
		seizeAndClear();
		inv.items[0] = new Stack(Material.BREAD, 3);

		assertTrue(service.restore(player));

		assertEquals(1, inv.count(Material.IRON_SWORD), inv.totals().toString());
		assertEquals(32, inv.count(Material.DIRT), inv.totals().toString());
		assertEquals(3, inv.count(Material.BREAD), inv.totals().toString());
	}

	@Test
	@DisplayName("a full inventory drops the gained stacks at the player's feet, once")
	void release_overflowDropsAtFeet() {
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);
		seizeAndClear();
		inv.items[0] = new Stack(Material.BREAD, 3);

		service.restore(player);

		assertEquals(36 * 64, inv.count(Material.DIRT));
		assertEquals(0, inv.count(Material.BREAD));
		verify(world, times(1)).dropItemNaturally(eq(feet), argThat(stack -> stack.getType() == Material.BREAD &&
		                                                                     stack.getAmount() == 3));
	}

	@Test
	@DisplayName("a unique item (the phone) the snapshot already holds is not doubled; a plain sword gained is kept")
	void release_uniquePhoneNotDoubled() {
		inv.items[0] = new Stack(Material.COMPASS, 1, "phone");
		inv.items[1] = new Stack(Material.IRON_SWORD, 1);
		seizeAndClear();
		inv.items[0] = new Stack(Material.COMPASS, 1, "phone");
		inv.items[1] = new Stack(Material.IRON_SWORD, 1);

		service.restore(player);

		assertEquals(1, inv.count(Material.COMPASS), "one phone: " + inv.totals());
		assertEquals(2, inv.count(Material.IRON_SWORD), "the sword gained in jail is kept: " + inv.totals());
		verify(world, never()).dropItemNaturally(any(), any());
	}

	@Test
	@DisplayName("a unique item gained in jail that the snapshot does not hold is kept")
	void release_uniqueItemNotInSnapshot_isKept() {
		inv.items[0] = new Stack(Material.IRON_SWORD, 1);
		seizeAndClear();
		inv.items[0] = new Stack(Material.COMPASS, 1, "phone");

		service.restore(player);

		assertEquals(1, inv.count(Material.COMPASS), inv.totals().toString());
		assertEquals(1, inv.count(Material.IRON_SWORD), inv.totals().toString());
	}

	@Test
	@DisplayName("a worn jail helmet goes into the inventory when the seized armour takes the slot back")
	void release_keptArmourPiece_goesToInventory() {
		inv.armour[3] = new Stack(Material.IRON_HELMET, 1);
		seizeAndClear();
		inv.armour[3] = new Stack(Material.LEATHER_HELMET, 1);

		service.restore(player);

		assertEquals(Material.IRON_HELMET, inv.armour[3].getType());
		assertEquals(1, inv.count(Material.LEATHER_HELMET), inv.totals().toString());
		assertEquals(1, inv.count(Material.IRON_HELMET), inv.totals().toString());
	}

	@Test
	@DisplayName("nothing gained in jail: every seized item comes back exactly once, armour and offhand included")
	void release_nothingGained_roundTripsWithoutDoubles() {
		inv.items[0]  = new Stack(Material.IRON_SWORD, 1);
		inv.armour[3] = new Stack(Material.IRON_HELMET, 1);
		inv.offhand   = new Stack(Material.SHIELD, 1);
		seizeAndClear();

		assertTrue(service.restore(player));

		assertEquals(1, inv.count(Material.IRON_SWORD), inv.totals().toString());
		assertEquals(1, inv.count(Material.IRON_HELMET), inv.totals().toString());
		assertEquals(1, inv.count(Material.SHIELD), inv.totals().toString());
		verify(world, never()).dropItemNaturally(any(), any());
	}

	@Test
	@DisplayName("a null world on overflow: nothing thrown, the seized items are back, the seizure is cleared")
	void release_overflow_nullWorld_noNpe() {
		when(player.getWorld()).thenReturn(null);
		when(player.getLocation()).thenReturn(new Location(null, 1, 64, 1));
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);
		seizeAndClear();
		inv.items[0] = new Stack(Material.BREAD, 3);

		assertTrue(service.restore(player));

		assertEquals(36 * 64, inv.count(Material.DIRT));
		assertFalse(service.has(ID));
	}

	@Test
	@DisplayName("a decode failure is still kept for the retry and drops nothing")
	void release_decodeFailure_keepsSeizureAndDropsNothing() {
		SeizedInventory broken = new SeizedInventory(ID, "@@ not a blob @@", 1L);
		when(repository.loadAll()).thenReturn(List.of(broken));
		service = new GanglandSeizedInventoryService(repository, registry);
		inv.items[0] = new Stack(Material.BREAD, 3);

		assertFalse(service.restore(player));

		assertTrue(service.has(ID));
		assertEquals(3, inv.count(Material.BREAD), "the jail inventory is untouched: " + inv.totals());
		verify(world, never()).dropItemNaturally(any(), any());
	}

	@Test
	@DisplayName("RESTORE <player> result=restored kept=<n> dropped=<n> is logged once per restore")
	void release_logsTheRestoreLine() {
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);
		seizeAndClear();
		inv.items[0] = new Stack(Material.BREAD, 3);

		try (RecordLogCapture capture = new RecordLogCapture(GanglandSeizedInventoryService.class)) {
			service.restore(player);

			List<String> lines = capture.lines("RESTORE");
			assertEquals(1, lines.size(), lines.toString());
			assertEquals("RESTORE Runner result=restored kept=1 dropped=1", lines.get(0));
		}
	}

	@Test
	@DisplayName("RESTORE ... result=none for a player with nothing seized and result=failed for a bad blob")
	void release_logsNoneAndFailed() {
		try (RecordLogCapture capture = new RecordLogCapture(GanglandSeizedInventoryService.class)) {
			service.restore(player);
			assertEquals(List.of("RESTORE Runner result=none kept=0 dropped=0"), capture.lines("RESTORE"));
		}

		when(repository.loadAll()).thenReturn(List.of(new SeizedInventory(ID, "@@ not a blob @@", 1L)));
		service = new GanglandSeizedInventoryService(repository, registry);
		try (RecordLogCapture capture = new RecordLogCapture(GanglandSeizedInventoryService.class)) {
			service.restore(player);
			List<String> lines = capture.lines("RESTORE");
			assertEquals(1, lines.size(), lines.toString());
			assertTrue(lines.get(0).startsWith("RESTORE Runner result=failed"), lines.get(0));
		}
	}

	@Test
	@DisplayName("the fake round-trips through the real snapshot blob (sanity for the other tests)")
	void fixture_snapshotBlobRoundTrips() {
		inv.items[5] = new Stack(Material.DIAMOND, 5);
		service.snapshot(player);

		assertNotNull(service.peek(ID));
	}
}
