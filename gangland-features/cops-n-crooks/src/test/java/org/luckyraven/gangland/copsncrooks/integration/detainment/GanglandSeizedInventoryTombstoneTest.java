package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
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
import org.luckyraven.gangland.item.unique.UniqueItemUtil;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 pre-gate, T-1283 and T-1282: Keystone does not order {@code delete(x)} after an in-flight async upsert of
 * {@code x} (C-123), so the seized row can come back after restore()/clear(). The service re-deletes the rows it
 * removed on the next sweep (the data supplier). And T-1282: a deferred restore keeps the overflow until
 * {@code dropOverflow}.
 */
@DisplayName("GanglandSeizedInventoryService - removed rows are deleted again on the next sweep; overflow is deferred")
class GanglandSeizedInventoryTombstoneTest {

	private static final UUID ID    = UUID.fromString("00000000-0000-0000-0000-00000000e283");
	private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-00000000e284");

	@SuppressWarnings("unchecked")
	private final IRepository<SeizedInventory> repository = mock(IRepository.class);
	private final World                        world      = mock(World.class);
	private final Location                     feet       = new Location(world, 1, 64, 1);
	private final Location                     exit       = new Location(world, 90, 64, 90);
	private final FakeInventory                inv        = new FakeInventory();
	private final Player                       player     = mock(Player.class);

	private MockedStatic<UniqueItemUtil>   unique;
	private GanglandSeizedInventoryService service;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		unique = mockStatic(UniqueItemUtil.class);
		unique.when(() -> UniqueItemUtil.isUniqueItem(any())).thenReturn(false);
		when(repository.loadAll()).thenReturn(List.of());
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		when(player.getInventory()).thenReturn(inv.mock);
		when(player.getWorld()).thenReturn(world);
		when(player.getLocation()).thenReturn(feet);
		service = new GanglandSeizedInventoryService(repository, mock(UniqueItemRegistry.class));
	}

	@AfterEach
	void tearDown() {
		unique.close();
	}

	@SuppressWarnings("unchecked")
	private Supplier<Collection<SeizedInventory>> supplier() {
		ArgumentCaptor<Supplier<Collection<SeizedInventory>>> captor = ArgumentCaptor.forClass(Supplier.class);
		verify(repository).setDataSupplier(captor.capture());
		return captor.getValue();
	}

	private void seizeAndClear() {
		inv.items[0] = new Stack(Material.IRON_SWORD, 1);
		service.snapshot(player);
		inv.mock.clear();
	}

	private static Set<UUID> ids(Collection<SeizedInventory> rows) {
		Set<UUID> ids = new HashSet<>();
		rows.forEach(row -> ids.add(row.getPlayerId()));
		return ids;
	}

	@Test
	@DisplayName("a restored row is deleted again on the next sweep, once the first delete was raced by an upsert")
	void restore_rowDeletedAgainOnTheNextSweep() {
		seizeAndClear();
		service.restore(player);
		verify(repository, times(1)).delete(argThat(row -> row.getPlayerId().equals(ID)));

		Collection<SeizedInventory> sweep = supplier().get();

		assertTrue(ids(sweep).isEmpty(), "the supplier never offers the removed row for an upsert");
		verify(repository, times(2)).delete(argThat(row -> row.getPlayerId().equals(ID)));
	}

	@Test
	@DisplayName("a cleared row is deleted again on the next sweep")
	void clear_rowDeletedAgainOnTheNextSweep() {
		seizeAndClear();
		service.clear(ID);

		supplier().get();

		verify(repository, times(2)).delete(argThat(row -> row.getPlayerId().equals(ID)));
	}

	@Test
	@DisplayName("the second delete is the last one: a third sweep does not delete again")
	void secondSweep_doesNotDeleteAgain() {
		seizeAndClear();
		service.clear(ID);
		Supplier<Collection<SeizedInventory>> supplier = supplier();

		supplier.get();
		supplier.get();

		verify(repository, times(2)).delete(argThat(row -> row.getPlayerId().equals(ID)));
	}

	@Test
	@DisplayName("a player arrested again keeps his new row: the sweep offers it and does not delete it")
	void reArrested_newRowSurvivesTheSweep() {
		seizeAndClear();
		service.restore(player);
		inv.items[0] = new Stack(Material.DIAMOND, 2);
		service.snapshot(player);

		Collection<SeizedInventory> sweep = supplier().get();

		assertEquals(Set.of(ID), ids(sweep));
		verify(repository, times(1)).delete(argThat(row -> row.getPlayerId().equals(ID)));
	}

	@Test
	@DisplayName("a sweep delete that failed is retried on the next sweep, then not again")
	void failedSweepDelete_isRetried() {
		seizeAndClear();
		doNothing().doThrow(new IllegalStateException("db down")).doNothing().when(repository).delete(any());
		service.clear(ID);
		Supplier<Collection<SeizedInventory>> supplier = supplier();

		supplier.get();
		supplier.get();
		supplier.get();

		verify(repository, times(3)).delete(argThat(row -> row.getPlayerId().equals(ID)));
	}

	@Test
	@DisplayName("a first delete that throws does not escape clear(); the next sweep deletes the row")
	void failedFirstDelete_doesNotEscape_andIsRetried() {
		seizeAndClear();
		doThrow(new IllegalStateException("db down")).doNothing().when(repository).delete(any());

		service.clear(ID);
		supplier().get();

		verify(repository, times(2)).delete(argThat(row -> row.getPlayerId().equals(ID)));
	}

	@Test
	@DisplayName("a sweep with nothing removed deletes nothing")
	void noRemoval_noDelete() {
		seizeAndClear();

		supplier().get();

		verify(repository, never()).delete(any());
		verify(repository, never()).delete(argThat(row -> row.getPlayerId().equals(OTHER)));
	}

	@Test
	@DisplayName("T-1282: a deferred restore keeps the stacks that do not fit; dropOverflow drops them where he stands then")
	void deferredRestore_dropsTheOverflowOnlyAfterDropOverflow() {
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);
		service.snapshot(player);
		inv.mock.clear();
		inv.items[0] = new Stack(Material.BREAD, 3);

		service.deferOverflow(player);
		service.restore(player);

		verify(world, never()).dropItemNaturally(any(), any());

		when(player.getLocation()).thenReturn(exit);
		service.dropOverflow(player);

		verify(world, times(1)).dropItemNaturally(eq(exit), argThat(stack -> stack.getType() == Material.BREAD &&
		                                                                    stack.getAmount() == 3));
		verify(world, never()).dropItemNaturally(eq(feet), any());
		service.dropOverflow(player);
		verify(world, times(1)).dropItemNaturally(any(), any());
	}
}
