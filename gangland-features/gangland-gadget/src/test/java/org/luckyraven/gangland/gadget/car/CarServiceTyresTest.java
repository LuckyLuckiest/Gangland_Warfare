package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.gangland.gadget.car.config.CarAddon;
import org.luckyraven.gangland.gadget.car.message.CarMessageContract;
import org.luckyraven.gangland.gadget.car.message.TyreMessages;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.gadget.item.CarItemRefresher;
import org.luckyraven.gangland.gadget.listener.car.CarInteractListener;
import org.luckyraven.gangland.gadget.listener.car.CarSpikeListener;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.nms.input.PlayerInputInterceptor;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.RecordingNbtAccessor;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Garages G2: a flat tyre stays with the car on its item, and only {@link CarService#fitTyres} takes it off. The
 * service, the registry and the sessions are real; the cart is a mock.
 */
@DisplayName("CarService - repair, new tyres, and a flat tyre that survives pick-up")
class CarServiceTyresTest {

	private static final CarTyres SHOT = CarTyres.of(0.5, List.of("Front_Tyre_Left"));
	/** Hit once and still holding: not flat, one entry with its count. */
	private static final CarTyres HIT  = CarTyres.of(1.0, List.of("Front_Tyre_Left:1"));
	private static final UUID     ID   = UUID.randomUUID();

	private final VehicleRegistry            registry = new VehicleRegistry();
	private final RecordingNbtAccessor       nbt      = new RecordingNbtAccessor();
	private final Map<NamespacedKey, Object> pdc      = new HashMap<>();

	private BukkitStatics                        bukkit;
	private MockedStatic<PlayerInputInterceptor> interceptor;
	private IRepository<ParkedCar>               repository;
	private CarService                           carService;
	private World                                world;
	private Chunk                                chunk;
	private Minecart                             cart;
	private Player                               player;
	private NamespacedKey                        flatKey;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();
		NbtBridge.install(nbt);
		bukkit      = BukkitStatics.install();
		interceptor = mockStatic(PlayerInputInterceptor.class);
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		bukkit.statics().when(Bukkit::getItemFactory).thenReturn(mock(ItemFactory.class));
		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong()))
				.thenReturn(mock(BukkitTask.class));
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);

		cart = mock(Minecart.class);
		when(cart.getUniqueId()).thenReturn(ID);
		when(cart.isValid()).thenReturn(true);
		when(cart.getVelocity()).thenReturn(new Vector());
		when(cart.getPersistentDataContainer()).thenReturn(FakePdc.create(pdc));
		world = mock(World.class);
		when(world.getName()).thenReturn("world");
		when(world.spawn(any(Location.class), eq(Minecart.class))).thenReturn(cart);
		when(cart.getLocation()).thenAnswer(invocation -> at());
		chunk = mock(Chunk.class);
		when(chunk.getEntities()).thenReturn(new Entity[0]);
		when(world.getChunkAt(any(Location.class))).thenReturn(chunk);
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.getLocation()).thenAnswer(invocation -> at());
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(inventory.addItem(any(ItemStack.class))).thenReturn(new HashMap<>());
		when(player.getInventory()).thenReturn(inventory);

		CarManager types = mock(CarManager.class);
		when(types.getCar("sports_car")).thenAnswer(invocation -> car());
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		flatKey    = new NamespacedKey(plugin, "car_flat");
		repository = mock(IRepository.class);
		carService = new CarService(types, registry, plugin, repository, mock(FuelService.class),
		                            mock(GadgetPhysicsConfig.class));
	}

	@AfterEach
	void tearDown() {
		interceptor.close();
		bukkit.close();
		NbtBridge.reset();
	}

	private static Car car() {
		return Car.builder().carId("sports_car").displayName("Sports Car").itemMaterial(Material.MINECART)
		          .lore(List.of()).maxSpeed(0.8).maxDurability(500).build();
	}

	private Location at() {
		return new Location(world, 0.5, 64, 0.5);
	}

	private void place(int durability, CarTyres tyres) {
		assertTrue(carService.placeCar(player, "sports_car", at(), 0, 0, durability, null, CarPaint.NONE, tyres));
	}

	private ParkedCar record() {
		return carService.getParkedCarRecords().get(ID);
	}

	private ParkedCar saved() {
		ArgumentCaptor<ParkedCar> captor = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, atLeastOnce()).save(captor.capture());
		return captor.getValue();
	}

	private static CarTyres tyresOf(ParkedCar row) {
		return CarTyres.of(row.getTyreMultiplier(), row.getHiddenParts());
	}

	/** The tyre state the tags written on the last built item hold. */
	private CarTyres stamped() {
		Map<String, Object> last = new HashMap<>();
		nbt.writes.forEach(write -> last.put(write.tag(), write.value()));
		return CarTyres.of((String) last.get("car_tyre_multiplier"), (String) last.get("car_hidden_parts"));
	}

	// ---- the item carries the tyres ----

	@Test
	@DisplayName("place: a car item with a shot tyre gives a flat car, still flat after a drive and a park")
	void place_fromTheItem() {
		ItemStack item = car().buildItem(null, CarPaint.NONE, SHOT);
		when(player.getInventory().getItemInMainHand()).thenReturn(item);
		when(player.hasPermission(anyString())).thenReturn(true);
		Block block = mock(Block.class);
		when(block.getRelative(BlockFace.UP)).thenReturn(block);
		when(block.getLocation()).thenAnswer(invocation -> at());

		new CarInteractListener(carService, mock(CarMessageContract.class)).onPlayerInteract(
				new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, item, block, BlockFace.UP, EquipmentSlot.HAND));

		assertEquals(SHOT, tyresOf(saved()));
		assertEquals(0.5, pdc.get(flatKey));
		ParkedVehicle parked = carService.getParkedVehicle(ID);
		assertEquals(SHOT, CarTyres.of(parked.getTyreMultiplier(), parked.getHiddenParts()));

		assertTrue(carService.mountCar(player, ID));
		assertTrue(registry.getByEntity(ID).isFlat());
		assertEquals(0.5, registry.getByEntity(ID).getSpeedMultiplier());
		carService.parkCar(ID);
		assertEquals(SHOT, tyresOf(saved()));
	}

	@Test
	@DisplayName("pick-up: the item holds the parked car's flat tyre; a car with whole tyres gets neither tag")
	void pickup_toTheItem() {
		place(500, SHOT);
		carService.pickupCar(player, ID);
		assertEquals(SHOT, stamped());

		nbt.writes.clear();
		place(500, CarTyres.WHOLE);
		carService.pickupCar(player, ID);
		assertTrue(nbt.writes.stream().noneMatch(write -> write.tag().startsWith("car_tyre") ||
		                                                  write.tag().startsWith("car_hidden")));
	}

	@Test
	@DisplayName("pick-up after a restart, and after a shot at the parked car: the item holds the row's tyres")
	void pickup_readsTheRow() {
		ParkedCar row = new ParkedCar("db", "sports_car", "world", 0.5, 64, 0.5, 0f, 0, 0, 500, player.getUniqueId(), null);
		row.setTyreMultiplier(0.5);
		row.setHiddenParts(List.of("Front_Tyre_Left"));
		when(repository.loadAll()).thenReturn(List.of(row));
		carService.reloadParkedVehicles();
		// as CarModels.puncture does for a parked car: the row alone
		row.getHiddenParts().add("Rear_Tyre_Left");

		carService.pickupCar(player, ID);

		assertEquals(CarTyres.of(0.5, List.of("Front_Tyre_Left", "Rear_Tyre_Left")), stamped());
	}

	@Test
	@DisplayName("the item a driver gets back holds the flat tyre")
	void returnItem() {
		place(500, SHOT);
		assertTrue(carService.mountCar(player, ID));
		nbt.writes.clear();
		registry.getByEntity(ID).buildReturnItem();
		assertEquals(SHOT, stamped());
	}

	@Test
	@DisplayName("item refresh: the rebuilt item holds the source's tyres")
	void itemRefresh() {
		CarAddon addon = mock(CarAddon.class);
		when(addon.getCar("sports_car")).thenReturn(car());
		ItemStack source = car().buildItem(null, CarPaint.NONE, SHOT);
		nbt.writes.clear();

		assertNotNull(new CarItemRefresher(addon).refresh(source, null));

		assertEquals(SHOT, stamped());
	}

	@Test
	@DisplayName("a car on a strip with Speed_Multiplier 0 is flat on its item too")
	void zeroMultiplier() {
		CarTyres stopped = CarTyres.of(0.0, List.of());
		assertTrue(stopped.isFlat());
		place(500, stopped);
		carService.pickupCar(player, ID);
		assertEquals(stopped, stamped());
	}

	@Test
	@DisplayName("an item with no tyre tag, or with one that is no multiplier below 1, has whole tyres")
	void of_wholeUnlessAMultiplierBelowOne() {
		for (String text : new String[]{null, "", "flat", "1.0", "2", "-0.5", "NaN"}) {
			assertEquals(CarTyres.WHOLE, CarTyres.of(text, "Front_Tyre_Left"), "multiplier " + text);
		}
		assertFalse(CarTyres.WHOLE.isFlat());
	}

	@Test
	@DisplayName("the same tyres shot in another order make the same item")
	void sameTyres_sameItem() {
		assertEquals(CarTyres.of(0.5, new LinkedHashSet<>(List.of("A_Tyre", "B_Tyre"))),
		             CarTyres.of(0.5, new LinkedHashSet<>(List.of("B_Tyre", "A_Tyre"))));
	}

	// ---- a tyre that was hit and holds ----

	@Test
	@DisplayName("a damaged tyre: kept without a multiplier, beside a flat one, and never as a hidden part of a whole car")
	void damaged_of() {
		assertEquals("Front_Tyre_Left:1", HIT.hidden());
		assertFalse(HIT.isFlat());
		assertFalse(HIT.isWhole());
		assertTrue(CarTyres.WHOLE.isWhole());
		assertFalse(SHOT.isWhole());
		assertEquals(HIT, CarTyres.of(null, "Front_Tyre_Left:1,Rear_Tyre_Left"));
		assertEquals("Front_Tyre_Left:1,Rear_Tyre_Left",
		             CarTyres.of(0.5, List.of("Rear_Tyre_Left", "Front_Tyre_Left:1")).hidden());
	}

	@Test
	@DisplayName("a damaged tyre survives placing, driving, parking and picking up, and the car is never flat")
	void damaged_placeDrivePickUp() {
		ItemStack item = car().buildItem(null, CarPaint.NONE, HIT);
		assertEquals(HIT, stamped());
		assertEquals(HIT, CarTyres.of(item));

		place(500, CarTyres.of(item));
		assertEquals(HIT, tyresOf(saved()));
		assertFalse(pdc.containsKey(flatKey));

		assertTrue(carService.mountCar(player, ID));
		assertFalse(registry.getByEntity(ID).isFlat());
		assertEquals(1.0, registry.getByEntity(ID).getSpeedMultiplier());
		assertEquals(Set.of("Front_Tyre_Left:1"), registry.getByEntity(ID).getHiddenParts());
		nbt.writes.clear();
		registry.getByEntity(ID).buildReturnItem();
		assertEquals(HIT, stamped());

		carService.parkCar(ID);
		assertEquals(HIT, tyresOf(saved()));
		nbt.writes.clear();
		carService.pickupCar(player, ID);
		assertEquals(HIT, stamped());
	}

	@Test
	@DisplayName("a damaged tyre survives a car lost while driven, a shutdown while driven and the restart after it")
	void damaged_restart() {
		place(500, HIT);
		assertTrue(carService.mountCar(player, ID));
		carService.forcePark(ID, null);
		assertEquals(HIT, tyresOf(saved()));

		place(500, HIT);
		assertTrue(carService.mountCar(player, ID));
		carService.destroyAll();
		ParkedCar row = saved();
		assertEquals(HIT, tyresOf(row));

		when(repository.loadAll()).thenReturn(List.of(row));
		carService.reloadParkedVehicles();
		carService.refreshCarDefinitions();
		assertTrue(carService.mountCar(player, ID));
		assertEquals(Set.of("Front_Tyre_Left:1"), registry.getByEntity(ID).getHiddenParts());
	}

	@Test
	@DisplayName("a garage replaces a damaged tyre as one tyre, and the car is whole then")
	void damaged_fitTyres() {
		place(500, HIT);
		assertEquals(1, carService.missingTyres(ID));
		carService.setDrawnTyres(cartId -> Set.of("Front_Tyre_Left", "Front_Tyre_Right", "Rear_Tyre_Left", "Rear_Tyre_Right"));
		assertEquals(1, carService.missingTyres(ID));

		assertTrue(carService.fitTyres(ID));

		assertEquals(CarTyres.WHOLE, tyresOf(saved()));
		assertEquals(Set.of(), carService.getParkedVehicle(ID).getHiddenParts());
		assertEquals(0, carService.missingTyres(ID));
	}

	@Test
	@DisplayName("a burst and a damaged tyre are two to replace; a stale name still counts, never more than the model has")
	void damaged_missingTyres() {
		place(500, CarTyres.of(0.5, List.of("Front_Tyre_Left", "Rear_Tyre_Left:1")));
		assertEquals(2, carService.missingTyres(ID));
		carService.setDrawnTyres(cartId -> Set.of("Front_Tyre_Left", "Rear_Tyre_Left"));
		assertEquals(2, carService.missingTyres(ID));

		record().setTyreMultiplier(1.0);
		record().setHiddenParts(List.of("Old_Tyre_A:1", "Old_Tyre_B:1", "Old_Tyre_C:1"));
		assertEquals(2, carService.missingTyres(ID), "or the sell sign would refuse a car no garage takes");
	}

	// ---- repair ----

	@Test
	@DisplayName("repair: tells the missing points, then the car, its row and the save are at the type's maximum")
	void repair() {
		place(320, SHOT);
		clearInvocations(repository);
		assertEquals(180, carService.missingDurability(ID));

		assertTrue(carService.repair(ID));

		assertEquals(500, carService.getParkedVehicle(ID).getDurability());
		assertEquals(500, record().getDurability());
		assertEquals(500, saved().getDurability());
		assertEquals(SHOT, tyresOf(record()), "a repair fits no tyres");
		assertEquals(0, carService.missingDurability(ID));
	}

	@Test
	@DisplayName("repair and new tyres on a sound car, a driven car or no car do nothing and save nothing")
	void nothingToDo() {
		assertFalse(carService.repair(ID));
		assertFalse(carService.fitTyres(ID));

		place(500, CarTyres.WHOLE);
		clearInvocations(repository);
		assertFalse(carService.repair(ID));
		assertFalse(carService.fitTyres(ID));

		carService.damageParkedCar(ID, 10);
		clearInvocations(repository);
		assertTrue(carService.mountCar(player, ID));
		assertEquals(0, carService.missingDurability(ID));
		assertFalse(carService.repair(ID));
		verify(repository, never()).save(any(ParkedCar.class));
	}

	// ---- new tyres ----

	@Test
	@DisplayName("new tyres: speed, tyre parts and flat flag are back on the car and its row; another hidden part stays")
	void fitTyres() {
		place(320, CarTyres.of(0.5, List.of("Front_Tyre_Left", "Hood")));
		clearInvocations(repository);
		assertEquals(1, carService.missingTyres(ID));

		assertTrue(carService.fitTyres(ID));

		assertEquals(1.0, saved().getTyreMultiplier());
		assertEquals(Set.of("Hood"), record().getHiddenParts());
		assertEquals(1.0, carService.getParkedVehicle(ID).getTyreMultiplier());
		assertEquals(Set.of("Hood"), carService.getParkedVehicle(ID).getHiddenParts());
		assertFalse(pdc.containsKey(flatKey));
		assertEquals(320, record().getDurability(), "new tyres repair nothing else");
		assertEquals(0, carService.missingTyres(ID));

		assertTrue(carService.mountCar(player, ID));
		assertFalse(registry.getByEntity(ID).isFlat());
		assertEquals(1.0, registry.getByEntity(ID).getSpeedMultiplier());
	}

	@Test
	@DisplayName("missing tyres: a spike strip took every tyre of the drawn model; a car with no model lacks four")
	void missingTyres_spiked() {
		place(500, CarTyres.of(0.5, List.of()));
		assertEquals(4, carService.missingTyres(ID));

		carService.setDrawnTyres(cartId -> Set.of("Tyre_1", "Tyre_2", "Tyre_3", "Tyre_4", "Tyre_5", "Tyre_6"));
		assertEquals(6, carService.missingTyres(ID));
	}

	@Test
	@DisplayName("a strip after a shot takes the other tyres too: the parked car and its row lack all of them")
	void missingTyres_shotThenSpiked() {
		place(500, SHOT);
		carService.setDrawnTyres(cartId -> Set.of("Front_Tyre_Left", "Front_Tyre_Right", "Rear_Tyre_Left", "Rear_Tyre_Right"));
		assertEquals(1, carService.missingTyres(ID));

		new CarSpikeListener(carService, mock(TyreMessages.class), mock(GadgetPhysicsConfig.class))
				.onCarSpiked(new CarSpikedEvent(null, cart, at(), 0.4, 50));

		assertEquals(4, carService.missingTyres(ID));
		assertEquals(CarTyres.of(0.4, List.of()), tyresOf(saved()));
		assertEquals(Set.of(), carService.getParkedVehicle(ID).getHiddenParts());
	}

	@Test
	@DisplayName("restart: a cart the last run left flat has no flat flag once its row has whole tyres")
	void restart_rowWins() {
		pdc.put(new NamespacedKey(carService.getPlugin(), "car_db_id"), "db");
		pdc.put(flatKey, 0.5);
		when(chunk.getEntities()).thenReturn(new Entity[]{cart});
		ParkedCar row = new ParkedCar("db", "sports_car", "world", 0.5, 64, 0.5, 0f, 0, 0, 500, player.getUniqueId(), null);
		when(repository.loadAll()).thenReturn(List.of(row));

		carService.reloadParkedVehicles();

		assertTrue(carService.isParkedVehicle(ID));
		assertFalse(pdc.containsKey(flatKey));
	}
}
