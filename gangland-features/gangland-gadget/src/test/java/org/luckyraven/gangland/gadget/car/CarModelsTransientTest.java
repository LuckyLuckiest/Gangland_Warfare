package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponRayTargetHitEvent;
import org.luckyraven.bartizan.api.raytrace.RayTarget;
import org.luckyraven.bartizan.api.weapon.Weapon;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleMovementTask;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.gadget.listener.car.CarRayTargets;
import org.luckyraven.gangland.gadget.listener.car.CarWeaponDamageListener;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.model.ModelInstance;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.nms.input.PlayerInputInterceptor;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.result.Result;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The real CarService under the real CarModels: a transient (police) car keeps its shot tyre, flat state and heading
 * on its ParkedVehicle while parked (GC-1, G-1, GC-7), entering a parked car does not turn its body (GC-2), and a first
 * tyre shot through CarRayTargets hides only that tyre (G-2).
 */
@DisplayName("CarModels on CarService - parked cars keep their look and heading")
class CarModelsTransientTest {

	private static final UUID        OWNER = UUID.randomUUID();
	private static final Set<String> TYRES = Set.of("Front_Tyre_Left", "Front_Tyre_Right", "Rear_Tyre_Left",
	                                                "Rear_Tyre_Right");

	private final VehicleRegistry                    registry = new VehicleRegistry();
	private final List<ModelInstance>                spawned  = new ArrayList<>();
	private final Map<ModelInstance, Set<String>>    hidden   = new HashMap<>();
	private final Map<ModelInstance, Double>         lastYaw  = new HashMap<>();
	private       IRepository<ParkedCar>             repository;
	private       CarManager                         carManager;
	private       CarService                         carService;
	private       CarModels                          carModels;
	private       BukkitStatics                      bukkit;
	private       MockedStatic<PlayerInputInterceptor> interceptor;
	private       World                              world;
	private       Location                           where;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();
		repository = mock(IRepository.class);
		carManager = mock(CarManager.class);
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		when(plugin.getServer()).thenReturn(mock(Server.class));
		carService = new CarService(carManager, registry, plugin, repository, mock(FuelService.class),
		                            mock(GadgetPhysicsConfig.class));

