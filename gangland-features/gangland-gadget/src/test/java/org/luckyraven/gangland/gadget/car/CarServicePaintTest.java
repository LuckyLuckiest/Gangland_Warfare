package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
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
import org.luckyraven.gangland.gadget.car.config.CarAddon;
import org.luckyraven.gangland.gadget.car.message.CarMessageContract;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.gadget.item.CarItemRefresher;
import org.luckyraven.gangland.gadget.listener.car.CarInteractListener;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.nms.input.PlayerInputInterceptor;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.RecordingNbtAccessor;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * Garages G1: a car keeps its own paint wherever its state is copied, flat or not. The service, the registry and the
 * sessions are real; the cart is a mock.
 */
@DisplayName("CarService - a car's own paint follows the car")
class CarServicePaintTest {

	private static final CarPaint BLUE = new CarPaint("Body=BLUE_CONCRETE", "blue");
	private static final UUID     ID   = UUID.randomUUID();

	private final VehicleRegistry      registry = new VehicleRegistry();
	private final RecordingNbtAccessor nbt      = new RecordingNbtAccessor();

	private BukkitStatics                        bukkit;
	private MockedStatic<PlayerInputInterceptor> interceptor;
	private IRepository<ParkedCar>               repository;
	private CarManager                           types;
	private CarService                           carService;
	private World                                world;
	private Minecart                             cart;
	private Player                               player;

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
		when(cart.getPersistentDataContainer()).thenReturn(FakePdc.create(new HashMap<>()));
		world = mock(World.class);
		when(world.getName()).thenReturn("world");
		when(world.spawn(any(Location.class), eq(Minecart.class))).thenReturn(cart);
		when(cart.getLocation()).thenAnswer(invocation -> at());
		Chunk chunk = mock(Chunk.class);
		when(chunk.getEntities()).thenReturn(new Entity[0]);
		when(world.getChunkAt(any(Location.class))).thenReturn(chunk);
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.getLocation()).thenAnswer(invocation -> at());
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(inventory.addItem(any(ItemStack.class))).thenReturn(new HashMap<>());
		when(player.getInventory()).thenReturn(inventory);

		types = mock(CarManager.class);
		when(types.getCar("sports_car")).thenAnswer(invocation -> car());
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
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
		          .lore(List.of()).maxSpeed(0.8).maxDurability(500).colorName("red").build();
	}

	private Location at() {
		return new Location(world, 0.5, 64, 0.5);
	}

	private void place() {
		assertTrue(carService.placeCar(player, "sports_car", at(), 0, 0, 500, null, BLUE, CarTyres.WHOLE));
	}

	private void drive() {
		place();
		assertTrue(carService.mountCar(player, ID));
		clearInvocations(repository);
	}

	private ParkedCar saved() {
		ArgumentCaptor<ParkedCar> captor = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, atLeastOnce()).save(captor.capture());
		return captor.getValue();
	}

	/** The paint the tags written on the last built item hold. */
	private CarPaint stamped() {
		Map<String, Object> last = new HashMap<>();
		nbt.writes.forEach(write -> last.put(write.tag(), write.value()));
		return CarPaint.of((String) last.get("car_paint"), (String) last.get("car_color_name"));
	}

	@Test
	@DisplayName("place: the car item clicked on a block gives the parked car and its saved row the item's paint")
	void place_fromTheItem() {
		ItemStack item = car().buildItem(null, BLUE);
		when(player.getInventory().getItemInMainHand()).thenReturn(item);
		when(player.hasPermission(anyString())).thenReturn(true);
		Block block = mock(Block.class);
		when(block.getRelative(BlockFace.UP)).thenReturn(block);
		when(block.getLocation()).thenAnswer(invocation -> at());

		new CarInteractListener(carService, mock(CarMessageContract.class)).onPlayerInteract(
				new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, item, block, BlockFace.UP, EquipmentSlot.HAND));

		assertEquals(BLUE, carService.getParkedVehicle(ID).getPaint());
		assertEquals(BLUE, saved().getPaint());
	}

	@Test
	@DisplayName("pick-up: the item holds the car's paint; a car in its factory paint gets neither tag")
	void pickup_toTheItem() {
		place();
		carService.pickupCar(player, ID);
		assertEquals(BLUE, stamped());

		nbt.writes.clear();
		assertTrue(carService.placeCar(player, "sports_car", at(), 0, 0, 500, null, CarPaint.NONE, CarTyres.WHOLE));
		carService.pickupCar(player, ID);
		assertTrue(nbt.writes.stream().noneMatch(write -> write.tag().startsWith("car_paint") ||
		                                                  write.tag().startsWith("car_color")));
	}

	@Test
	@DisplayName("park: the car that was driven is parked and saved in its paint")
	void park() {
		drive();
		assertEquals(BLUE, registry.getByEntity(ID).getPaint());

		carService.parkCar(ID);

		assertEquals(BLUE, carService.getParkedVehicle(ID).getPaint());
		assertEquals(BLUE, saved().getPaint());
	}

	@Test
	@DisplayName("force-park: the row of a car whose minecart is gone holds its paint")
	void forcePark() {
		drive();
		carService.forcePark(ID, null);
		assertEquals(BLUE, saved().getPaint());
	}

	@Test
	@DisplayName("shutdown: the row of a car still driven holds its paint")
	void shutdown() {
		drive();
		carService.onShutdown();
		assertEquals(BLUE, saved().getPaint());
	}

	@Test
	@DisplayName("restart: the car comes back from its row in its paint, and driving and parking it keeps the row's")
	void restart() {
		ParkedCar row = new ParkedCar("db", "sports_car", "world", 0.5, 64, 0.5, 0f, 0, 0, 500, player.getUniqueId(), null);
		row.setPaint(BLUE);
		when(repository.loadAll()).thenReturn(List.of(row));

		carService.reloadParkedVehicles();

		assertEquals(BLUE, carService.getParkedVehicle(ID).getPaint());
		assertTrue(carService.mountCar(player, ID));
		carService.parkCar(ID);
		assertEquals(BLUE, saved().getPaint());
	}

	@Test
	@DisplayName("a reload of the car definitions: a parked and a driven car keep their paint")
	void definitionsReload() {
		place();
		carService.onInitialize(false);
		assertEquals(BLUE, carService.getParkedVehicle(ID).getPaint());

		assertTrue(carService.mountCar(player, ID));
		carService.onInitialize(false);
		assertEquals(BLUE, registry.getByEntity(ID).getPaint());
	}

	@Test
	@DisplayName("item refresh: the rebuilt item holds the source's paint")
	void itemRefresh() {
		CarAddon addon = mock(CarAddon.class);
		when(addon.getCar("sports_car")).thenReturn(car());
		ItemStack source = car().buildItem(null, BLUE);
		nbt.writes.clear();

		assertNotNull(new CarItemRefresher(addon).refresh(source, null));

		assertEquals(BLUE, stamped());
	}

	@Test
	@DisplayName("a police or NPC mount: the car is driven and then parked in its paint")
	void npcMount() {
		place();
		LivingEntity body = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.getVehicle()).thenReturn(cart);
		when(body.getLocation()).thenAnswer(invocation -> at());

		assertTrue(carService.mountNpc(body, ID));

		assertEquals(BLUE, registry.getByEntity(ID).getPaint());
		carService.parkCar(ID);
		assertEquals(BLUE, carService.getParkedVehicle(ID).getPaint());
	}

	@Test
	@DisplayName("the item a driver gets back holds the car's paint")
	void returnItem() {
		drive();
		nbt.writes.clear();
		registry.getByEntity(ID).buildReturnItem();
		assertEquals(BLUE, stamped());
	}

	@Test
	@DisplayName("setPaint: a parked car's row is saved with the new paint; the driven car's session gets it too")
	void setPaint() {
		CarPaint green = new CarPaint("Body=GREEN_CONCRETE", "green");
		place();
		clearInvocations(repository);

		carService.setPaint(ID, green);

		assertEquals(green, carService.getParkedVehicle(ID).getPaint());
		assertEquals(green, saved().getPaint());

		assertTrue(carService.mountCar(player, ID));
		carService.setPaint(ID, BLUE);
		assertEquals(BLUE, registry.getByEntity(ID).getPaint());
	}

	@Test
	@DisplayName("setPaint on a car that is neither parked nor driven changes and saves nothing")
	void setPaint_unknown() {
		carService.setPaint(ID, BLUE);
		verify(repository, never()).save(any(ParkedCar.class));
		assertFalse(carService.isParkedVehicle(ID));
	}

	@Test
	@DisplayName("two cars in different paint are two different items")
	void differentPaint_differentTags() {
		car().buildItem(null, BLUE);
		CarPaint first = stamped();
		nbt.writes.clear();
		car().buildItem(null, new CarPaint("Body=RED_CONCRETE", "red"));
		assertEquals(BLUE, first);
		assertEquals(new CarPaint("Body=RED_CONCRETE", "red"), stamped());
	}
}
