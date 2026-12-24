package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventory;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryMergeTest.FakeInventory;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryMergeTest.Stack;
import org.luckyraven.gangland.item.unique.UniqueItem;
import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
import org.luckyraven.keystone.item.nbt.ItemNbtAccessor;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T-24 (phase H23): the seized restore recognises a unique item by identity - the same registered {@link UniqueItem}
 * {@code matches} both stacks - not by {@code isSimilar}. After the Keystone 2.0.0 upgrade an old (NBTAPI root) and a
 * new (PDC) copy of the same phone are not {@code isSimilar}, and the conversion may move nothing (fallback mode), so
 * the dedupe must not depend on it. Foreign stacks are never merged on a {@code uniqueItem} that is not text.
 */
@DisplayName("GanglandSeizedInventoryService - unique items deduped by identity (T-24)")
class GanglandSeizedInventoryUniqueTest {

	private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-00000000a224");

	private final IRepository<SeizedInventory> repository = mock(IRepository.class);
	private final World                        world      = mock(World.class);
	private final FakeInventory                inv        = new FakeInventory();
	private final Player                       player     = mock(Player.class);

	private ItemNbtAccessor                tags;
	private GanglandSeizedInventoryService service;

	@BeforeEach
	void setUp() {
		tags = GanglandSeizedInventoryMergeTest.stackTags();
		NbtBridge.install(tags);
		when(repository.loadAll()).thenReturn(List.of());
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		when(player.getInventory()).thenReturn(inv.mock);
		when(player.getWorld()).thenReturn(world);
		when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
		UniqueItemRegistry registry = GanglandSeizedInventoryMergeTest.registry();
		when(registry.getUniqueItem("gasoline")).thenReturn(
				UniqueItem.builder().uniqueItem("gasoline").material(Material.BUCKET).name("gasoline")
				          .allowDuplicates(true).build());
		service = new GanglandSeizedInventoryService(repository, registry);
	}

	@AfterEach
	void tearDown() {
		NbtBridge.reset();
	}

	private void seize(Stack seized, Stack gained) {
		inv.items[0] = seized;
		service.snapshot(player);
		inv.mock.clear();
		inv.items[0] = gained;
		service.restore(player);
	}

	@Test
	@DisplayName("an old seized phone and a new phone gained in jail (not isSimilar, migrate false) leave one phone")
	void oldSeized_newGained_onePhone() {
		seize(new Stack(Material.COMPASS, 1, "phone|old"), new Stack(Material.COMPASS, 1, "phone"));

		assertEquals(1, inv.count(Material.COMPASS), inv.totals().toString());
		verify(world, never()).dropItemNaturally(any(), any());
	}

	@Test
	@DisplayName("the reverse: a new seized phone and an old phone gained in jail leave one phone")
	void newSeized_oldGained_onePhone() {
		seize(new Stack(Material.COMPASS, 1, "phone"), new Stack(Material.COMPASS, 1, "phone|old"));

		assertEquals(1, inv.count(Material.COMPASS), inv.totals().toString());
	}

	@Test
	@DisplayName("two foreign items whose uniqueItem is not text (reads as \"\") are both kept")
	void foreignNonText_bothKept() {
		seize(new Stack(Material.COMPASS, 1, "int:1"), new Stack(Material.COMPASS, 1, "int:2"));

		assertEquals(2, inv.count(Material.COMPASS), inv.totals().toString());
	}

	@Test
	@DisplayName("the same uniqueItem on another material is another item: both are kept")
	void sameKeyOtherMaterial_bothKept() {
		seize(new Stack(Material.COMPASS, 1, "phone"), new Stack(Material.STONE, 1, "phone"));

		assertEquals(1, inv.count(Material.COMPASS), inv.totals().toString());
		assertEquals(1, inv.count(Material.STONE), inv.totals().toString());
	}

	@Test
	@DisplayName("an unregistered uniqueItem gained in jail is kept even when the seized copy is isSimilar")
	void unregisteredKey_isKept() {
		seize(new Stack(Material.COMPASS, 1, "radio"), new Stack(Material.COMPASS, 1, "radio"));

		assertEquals(2, inv.count(Material.COMPASS), inv.totals().toString());
	}

	@Test
	@DisplayName("the restored phone is converted with every builder tag name; a foreign stack never is")
	void restore_convertsRegisteredStacksOnly() {
		inv.items[1] = new Stack(Material.COMPASS, 1, "int:1");
		seize(new Stack(Material.COMPASS, 1, "phone|old"), new Stack(Material.STONE, 1, "radio"));

		verify(tags, atLeastOnce()).migrate(argThat(stack -> stack instanceof Stack s && s.tag().startsWith("phone")),
		                                    eq(UniqueItem.TAG_NAMES));
		verify(tags, never()).migrate(argThat(stack -> stack instanceof Stack s && !s.tag().startsWith("phone")),
		                              any());
		assertFalse(inv.totals().isEmpty());
	}

	@Test
	@DisplayName("an Allow_Duplicates item gained in jail is kept beside the seized copy (gasoline cans)")
	void allowDuplicates_jailCopyIsKept() {
		seize(new Stack(Material.BUCKET, 1, "gasoline|6000"), new Stack(Material.BUCKET, 1, "gasoline|1200"));

		assertEquals(2, inv.count(Material.BUCKET), inv.totals().toString());
	}
}