		bukkit = BukkitStatics.install();
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong()))
				.thenReturn(mock(BukkitTask.class));
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);
		interceptor = mockStatic(PlayerInputInterceptor.class);

		when(carManager.getCar("car")).thenReturn(car("car", "sports_car"));
		when(carManager.getCar("plain")).thenReturn(car("plain", null));

		ModelService models = mock(ModelService.class);
		when(models.available()).thenReturn(true);
		when(models.has("sports_car")).thenReturn(true);
		when(models.spawn(anyString(), any(Location.class))).thenAnswer(a -> Result.ok(instance()));
		carModels = new CarModels(plugin, carService, models, new CarManager(), () -> null);

		world = mock(World.class);
		when(world.getName()).thenReturn("world");
		where = mock(Location.class);
		when(where.getWorld()).thenReturn(world);
		when(where.clone()).thenReturn(where);
	}

	@AfterEach
	void tearDown() {
		interceptor.close();
		bukkit.close();
	}

	// ---- fixtures ----

	private static Car car(String id, String model) {
		return Car.builder().carId(id).displayName("Car " + id).itemMaterial(Material.MINECART).lore(List.of())
		          .maxSpeed(0.8).maxDurability(500).model(model).build();
	}

	private ModelInstance instance() {
		ModelInstance model = mock(ModelInstance.class);
		Set<String>   off   = new HashSet<>();
		when(model.groups()).thenReturn(TYRES);
		when(model.show(anyString(), anyBoolean())).thenAnswer(a -> {
			String group = a.getArgument(0);
			if (!TYRES.contains(group)) return false;
			if (a.<Boolean>getArgument(1)) off.remove(group);
			else off.add(group);
			return true;
		});
		when(model.pose(anyDouble(), anyDouble(), anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenAnswer(a -> {
			lastYaw.put(model, a.getArgument(3));
			return true;
		});
		when(model.valid()).thenReturn(true);
		when(model.current()).thenReturn(true);
		when(model.rayHit(any(), any(), anyDouble(), any())).thenReturn(Optional.empty());
		hidden.put(model, off);
		spawned.add(model);
		return model;
	}

	private Minecart cart(float yaw) {
		Minecart cart = mock(Minecart.class);
		UUID     id   = UUID.randomUUID();
		when(cart.getUniqueId()).thenReturn(id);
		when(cart.getPersistentDataContainer()).thenReturn(FakePdc.create(new HashMap<NamespacedKey, Object>()));
		when(cart.getLocation()).thenAnswer(a -> new Location(world, 1, 64, 1, yaw, 0));
		when(cart.isValid()).thenReturn(true);
		when(cart.getWorld()).thenReturn(world);
		when(cart.getPassengers()).thenReturn(new ArrayList<>());
		return cart;
	}

	/** A transient car whose cart faces cartYaw, placed through the service. */
	private UUID placeTransient(String carId, float cartYaw) {
		Minecart cart = cart(cartYaw);
		when(world.spawn(where, Minecart.class)).thenReturn(cart);
		return carService.placeTransient(carId, where, OWNER);
	}

	private Player player(float lookYaw) {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.getLocation()).thenAnswer(a -> new Location(world, 1, 65, 1, lookYaw, 0));
		return player;
	}

	private void ticks(int n) {
		for (int i = 0; i < n; i++) carModels.tick();
	}

	private ModelInstance last() {
		return spawned.get(spawned.size() - 1);
	}

	private VehicleSession sessionOf(UUID cart) {
		return registry.getByEntity(cart);
	}

	// ---- GC-1, G-1: a transient car's tyres ----

	@Test
	@DisplayName("transientCar_keepsTheShotTyre: one shot tyre stays the only hidden one through park and remount")
	void transientCar_keepsTheShotTyre() {
		UUID id = placeTransient("car", 0f);
		assertTrue(carService.mountCar(player(0f), id));
		ticks(20);

		assertTrue(carModels.puncture(id, "Front_Tyre_Left"));
		sessionOf(id).setSpeedMultiplier(0.5);
		sessionOf(id).setFlat(true);
		ticks(1);
		assertEquals(Set.of("Front_Tyre_Left"), hidden.get(last()));

		carService.parkCar(id);
		ticks(1);
		assertEquals(Set.of("Front_Tyre_Left"), hidden.get(last()), "parked: still the one tyre");
		assertTrue(carService.getParkedCarRecords().isEmpty(), "a transient car still has no record");

		LivingEntity cop = mock(LivingEntity.class);
		when(cop.getUniqueId()).thenReturn(UUID.randomUUID());
		when(cop.getLocation()).thenAnswer(a -> new Location(world, 1, 65, 1, 0f, 0));
		org.bukkit.entity.Entity seat = carService.getParkedVehicle(id).getEntity().getBukkitEntity();
		when(cop.getVehicle()).thenReturn(seat);
		assertTrue(carService.mountNpc(cop, id));
		ticks(1);
		assertTrue(sessionOf(id).isFlat());
		assertEquals(Set.of("Front_Tyre_Left"), hidden.get(last()), "re-seated: still the one tyre");
	}

	@Test
	@DisplayName("transientCar_playerReentry_keepsTheShotTyre: a player taking the parked flat car sees one tyre gone (W7F-5)")
	void transientCar_playerReentry_keepsTheShotTyre() {
		UUID id = placeTransient("car", 0f);
		assertTrue(carService.mountCar(player(0f), id));
		ticks(20);
		assertTrue(carModels.puncture(id, "Front_Tyre_Left"));
		sessionOf(id).setSpeedMultiplier(0.5);
		sessionOf(id).setFlat(true);
		carService.parkCar(id);
		ticks(1);

		assertTrue(carService.mountCar(player(0f), id));
		ticks(1);
		assertTrue(sessionOf(id).isFlat());
		assertEquals(Set.of("Front_Tyre_Left"), hidden.get(last()), "re-entered: still the one tyre");
	}

	@Test
	@DisplayName("parkedTransient_isPuncturable: a tyre shot on a parked transient car hides it and keeps it hidden")
	void parkedTransient_isPuncturable() {
		UUID id = placeTransient("car", 0f);
		ticks(20);

		CarWeaponDamageListener damage = mock(CarWeaponDamageListener.class);
		new CarRayTargets(carService, carModels, damage, mock(GadgetPhysicsConfig.class)).onTargetHit(gunHit(id, "Front_Tyre_Left"));
		ticks(1);

		assertEquals(Set.of("Front_Tyre_Left"), hidden.get(last()));
		assertEquals(0.5, carService.getParkedVehicle(id).getTyreMultiplier(), 1e-9);
		verifyNoInteractions(damage);

		new CarRayTargets(carService, carModels, damage, mock(GadgetPhysicsConfig.class)).onTargetHit(gunHit(id, "Rear_Tyre_Right"));
		ticks(1);
		assertEquals(Set.of("Front_Tyre_Left", "Rear_Tyre_Right"), hidden.get(last()));
	}

	@Test
	@DisplayName("spikedParkedTransient_staysBareAndSlow: a spike strip leaves it bare; a tyre shot keeps 0.3 and the look")
	void spikedParkedTransient_staysBareAndSlow() {
		UUID id = placeTransient("car", 0f);
		ticks(20);

		carService.markFlat(carService.getParkedVehicle(id).getEntity().getBukkitEntity(), 0.3);
		ticks(1);
		assertEquals(TYRES, hidden.get(last()));

		new CarRayTargets(carService, carModels, mock(CarWeaponDamageListener.class), mock(GadgetPhysicsConfig.class))
				.onTargetHit(gunHit(id, "Front_Tyre_Left"));
		ticks(1);

		assertEquals(0.3, carService.getParkedVehicle(id).getTyreMultiplier(), 1e-9);
		assertEquals(TYRES, hidden.get(last()));
	}

	@Test
	@DisplayName("policeCar_secondShotBursts: a blast damages the parked car's tyre once, it holds through a drive, the next bursts it")
	void policeCar_secondShotBursts() {
		GadgetPhysicsConfig settings = mock(GadgetPhysicsConfig.class);
		when(settings.getCarTyreShotsToBurst()).thenReturn(2);
		when(settings.getCarTyreShotGapTicks()).thenReturn(1);
		CarRayTargets targets = new CarRayTargets(carService, carModels, mock(CarWeaponDamageListener.class), settings);
		UUID          id      = placeTransient("car", 0f);
		ticks(20);

		for (int pellet = 0; pellet < 6; pellet++) targets.onTargetHit(gunHit(id, "Front_Tyre_Left"));
		ticks(1);
		assertEquals(Set.of(), hidden.get(last()));
		assertEquals(1.0, carService.getParkedVehicle(id).getTyreMultiplier());

		LivingEntity cop = mock(LivingEntity.class);
		when(cop.getUniqueId()).thenReturn(UUID.randomUUID());
		when(cop.getLocation()).thenAnswer(a -> new Location(world, 1, 65, 1, 0f, 0));
		org.bukkit.entity.Entity seat = carService.getParkedVehicle(id).getEntity().getBukkitEntity();
		when(cop.getVehicle()).thenReturn(seat);
		assertTrue(carService.mountNpc(cop, id));
		ticks(1);
		assertFalse(sessionOf(id).isFlat());
		carService.parkCar(id);
		assertTrue(carService.mountNpc(cop, id));

		targets.onTargetHit(gunHit(id, "Front_Tyre_Left"));
		ticks(1);
		assertTrue(sessionOf(id).isFlat());
		assertEquals(0.5, sessionOf(id).getSpeedMultiplier());
		assertEquals(Set.of("Front_Tyre_Left"), sessionOf(id).getHiddenParts());
		assertEquals(Set.of("Front_Tyre_Left"), hidden.get(last()));
	}

	private static WeaponRayTargetHitEvent gunHit(UUID cart, String zone) {
		Weapon gun = mock(Weapon.class);
		when(gun.getCategory()).thenReturn(WeaponType.GUN);
		return new WeaponRayTargetHitEvent(gun, mock(Player.class),
		                                   new RayTarget(new CarRayTargets.CarTarget(cart, zone), 3),
		                                   new Location(mock(World.class), 0, 0, 0), 7.5);
	}

	// ---- GC-7: a transient car's heading ----

	@Test
	@DisplayName("transientCar_reload_keepsTheHeading: after /glw reload a parked transient car is drawn at its drive yaw")
	void transientCar_reload_keepsTheHeading() {
		UUID id = placeTransient("car", 0f);
		assertTrue(carService.mountCar(player(0f), id));
		VehicleMovementTask steered = mock(VehicleMovementTask.class);
		when(steered.getCurrentYaw()).thenReturn(45f);
		sessionOf(id).setTask(steered);
		ticks(20);
		carService.parkCar(id);

		carModels.onClear();
		carService.refreshCarDefinitions();
		carModels.onInitialize(false);
		ticks(20);

		assertEquals(2, spawned.size());
		assertEquals(45.0, lastYaw.get(last()), 1e-6);
	}

	// ---- GC-2: entering does not turn the body ----

	@Test
	@DisplayName("enterWithoutDriving_keepsTheBodyYaw: the task starts at the drawn heading, getting out saves it")
	void enterWithoutDriving_keepsTheBodyYaw() {
		UUID id = placeTransient("car", 90f);
		ticks(20);
		assertEquals(90.0, lastYaw.get(last()), 1e-6);

		assertTrue(carService.mountCar(player(0f), id));
		ticks(1);
		assertEquals(90.0, lastYaw.get(last()), 1e-6, "entering looking at 0 keeps the body at 90");

		carService.parkCar(id);
		ticks(1);
		assertEquals(90.0, lastYaw.get(last()), 1e-6);
		assertEquals(90f, carService.getParkedVehicle(id).getYaw(), 1e-6);
	}

	@Test
	@DisplayName("copMount_keepsTheBodyYaw: seating a cop looking at 0 keeps a car drawn at 90 at 90 (W7F-5)")
	void copMount_keepsTheBodyYaw() {
		UUID id = placeTransient("car", 90f);
		ticks(20);
		assertEquals(90.0, lastYaw.get(last()), 1e-6);

		LivingEntity cop = mock(LivingEntity.class);
		when(cop.getUniqueId()).thenReturn(UUID.randomUUID());
		when(cop.getLocation()).thenAnswer(a -> new Location(world, 1, 65, 1, 0f, 0));
		when(cop.getVehicle()).thenReturn(carService.getParkedVehicle(id).getEntity().getBukkitEntity());
		assertTrue(carService.mountNpc(cop, id));
		ticks(1);
		assertEquals(90.0, lastYaw.get(last()), 1e-6, "the cop looking at 0 keeps the body at 90");
	}

	@Test
	@DisplayName("enterSavedCar_keepsTheRecordYaw: a saved car drawn at its record yaw starts and is saved at that yaw")
	void enterSavedCar_keepsTheRecordYaw() {
		Minecart      cart   = cart(90f);
		UUID          id     = cart.getUniqueId();
		VehicleEntity entity = mock(VehicleEntity.class);
		when(entity.getEntityUUID()).thenReturn(id);
		when(entity.getBukkitEntity()).thenReturn(cart);
		when(entity.isAlive()).thenReturn(true);
		carService.getParkedVehicles().put(id, new ParkedVehicle(entity, car("car", "sports_car"), OWNER, 0, 0, 500,
		                                                         null));
		carService.getParkedCarRecords().put(id, new ParkedCar("db", "car", "world", 1, 64, 1, 30f, 0, 0, 500, OWNER,
		                                                       null));
		ticks(20);
		assertEquals(30.0, lastYaw.get(last()), 1e-6);

		assertTrue(carService.mountCar(player(0f), id));
		ticks(1);
		assertEquals(30.0, lastYaw.get(last()), 1e-6);

		carService.parkCar(id);
		ArgumentCaptor<ParkedCar> saved = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, atLeastOnce()).save(saved.capture());
		assertEquals(30f, saved.getValue().getYaw(), 1e-6);
	}

	@Test
	@DisplayName("plainCar_startsAtTheLookYaw: a car without a model starts at the rider's look yaw, as before")
	void plainCar_startsAtTheLookYaw() {
		UUID id = placeTransient("plain", 90f);

		assertTrue(carService.mountCar(player(10f), id));

		assertEquals(10f, sessionOf(id).getTask().getCurrentYaw(), 1e-6);
	}
}
