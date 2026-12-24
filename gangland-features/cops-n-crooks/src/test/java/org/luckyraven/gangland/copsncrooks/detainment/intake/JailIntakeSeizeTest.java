package org.luckyraven.gangland.copsncrooks.detainment.intake;

import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventory;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryMergeTest.Bomb;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryMergeTest.FakeInventory;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryMergeTest.Stack;
import org.luckyraven.gangland.copsncrooks.integration.detainment.GanglandSeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfig;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.copsncrooks.wanted.heat.HeatLedger;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, P-QP02-2 (T-1194, T-1237): the intake clears the inventory only when the snapshot was
 * STORED. A FAILED or HELD snapshot leaves the inventory alone, the Paperwork goes to a free slot or the feet, and an
 * earlier unreturned snapshot is never overwritten.
 */
@DisplayName("JailIntakeService / GanglandSeizedInventoryService - the snapshot result guards the clear")
class JailIntakeSeizeTest {

	private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-00000000b232");

	private final FakeInventory     inv       = new FakeInventory();
	private final World             world     = mock(World.class);
	private final Location          feet      = new Location(world, 4, 64, 4);
	private final Stack             paperwork = new Stack(Material.WRITTEN_BOOK, 1, "paperwork");
	private final SeizedInventoryService seized = mock(SeizedInventoryService.class);
	private final Player            player    = mock(Player.class);

	private BukkitStatics  bukkit;
	private JailIntakeService intake;
	private DetainmentRegistry registry;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		when(player.isOnline()).thenReturn(true);
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		when(player.getInventory()).thenReturn(inv.mock);
		when(player.getWorld()).thenReturn(world);
		when(player.getLocation()).thenReturn(feet);

		JailRegistry jails = new JailRegistry();
		jails.setJailLocation(1, new Location(world, 0, 0, 0), 5);
		registry = new DetainmentRegistry(mock(IRepository.class), jails);
		DetainmentService  service  = mock(DetainmentService.class);
		doAnswer(call -> registry.getDetainedPlayers().put(ID, new DetainedPlayer(ID, 1, DetainmentState.JAILED)))
				.when(service).jail(eq(player), eq(1));

		PaperworkItemFactory factory = mock(PaperworkItemFactory.class);
		when(factory.create()).thenReturn(paperwork);
		when(factory.isPaperwork(any())).thenAnswer(call -> paperwork.equals(call.getArgument(0)));

		DetainmentCostsContract costs = mock(DetainmentCostsContract.class);
		when(costs.computeSentenceSeconds(any(int.class))).thenReturn(300);
		when(costs.getSentenceMultiplier(any())).thenReturn(1.0);
		when(costs.getFineMultiplier(any())).thenReturn(0.0);
		when(costs.getBailMultiplier(any())).thenReturn(1.0);
		ChaseConfigLoader chase = mock(ChaseConfigLoader.class);
		when(chase.get()).thenReturn(ChaseConfig.DEFAULT);

		intake = new JailIntakeService(service, registry, mock(JailService.class), jails, seized,
		                               mock(WantedClearContract.class), factory, costs,
		                               mock(DetainmentSoundContract.class), mock(DetainmentEconomyContract.class),
		                               chase, mock(HeatLedger.class), mock(WantedMessages.class),
		                               mock(ReleasePipeline.class));
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private long paperworkCount() {
		return java.util.Arrays.stream(inv.items).filter(stack -> stack instanceof Stack own && "paperwork".equals(own.tag()))
		                       .count();
	}

	// ------------------------------------------------------------------ the intake

	@ParameterizedTest(name = "snapshot {0}: the inventory is not cleared and the jailing still happens")
	@EnumSource(value = SeizedInventoryService.Result.class, names = {"FAILED", "HELD"})
	@DisplayName("FAILED or HELD snapshot: the inventory stays, the Paperwork goes to the first free slot")
	void notStored_inventoryUntouched_paperworkToFreeSlot(SeizedInventoryService.Result result) {
		when(seized.snapshot(player)).thenReturn(result);
		Stack sword = new Stack(Material.IRON_SWORD, 1);
		inv.items[0]  = sword;
		inv.armour[3] = new Stack(Material.IRON_HELMET, 1);

		assertTrue(intake.admit(player, true), "the player is still jailed");

		verify(inv.mock, never()).clear();
		assertSame(sword, inv.items[0], "slot 0 keeps his own item");
		assertEquals(Material.IRON_HELMET, inv.armour[3].getType());
		assertEquals(1, paperworkCount(), "the Paperwork is in a free slot");
		assertEquals(paperwork, inv.items[1]);
	}

	@Test
	@DisplayName("FAILED snapshot and a full inventory: the Paperwork is dropped at his feet, nothing is cleared")
	void notStored_fullInventory_paperworkDroppedAtFeet() {
		when(seized.snapshot(player)).thenReturn(SeizedInventoryService.Result.FAILED);
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);

		assertTrue(intake.admit(player, true));

