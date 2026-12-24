package org.luckyraven.gangland.item.unique;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.item.configuration.UniqueItemAddon;
import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.gangland.item.support.PerStackNbtAccessor;
import org.luckyraven.keystone.item.nbt.ItemNbtAccessor;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.permission.PermissionManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase H23 (Keystone 2.0.0): a unique item NBTAPI wrote keeps its tags in the old custom root until something
 * converts it. {@link UniqueItem#TAG_NAMES} names every tag {@link UniqueItem#buildItem} writes, and the conversion
 * moves them only on a stack that a registered unique item {@link UniqueItem#matches} - never on the mere presence
 * of a {@code uniqueItem} tag, which another plugin may write too.
 */
@DisplayName("UniqueItem - tag names and the conversion of old stacks (H23)")
class UniqueItemTagConversionTest {

	private static final Path SHIPPED = Path.of("../../gangland-impl/src/main/resources/items/unique_items.yml");

	@BeforeAll
	static void bukkit() {
		BukkitRegistryFixture.install();
	}

	private PerStackNbtAccessor accessor;
	private UniqueItemRegistry  registry;
	private UniqueItem          phone;

	@BeforeEach
	void setUp() {
		accessor = new PerStackNbtAccessor();
		NbtBridge.install(accessor);
		phone    = UniqueItem.builder().uniqueItem("phone").material(Material.COMPASS).name("phone").build();
		registry = mock(UniqueItemRegistry.class);
		when(registry.getUniqueItem("phone")).thenReturn(phone);
	}

	@AfterEach
	void tearDown() {
		NbtBridge.reset();
	}

	private ItemStack tagged(Material material, Object uniqueItem) {
		ItemStack stack = mock(ItemStack.class);
		when(stack.getType()).thenReturn(material);
		accessor.put(stack, UniqueItemKeys.UNIQUE_ITEM_KEY, uniqueItem);
		return stack;
	}

	@Test
	@DisplayName("T-25: for every shipped unique item, fuel can included, each tag buildItem writes is in TAG_NAMES")
	void shippedItems_everyWrittenTag_isInTheConstant() throws Exception {
		assertTrue(Files.isRegularFile(SHIPPED), "shipped config not found at " + SHIPPED.toAbsolutePath());
		YamlConfiguration config = new YamlConfiguration();
		config.loadFromString(Files.readString(SHIPPED));

		PermissionManager permissions = mock(PermissionManager.class);
		when(permissions.resolve(anyString())).thenAnswer(call -> call.getArgument(0));
		FileManager files   = mock(FileManager.class);
		FileHandler handler = mock(FileHandler.class);
		when(files.getFile("unique_items")).thenReturn(handler);
		when(handler.getFileConfiguration()).thenReturn(config);
		when(Bukkit.getServer().getPluginManager()).thenReturn(mock(PluginManager.class));

		UniqueItemAddon addon = new UniqueItemAddon(permissions, files, mock(FuelService.class), null);
		addon.initialize();

		assertFalse(addon.getUniqueItems().isEmpty(), "the shipped config loaded no unique item");
		boolean sawFuel = false;
		for (UniqueItem item : addon.getUniqueItems().values()) {
			ItemStack built   = item.buildItem();
			Set<String> names = accessor.tagsOf(built).keySet();
			assertTrue(UniqueItem.TAG_NAMES.containsAll(names),
			           item.getUniqueItem() + " writes " + names + ", the constant has " + UniqueItem.TAG_NAMES);
			sawFuel |= item.getFuel() != null;
		}
		assertTrue(sawFuel, "the shipped config has a fuel can, so the fuel tags are exercised");
	}

	@Test
	@DisplayName("TAG_NAMES lists the five names the builder writes, uniqueItem first")
	void tagNames_areTheFiveBuilderNames() {
		assertEquals(List.of("uniqueItem", "loot_key", "fuel", "fuel_current", "fuel_max"), UniqueItem.TAG_NAMES);
	}

	@Test
	@DisplayName("identify: a stack is the registered item whose key and material it carries, and nothing else")
	void identify_byKeyAndMaterial() {
		assertSame(phone, UniqueItem.identify(registry, tagged(Material.COMPASS, "phone")));
		assertNull(UniqueItem.identify(registry, tagged(Material.STONE, "phone")), "another material");
		assertNull(UniqueItem.identify(registry, tagged(Material.COMPASS, "radio")), "an unregistered key");
		assertNull(UniqueItem.identify(registry, mock(ItemStack.class)), "no tag");
		assertNull(UniqueItem.identify(registry, null));
	}

	@Test
	@DisplayName("identify: a uniqueItem tag that is not text reads as \"\" and is no registered item")
	void identify_nonTextValue_isNothing() {
		ItemNbtAccessor nonText = mock(ItemNbtAccessor.class);
		when(nonText.has(any(), eq(UniqueItemKeys.UNIQUE_ITEM_KEY))).thenReturn(true);
		when(nonText.getString(any(), eq(UniqueItemKeys.UNIQUE_ITEM_KEY))).thenReturn("");
		NbtBridge.install(nonText);
		ItemStack foreign = mock(ItemStack.class);
		when(foreign.getType()).thenReturn(Material.COMPASS);

		assertNull(UniqueItem.identify(registry, foreign));
		assertFalse(UniqueItem.convert(registry, foreign));
		verify(nonText, never()).migrate(any(), any());
	}

	@Test
	@DisplayName("convert: a registered item migrates exactly TAG_NAMES; a foreign or mismatched stack is never touched")
	void convert_onlyOnIdentity() {
		ItemStack mine      = tagged(Material.COMPASS, "phone");
		ItemStack foreign   = tagged(Material.COMPASS, "radio");
		ItemStack wrongType = tagged(Material.STONE, "phone");
		accessor.migrateAnswer = true;

		assertTrue(UniqueItem.convert(registry, mine));
		assertFalse(UniqueItem.convert(registry, foreign));
		assertFalse(UniqueItem.convert(registry, wrongType));
		assertFalse(UniqueItem.convert(registry, null));

		assertEquals(1, accessor.migrations.size(), accessor.migrations.toString());
		assertSame(mine, accessor.migrations.get(0).getKey());
		assertEquals(UniqueItem.TAG_NAMES, accessor.migrations.get(0).getValue());
	}

	@Test
	@DisplayName("convertAll: a converted slot is written back with setItem; others and a null inventory are left")
	void convertAll_writesBackChangedSlots() {
		ItemStack   mine    = tagged(Material.COMPASS, "phone");
		ItemStack   foreign = tagged(Material.COMPASS, "radio");
		Inventory   inventory = mock(Inventory.class);
		when(inventory.getContents()).thenReturn(new ItemStack[]{null, foreign, mine});
		accessor.migrateAnswer = true;

		UniqueItem.convertAll(registry, inventory);
		UniqueItem.convertAll(registry, null);

		verify(inventory).setItem(2, mine);
		verify(inventory, never()).setItem(eq(1), any());
		verify(inventory, never()).setItem(eq(0), any());
	}

	@Test
	@DisplayName("convertAll: when migrate changes nothing, no slot is written")
	void convertAll_unchanged_writesNothing() {
		ItemStack mine      = tagged(Material.COMPASS, "phone");
		Inventory inventory = mock(Inventory.class);
		when(inventory.getContents()).thenReturn(new ItemStack[]{mine});

		UniqueItem.convertAll(registry, inventory);

		assertEquals(1, accessor.migrations.size());
		verify(inventory, never()).setItem(any(Integer.class), any());
	}
}