		verify(inv.mock, never()).clear();
		assertEquals(0, paperworkCount());
		assertEquals(36 * 64, inv.count(Material.DIRT));
		verify(world, times(1)).dropItemNaturally(feet, paperwork);
	}

	@Test
	@DisplayName("T-1284: FAILED snapshot and a full inventory: the Paperwork is dropped at the cell, after the jail teleport")
	void notStored_fullInventory_paperworkDroppedAtTheCell() {
		Location cell = new Location(world, 0, 0, 0);
		// the player stands at the cell only once the jailing ran (the service row exists then)
		when(player.getLocation()).thenAnswer(call -> registry.getDetainedPlayers().containsKey(ID) ? cell : feet);
		when(seized.snapshot(player)).thenReturn(SeizedInventoryService.Result.FAILED);
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);

		assertTrue(intake.admit(player, true));

		assertEquals(36 * 64, inv.count(Material.DIRT), "nothing of his is lost");
		verify(world, times(1)).dropItemNaturally(cell, paperwork);
		verify(world, never()).dropItemNaturally(feet, paperwork);
	}

	@Test
	@DisplayName("a full inventory and a null world: nothing is thrown, nothing is cleared")
	void notStored_fullInventory_nullWorld_noNpe() {
		when(seized.snapshot(player)).thenReturn(SeizedInventoryService.Result.HELD);
		when(player.getWorld()).thenReturn(null);
		when(player.getLocation()).thenReturn(new Location(null, 4, 64, 4));
		for (int i = 0; i < 36; i++) inv.items[i] = new Stack(Material.DIRT, 64);

		assertTrue(intake.admit(player, true));

		verify(inv.mock, never()).clear();
		assertEquals(36 * 64, inv.count(Material.DIRT));
	}

	@Test
	@DisplayName("STORED snapshot (guard, shipped): the inventory is cleared and the Paperwork is in slot 0")
	void stored_clearsAndPaperworkInSlotZero() {
		when(seized.snapshot(player)).thenReturn(SeizedInventoryService.Result.STORED);
		inv.items[0] = new Stack(Material.IRON_SWORD, 1);
		inv.items[1] = new Stack(Material.DIRT, 64);

		assertTrue(intake.admit(player, true));

		verify(inv.mock).clear();
		assertEquals(paperwork, inv.items[0]);
		assertNull(inv.items[1]);
		assertEquals(0, inv.count(Material.IRON_SWORD));
		verify(world, never()).dropItemNaturally(any(), any());
	}

	// ------------------------------------------------------------------ the service result

	private GanglandSeizedInventoryService service(IRepository<SeizedInventory> repository) {
		return new GanglandSeizedInventoryService(repository, mock(UniqueItemRegistry.class));
	}

	@SuppressWarnings("unchecked")
	private IRepository<SeizedInventory> repository(SeizedInventory... existing) {
		IRepository<SeizedInventory> repository = mock(IRepository.class);
		when(repository.loadAll()).thenReturn(List.of(existing));
		return repository;
	}

	@Test
	@DisplayName("snapshot returns STORED, caches and saves the entry for a clean inventory (guard)")
	void service_stored() {
		IRepository<SeizedInventory> repository = repository();
		GanglandSeizedInventoryService service  = service(repository);
		inv.items[0] = new Stack(Material.IRON_SWORD, 1);

		assertEquals(SeizedInventoryService.Result.STORED, service.snapshot(player));

		assertTrue(service.has(ID));
		verify(repository).save(any());
	}

	@Test
	@DisplayName("an earlier unreturned snapshot is HELD: never overwritten, never saved over (T-1237)")
	void service_snapshotHeld_neverOverwritten() {
		SeizedInventory              earlier    = new SeizedInventory(ID, "earlier blob", 1L);
		IRepository<SeizedInventory> repository = repository(earlier);
		GanglandSeizedInventoryService service  = service(repository);
		inv.items[0] = new Stack(Material.BREAD, 3);

		try (RecordLogCapture capture = new RecordLogCapture(GanglandSeizedInventoryService.class)) {
			assertEquals(SeizedInventoryService.Result.HELD, service.snapshot(player));

			List<String> errors = capture.lines("Seized inventory of Runner is still held");
			assertEquals(1, errors.size(), errors.toString());
		}

		assertSame(earlier, service.peek(ID));
		assertEquals("earlier blob", service.peek(ID).getSerializedContents());
		verify(repository, never()).save(any());
	}

	@Test
	@DisplayName("an inventory that cannot be serialized is FAILED: nothing stored, ERROR names the player (T-1194)")
	void service_serializeFailure_isFailed() {
		IRepository<SeizedInventory> repository = repository();
		GanglandSeizedInventoryService service  = service(repository);
		inv.items[0] = new Bomb();

		try (RecordLogCapture capture = new RecordLogCapture(GanglandSeizedInventoryService.class)) {
			assertEquals(SeizedInventoryService.Result.FAILED, service.snapshot(player));

			List<String> errors = capture.lines("Failed to serialize inventory for Runner");
			assertEquals(1, errors.size(), errors.toString());
		}
		assertFalse(service.has(ID));
		verify(repository, never()).save(any());
	}

	@Test
	@DisplayName("SEIZE <player> result=<stored|failed|held> is logged once per snapshot")
	void service_logsTheSeizeLine() {
		GanglandSeizedInventoryService service = service(repository());
		try (RecordLogCapture capture = new RecordLogCapture(GanglandSeizedInventoryService.class)) {
			inv.items[0] = new Stack(Material.BREAD, 3);
			service.snapshot(player);
			service.snapshot(player);
			inv.items[1] = new Bomb();
			service(repository()).snapshot(player);

			assertEquals(List.of("SEIZE Runner result=stored", "SEIZE Runner result=held",
			                     "SEIZE Runner result=failed"), capture.lines("SEIZE"));
		}
	}
}
