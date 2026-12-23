package org.luckyraven.gangland.gadget.car;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleMovementTask;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.keystone.diagnostics.Diagnostics;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.logging.Logger;
import org.luckyraven.keystone.model.ModelHit;
import org.luckyraven.keystone.model.ModelInstance;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.result.Result;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Task 13: one model per car, keyed by the cart's UUID. Drawn within a second, posed every tick, dropped the tick its
 * cart or model stops being valid; zones answer bullets, riders stay shootable, and the hidden parts ride on the car.
 */
@DisplayName("CarModels - car models on their minecarts")
class CarModelsTest {

	private static final Set<String> TYRES = Set.of("Front_Tyre_Left", "Front_Tyre_Right", "Rear_Tyre_Left",
	                                                "Rear_Tyre_Right");

	private final World                     world    = mock(World.class);
	private final VehicleRegistry           registry = new VehicleRegistry();
	private final Map<UUID, ParkedVehicle>  parked   = new HashMap<>();
	private final Map<UUID, ParkedCar>      records  = new HashMap<>();
	private final List<ModelInstance>       spawned  = new ArrayList<>();
	private final Map<ModelInstance, Set<String>> hidden = new HashMap<>();
	private final BukkitTask                task     = mock(BukkitTask.class);

	/** The groups the next drawn model has. */
	private Set<String> groupsOfNext = TYRES;

	private CarService   cars;
	private ModelService models;
	private CarModels    carModels;
	private Server       server;

	private final CarManager types = new CarManager();
	/** Stands for the parsed models.yml: another object = the file was read again. */
	private Object modelsFile = new Object();

	@BeforeEach
	void setUp() {
		cars = mock(CarService.class);
		when(cars.getParkedVehicles()).thenReturn(parked);
		when(cars.getParkedCarRecords()).thenReturn(records);
		when(cars.getVehicleRegistry()).thenReturn(registry);

		models = mock(ModelService.class);
		when(models.available()).thenReturn(true);
		when(models.has("sports_car")).thenReturn(true);
		when(models.spawn(anyString(), any(Location.class))).thenAnswer(a -> Result.ok(instance()));

		JavaPlugin      plugin    = mock(JavaPlugin.class);
		server = mock(Server.class);
		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), anyLong(), anyLong())).thenReturn(task);

		carModels = new CarModels(plugin, cars, models, types, () -> modelsFile);
		carModels.start();
	}

	// ---- fixtures ----

	private ModelInstance instance() {
		ModelInstance model  = mock(ModelInstance.class);
		Set<String>   groups = groupsOfNext;
		Set<String>   off    = new HashSet<>();
		when(model.groups()).thenReturn(groups);
		when(model.show(anyString(), anyBoolean())).thenAnswer(a -> {
			String group = a.getArgument(0);
			if (!groups.contains(group)) return false;
			if (a.<Boolean>getArgument(1)) off.remove(group);
			else off.add(group);
			return true;
		});
		when(model.shown(anyString())).thenAnswer(a -> groups.contains(a.<String>getArgument(0)) &&
		                                               !off.contains(a.<String>getArgument(0)));
		when(model.valid()).thenReturn(true);
		when(model.current()).thenReturn(true);
		when(model.rayHit(any(), any(), anyDouble(), any())).thenReturn(Optional.empty());
		hidden.put(model, off);
		spawned.add(model);
		return model;
	}

	private static Car car(String model) {
		return Car.builder().carId("sports_car").displayName("Car").itemMaterial(Material.MINECART).lore(List.of())
		          .maxSpeed(0.8).maxDurability(500).model(model).build();
	}

	private Minecart cart(UUID id, double x, float yaw) {
		Minecart cart = mock(Minecart.class);
		when(cart.getUniqueId()).thenReturn(id);
		when(cart.isValid()).thenReturn(true);
		when(cart.getWorld()).thenReturn(world);
		when(cart.getLocation()).thenAnswer(a -> new Location(world, x, 64, 0, yaw, 0));
		when(cart.getPassengers()).thenReturn(new ArrayList<>());
		return cart;
	}

	private VehicleEntity vehicle(Minecart cart) {
		VehicleEntity entity = mock(VehicleEntity.class);
		UUID          id     = cart.getUniqueId();
		when(entity.getEntityUUID()).thenReturn(id);
		when(entity.getBukkitEntity()).thenReturn(cart);
		return entity;
	}

	/** A parked car with a record (multiplier 1.0, yaw 0) at x. */
	private Minecart parkedCar(UUID id, double x, String model) {
		Minecart      cart   = cart(id, x, 0f);
		VehicleEntity entity = vehicle(cart);
		parked.put(id, new ParkedVehicle(entity, car(model), UUID.randomUUID(), 0, 0, 500, null));
		records.put(id, new ParkedCar("db-" + id, "sports_car", "world", x, 64, 0, 0f, 0, 0, 500, null, null));
		return cart;
	}

	private VehicleSession drive(Minecart cart, float yaw, double speed) {
		VehicleEntity       entity  = vehicle(cart);
		VehicleSession      session = mock(VehicleSession.class);
		VehicleMovementTask move    = mock(VehicleMovementTask.class);
		when(move.getCurrentYaw()).thenReturn(yaw);
		when(move.getCurrentSpeed()).thenReturn(speed);
		when(session.getEntity()).thenReturn(entity);
		when(session.getDriverUUID()).thenReturn(UUID.randomUUID());
		when(session.getCar()).thenReturn(car("sports_car"));
		when(session.getTask()).thenReturn(move);
		when(session.getHiddenParts()).thenReturn(new LinkedHashSet<>());
		when(session.getPaint()).thenReturn(CarPaint.NONE);
		registry.register(session);
		return session;
	}

	private void ticks(int n) {
		for (int i = 0; i < n; i++) carModels.tick();
	}

	private static Player rider(double x, double y) {
		Player rider = mock(Player.class);
		when(rider.getBoundingBox()).thenReturn(new BoundingBox(x - 0.3, y, -0.3, x + 0.3, y + 1.8, 0.3));
		return rider;
	}

	private Location origin(double x) {
		return new Location(world, x, 65, 0);
	}

	private static final Vector EAST = new Vector(1, 0, 0);

	// ---- drawing and posing ----

	@Test
	@DisplayName("drawsParkedCarWithinASecond: after 20 ticks one spawn; a car without a model gets none")
	void drawsParkedCarWithinASecond() {
		parkedCar(UUID.randomUUID(), 10, "sports_car");
		parkedCar(UUID.randomUUID(), 20, null);

		ticks(19);
		verify(models, never()).spawn(anyString(), any(Location.class));

		ticks(1);
		verify(models, times(1)).spawn(eq("sports_car"), any(Location.class));
	}

	@Test
	@DisplayName("drawnTyres: the car service can count the tyres of a drawn model; a car with no drawing has none")
	@SuppressWarnings("unchecked")
	void drawnTyres() {
		UUID id = UUID.randomUUID();
		groupsOfNext = Set.of("Front_Tyre_Left", "Rear_Tyre_Left", "Hood");
		parkedCar(id, 10, "sports_car");
		ArgumentCaptor<Function<UUID, Set<String>>> tyres = ArgumentCaptor.forClass(Function.class);
		verify(cars).setDrawnTyres(tyres.capture());

		assertEquals(Set.of(), tyres.getValue().apply(id));
		ticks(20);
		assertEquals(Set.of("Front_Tyre_Left", "Rear_Tyre_Left"), tyres.getValue().apply(id));
	}

	@Test
	@DisplayName("unknownModel_staysPlain: an unknown model id draws nothing")
	void unknownModel_staysPlain() {
		parkedCar(UUID.randomUUID(), 10, "no_such_model");

		ticks(40);

		verify(models, never()).spawn(anyString(), any(Location.class));
	}

	@Test
	@DisplayName("followsTheDrivenCart: pose gets the cart's position and the drive yaw; spin follows the speed")
	void followsTheDrivenCart() {
		UUID     id      = UUID.randomUUID();
		Minecart cart    = cart(id, 10, 90f);
		VehicleSession session = drive(cart, 45f, 0.4);

		ticks(20);
		ModelInstance model = spawned.get(0);
		ticks(1);

		verify(model, atLeastOnce()).pose(10, 64 + CarModels.CART_LIFT, 0, 45f, 0, 0);
		verify(model, atLeastOnce()).spin(0.5);

		when(session.getTask().getCurrentSpeed()).thenReturn(-5.0);
		ticks(1);
		verify(model, atLeastOnce()).spin(-1.0);
	}

	@Test
	@DisplayName("parked_keepsDriveYaw: after parking the yaw stays and spin is 0")
	void parked_keepsDriveYaw() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = cart(id, 10, 90f);
		drive(cart, 45f, 0.4);
		ticks(21);
		ModelInstance model = spawned.get(0);

		registry.unregister(id);
		parked.put(id, new ParkedVehicle(vehicle(cart), car("sports_car"), UUID.randomUUID(), 0, 0, 500, null));
		ticks(1);

		verify(model, never()).pose(anyDouble(), anyDouble(), anyDouble(), eq(90.0), anyDouble(), anyDouble());
		verify(model, atLeastOnce()).spin(0.0);
	}

	@Test
	@DisplayName("parked_usesRecordYaw: a parked car drawn first uses its record's yaw, not the cart's")
	void parked_usesRecordYaw() {
		UUID id = UUID.randomUUID();
		Minecart cart = cart(id, 10, 90f);
		parked.put(id, new ParkedVehicle(vehicle(cart), car("sports_car"), UUID.randomUUID(), 0, 0, 500, null));
		records.put(id, new ParkedCar("db", "sports_car", "world", 10, 64, 0, 30f, 0, 0, 500, null, null));

		ticks(21);

		verify(spawned.get(0), atLeastOnce()).pose(10, 64 + CarModels.CART_LIFT, 0, 30.0, 0, 0);
	}

	@Test
	@DisplayName("deadCart_modelGoneNextTick: an invalid cart's model is removed on the next tick")
	void deadCart_modelGoneNextTick() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = parkedCar(id, 10, "sports_car");
		ticks(20);
		ModelInstance model = spawned.get(0);

		when(cart.isValid()).thenReturn(false);
		ticks(1);

		verify(model).remove();
		verify(parked.get(id).getEntity(), never()).despawn();
	}

	@Test
	@DisplayName("respawnedCart_getsANewModel: a new UUID in the parked map is drawn and the old model is gone")
	void respawnedCart_getsANewModel() {
		UUID old = UUID.randomUUID();
		parkedCar(old, 10, "sports_car");
		ticks(20);
		ModelInstance first = spawned.get(0);

		parked.remove(old);
		records.remove(old);
		parkedCar(UUID.randomUUID(), 10, "sports_car");
		ticks(20);

		verify(first).remove();
		assertEquals(2, spawned.size());
	}

	@Test
	@DisplayName("chunkUnload_redrawsWhenTheCartIsBack: an invalid instance is dropped, then drawn again")
	void chunkUnload_redrawsWhenTheCartIsBack() {
		Minecart cart = parkedCar(UUID.randomUUID(), 10, "sports_car");
		ticks(20);
		ModelInstance first = spawned.get(0);

		when(first.valid()).thenReturn(false);
		when(cart.isValid()).thenReturn(false);
		ticks(1);
		verify(first).remove();

		when(cart.isValid()).thenReturn(true);
		ticks(19);

		assertEquals(2, spawned.size());
	}

	@Test
	@DisplayName("chunkReload_findsTheNewEntity: a cart reloaded as a new entity object is found by its UUID")
	void chunkReload_findsTheNewEntity() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = parkedCar(id, 10, "sports_car");
		ticks(20);
		when(cart.isValid()).thenReturn(false);
		ticks(1);
		verify(spawned.get(0)).remove();

		Minecart reloaded = cart(id, 10, 0f);
		when(server.getEntity(id)).thenReturn(reloaded);
		ticks(19);

		assertEquals(2, spawned.size());
		verify(spawned.get(1), atLeastOnce()).pose(10, 64 + CarModels.CART_LIFT, 0, 0, 0, 0);
	}

	@Test
	@DisplayName("drawable: CarService saves a drive yaw only for a car this server can draw")
	void drawable_predicate() {
		@SuppressWarnings("unchecked")
		org.mockito.ArgumentCaptor<java.util.function.Predicate<Car>> captor =
				org.mockito.ArgumentCaptor.forClass(java.util.function.Predicate.class);
		verify(cars).setDrawable(captor.capture());
		java.util.function.Predicate<Car> drawable = captor.getValue();

		assertTrue(drawable.test(car("sports_car")));
		assertFalse(drawable.test(car(null)));
		assertFalse(drawable.test(car("no_such_model")));
		when(models.available()).thenReturn(false);
		assertFalse(drawable.test(car("sports_car")));
	}

	@Test
	@DisplayName("reload_redraws: a model that is not current() is removed and spawned once")
	void reload_redraws() {
		parkedCar(UUID.randomUUID(), 10, "sports_car");
		ticks(20);
		ModelInstance first = spawned.get(0);

		when(first.current()).thenReturn(false);
		ticks(20);

		verify(first).remove();
		assertEquals(2, spawned.size());
	}

	@Test
	@DisplayName("reload_dropsTheId_removesTheModel: a reload that loses the model id removes the old drawing once "
				 + "and leaves a plain cart")
	void reload_dropsTheId_removesTheModel() {
		UUID cart = UUID.randomUUID();
		parkedCar(cart, 10, "sports_car");
		ticks(20);
		ModelInstance first = spawned.get(0);

		when(first.current()).thenReturn(false);
		when(models.has("sports_car")).thenReturn(false);
		ticks(60);

		verify(first, times(1)).remove();
		assertEquals(1, spawned.size());
		assertFalse(carModels.isTyre(cart, "Front_Tyre_Left"));
	}

	@Test
	@DisplayName("spawnFailure_reportedOncePerModel: a failed spawn is reported once per model id until a spawn of that "
				 + "id succeeds (SC-2)")
	void spawnFailure_reportedOncePerModel() {
		Diagnostics hub   = mock(Diagnostics.class);
		Fault       fault = Fault.internal("model.spawn.failed", "the display did not spawn").build();
		try (MockedStatic<Diagnostics> diagnostics = mockStatic(Diagnostics.class)) {
			diagnostics.when(() -> Diagnostics.activeFor(any())).thenReturn(hub);
			when(models.spawn(anyString(), any(Location.class))).thenReturn(Result.fail(fault));
			parkedCar(UUID.randomUUID(), 10, "sports_car");
			parkedCar(UUID.randomUUID(), 20, "sports_car");

			ticks(60);
			verify(hub, times(1)).report(fault);

			when(models.spawn(anyString(), any(Location.class))).thenAnswer(a -> Result.ok(instance()));
			ticks(20);
			assertEquals(2, spawned.size());

			// a reload redraws; the id spawned since, so its next failure is reported again
			when(spawned.get(0).current()).thenReturn(false);
			when(models.spawn(anyString(), any(Location.class))).thenReturn(Result.fail(fault));
			ticks(20);
			verify(hub, times(2)).report(fault);
		}
	}

	@Test
	@DisplayName("spawnFailure_unloadedChunk_notReported: a footprint chunk that is not loaded is no fault (W7F-3)")
	void spawnFailure_unloadedChunk_notReported() {
		Diagnostics hub      = mock(Diagnostics.class);
		Fault       unloaded = Fault.internal("model.spawn.failed", "not spawned").with("chunk", "unloaded").build();
		Fault       real     = Fault.internal("model.spawn.failed", "the display did not spawn").build();
		try (MockedStatic<Diagnostics> diagnostics = mockStatic(Diagnostics.class)) {
			diagnostics.when(() -> Diagnostics.activeFor(any())).thenReturn(hub);
			when(models.spawn(anyString(), any(Location.class))).thenReturn(Result.fail(unloaded));
			parkedCar(UUID.randomUUID(), 10, "sports_car");

			ticks(60);
			verify(hub, never()).report(any());

			when(models.spawn(anyString(), any(Location.class))).thenReturn(Result.fail(real));
			ticks(40);
			verify(hub, times(1)).report(real);
		}
	}

	@Test
	@DisplayName("unavailable_doesNothing: no spawn and no lookup when the model service is unavailable")
	void unavailable_doesNothing() {
		when(models.available()).thenReturn(false);
		parkedCar(UUID.randomUUID(), 10, "sports_car");

		ticks(40);

		verify(models, never()).spawn(anyString(), any(Location.class));
		verify(models, never()).has(anyString());
	}

	@Test
	@DisplayName("onShutdown_removesAll: every model is removed and the task cancelled")
	void onShutdown_removesAll() {
		parkedCar(UUID.randomUUID(), 10, "sports_car");
		parkedCar(UUID.randomUUID(), 20, "sports_car");
		ticks(20);

		carModels.onShutdown();

		verify(spawned.get(0)).remove();
		verify(spawned.get(1)).remove();
		verify(task).cancel();
	}

	@Test
	@DisplayName("onClear_removesAllAndRedraws: clear removes every model; the next second draws them again")
	void onClear_removesAllAndRedraws() {
		parkedCar(UUID.randomUUID(), 10, "sports_car");
		ticks(20);

		carModels.onClear();
		verify(spawned.get(0)).remove();
		ticks(20);

		assertEquals(2, spawned.size());
		verify(task, never()).cancel();
	}

	// ---- riding the cart, click boxes ----

	@SuppressWarnings("unchecked")
	private void drivenChange(UUID cart) {
		ArgumentCaptor<Consumer<UUID>> hook = ArgumentCaptor.forClass(Consumer.class);
		verify(cars, atLeastOnce()).setDrivenChange(hook.capture());
		hook.getValue().accept(cart);
	}

	private void park(UUID id, Minecart cart) {
		registry.unregister(id);
		parked.put(id, new ParkedVehicle(vehicle(cart), car("sports_car"), UUID.randomUUID(), 0, 0, 500, null));
	}

	@Test
	@DisplayName("driven_modelRidesTheCart: the moment a car is driven its model rides the cart, and is still posed")
	void driven_modelRidesTheCart() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = parkedCar(id, 10, "sports_car");
		ticks(20);
		ModelInstance model = spawned.get(0);
		verify(model, never()).ride(any());

		parked.remove(id);
		drive(cart, 45f, 0.4);
		drivenChange(id);
		verify(model).ride(cart);

		ticks(1);
		verify(model, atLeastOnce()).pose(10, 64 + CarModels.CART_LIFT, 0, 45f, 0, 0);
	}

	@Test
	@DisplayName("parkedAgain_modelLeavesTheCart: getting out leaves the parts at the pose, at once and with no help from the hook")
	void parkedAgain_modelLeavesTheCart() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = cart(id, 10, 90f);
		drive(cart, 45f, 0.4);
		ticks(20);
		ModelInstance model = spawned.get(0);
		verify(model, atLeastOnce()).ride(cart);
		verify(model, never()).leave();

		park(id, cart);
		drivenChange(id);
		verify(model).leave();
		verify(model, never()).remove();

		ticks(1);
		verify(model, times(2)).leave();
	}

	@Test
	@DisplayName("clickBoxes_parkedOnly: a parked car can be clicked, a driven one cannot from the moment it is, a parked again one at once")
	void clickBoxes_parkedOnly() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = parkedCar(id, 10, "sports_car");
		ticks(20);
		ModelInstance model = spawned.get(0);
		verify(model).clickable(true);
		verify(model, never()).clickable(false);

		clearInvocations(model);
		parked.remove(id);
		drive(cart, 45f, 0.4);
		drivenChange(id);
		verify(model).clickable(false);
		ticks(40);
		verify(model, never()).clickable(true);

		park(id, cart);
		drivenChange(id);
		verify(model).clickable(true);
	}

	@Test
	@DisplayName("clickBoxes_triedAgainEachSecond: refused boxes (a chunk not loaded) are asked for on the slow tick only")
	void clickBoxes_triedAgainEachSecond() {
		parkedCar(UUID.randomUUID(), 10, "sports_car");
		ticks(20);
		ModelInstance model = spawned.get(0);
		verify(model, times(1)).clickable(true);

		ticks(19);
		verify(model, times(1)).clickable(true);
		ticks(1);
		verify(model, times(2)).clickable(true);
	}

	@Test
	@DisplayName("clickBoxes_backAfterARedraw: paint keeps the drawing and its boxes; a reload draws a new one, which gets its own")
	void clickBoxes_backAfterARedraw() {
		UUID id = UUID.randomUUID();
		parkedCar(id, 10, "sports_car");
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		ticks(20);
		ModelInstance first = spawned.get(0);

		assertTrue(carModels.repaint(id, "Body", Material.BLUE_CONCRETE, "Blue"));
		ticks(1);
		verify(first, never()).remove();
		verify(first, never()).clickable(false);

		when(first.current()).thenReturn(false);
		ticks(20);
		assertEquals(2, spawned.size());
		verify(spawned.get(1)).clickable(true);
	}

	@Test
	@DisplayName("modelCar: an entity of a drawn car's model answers its cart; one of any other model, or of none, answers nothing")
	@SuppressWarnings("unchecked")
	void modelCar() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = parkedCar(id, 10, "sports_car");
		ticks(20);
		Entity box   = mock(Entity.class);
		Entity shelf = mock(Entity.class);
		when(models.instanceOf(box)).thenReturn(Optional.of(spawned.get(0)));
		when(models.instanceOf(shelf)).thenReturn(Optional.of(mock(ModelInstance.class)));
		ArgumentCaptor<Function<Entity, Entity>> lookup = ArgumentCaptor.forClass(Function.class);
		verify(cars).setModelCar(lookup.capture());

		assertSame(cart, lookup.getValue().apply(box));
		assertNull(lookup.getValue().apply(shelf));
		assertNull(lookup.getValue().apply(mock(Entity.class)));
	}

	@Test
	@DisplayName("distance_toTheBody: measured to the nearest click box, to the cart when that is nearer or nothing is drawn")
	void distance_toTheBody() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = parkedCar(id, 10, "sports_car");
		Location at   = new Location(world, 4, 64, 0);
		assertEquals(6, carModels.distance(at, cart), 1e-9);

		ticks(20);
		Entity box = mock(Entity.class);
		when(box.getBoundingBox()).thenReturn(new BoundingBox(6.5, 64, -1.2, 9, 65.5, 1.2));
		when(spawned.get(0).entities()).thenReturn(List.of(box));

		assertEquals(2.5, carModels.distance(at, cart), 1e-9);
		assertEquals(0, carModels.distance(new Location(world, 7, 64.5, 0), cart), 1e-9);
		assertEquals(1, carModels.distance(new Location(world, 11, 64, 0), cart), 1e-9);
	}

	@Test
	@DisplayName("refusedRide_triedAgainEachSecond: a ride that was refused or lost is asked for again, once a second and not each tick")
	void refusedRide_triedAgainEachSecond() {
		UUID     id   = UUID.randomUUID();
		Minecart cart = cart(id, 10, 90f);
		drive(cart, 45f, 0.4);
		ticks(20);
		ModelInstance model = spawned.get(0);
		verify(model, times(1)).ride(cart);

		ticks(19);
		verify(model, times(1)).ride(cart);
		ticks(1);
		verify(model, times(2)).ride(cart);
	}

	@Test
	@DisplayName("carGone_modelGoesAtOnce: a car picked up or destroyed takes its model along before the cart is emptied")
	void carGone_modelGoesAtOnce() {
		UUID id = UUID.randomUUID();
		parkedCar(id, 10, "sports_car");
		ticks(20);
		ModelInstance model = spawned.get(0);

		parked.remove(id);
		records.remove(id);
		drivenChange(id);

		verify(model).remove();
		ticks(1);
		verify(model, times(1)).remove();
	}

	@Test
	@DisplayName("crossesRider_partsAreNoRiders: a display of the model on the cart lets no bullet through, the driver behind it does")
	void crossesRider_partsAreNoRiders() {
		UUID   id   = UUID.randomUUID();
		Entity part = mock(Entity.class);
		when(part.getBoundingBox()).thenReturn(new BoundingBox(9.9, 64.9, -0.1, 10.1, 65.1, 0.1));
		drawnAt(id, 10, new ModelHit("Body", 8));
		seat(id, part);

		assertEquals(new CarModels.ZoneHit(id, "Body", 8), carModels.zoneHit(origin(0), EAST, 40, null).orElseThrow());

		seat(id, rider(10, 64.2));
		assertTrue(carModels.zoneHit(origin(0), EAST, 40, null).isEmpty());
	}

	// ---- zones ----

	private ModelInstance drawnAt(UUID id, double x, ModelHit hit) {
		parkedCar(id, x, "sports_car");
		ticks(20);
		ModelInstance model = spawned.get(spawned.size() - 1);
		when(model.rayHit(any(), any(), anyDouble(), any())).thenReturn(Optional.ofNullable(hit));
		return model;
	}

	private void seat(UUID cart, Entity rider) {
		parked.get(cart).getEntity().getBukkitEntity().getPassengers().add(rider);
	}

	@Test
	@DisplayName("zoneHit_nearestZone: the nearer car wins; the except cart is skipped; an undrawn car gives nothing")
	void zoneHit_nearestZone() {
		UUID near = UUID.randomUUID();
		UUID far  = UUID.randomUUID();
		drawnAt(far, 20, new ModelHit("Body", 19));
		drawnAt(near, 10, new ModelHit("Body", 9));

		Optional<CarModels.ZoneHit> hit = carModels.zoneHit(origin(0), EAST, 64, null);
		assertEquals(new CarModels.ZoneHit(near, "Body", 9), hit.orElseThrow());

		assertEquals(far, carModels.zoneHit(origin(0), EAST, 64, near).orElseThrow().cart());

		// an undrawn car nearer on the ray (parked, not yet drawn) changes nothing
		parkedCar(UUID.randomUUID(), 5, "sports_car");
		assertEquals(near, carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow().cart());
	}

	@Test
	@DisplayName("zoneHit_riderInLine_givesNothing: a seated driver on the ray gives nothing; nobody in the car gives Body")
	void zoneHit_riderInLine_givesNothing() {
		UUID id = UUID.randomUUID();
		drawnAt(id, 10, new ModelHit("Body", 9));

		assertEquals("Body", carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow().zone());

		seat(id, rider(10, 64.2));
		assertTrue(carModels.zoneHit(origin(0), EAST, 64, null).isEmpty());
	}

	@Test
	@DisplayName("zoneHit_riderBeyondMax_stillYields: max ends inside the body, short of the driver: nothing")
	void zoneHit_riderBeyondMax_stillYields() {
		UUID id = UUID.randomUUID();
		drawnAt(id, 10, new ModelHit("Body", 9));
		seat(id, rider(10.5, 64.2));

		assertTrue(carModels.zoneHit(origin(0), EAST, 9.2, null).isEmpty());
	}

	@Test
	@DisplayName("zoneHit_originInsideBody: the driver ahead gives nothing; the driver behind the origin gives Body at 0")
	void zoneHit_originInsideBody_riderAhead_yields() {
		UUID id = UUID.randomUUID();
		drawnAt(id, 10, new ModelHit("Body", 0));

		Player ahead = rider(10.5, 64.2);
		seat(id, ahead);
		assertTrue(carModels.zoneHit(origin(9.5), EAST, 2, null).isEmpty());

		parked.get(id).getEntity().getBukkitEntity().getPassengers().clear();
		seat(id, rider(8.5, 64.2));
		assertEquals(new CarModels.ZoneHit(id, "Body", 0), carModels.zoneHit(origin(9.5), EAST, 2, null).orElseThrow());
	}

	@Test
	@DisplayName("zoneHit_npcRiderCounts: a passenger that is not a player on the ray gives nothing")
	void zoneHit_npcRiderCounts() {
		UUID id = UUID.randomUUID();
		drawnAt(id, 10, new ModelHit("Body", 9));
		Zombie npc = mock(Zombie.class);
		when(npc.getBoundingBox()).thenReturn(new BoundingBox(9.7, 64.2, -0.3, 10.3, 66, 0.3));
		seat(id, npc);

		assertTrue(carModels.zoneHit(origin(0), EAST, 64, null).isEmpty());
	}

	@Test
	@DisplayName("zoneHit_tyreBeforeRider_isTheTyre: a ray through a tyre zone and then the driver hits that tyre")
	void zoneHit_tyreBeforeRider_isTheTyre() {
		UUID id = UUID.randomUUID();
		drawnAt(id, 10, new ModelHit("Front_Tyre_Left", 8.5));
		seat(id, rider(10, 64.2));

		assertEquals(new CarModels.ZoneHit(id, "Front_Tyre_Left", 8.5),
		             carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow());
	}

	@Test
	@DisplayName("zoneHit_riderInOneCar_otherCarStillHit: the first car's driver on the ray leaves the second car's Body")
	void zoneHit_riderInOneCar_otherCarStillHit() {
		UUID first  = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		drawnAt(first, 10, new ModelHit("Body", 9));
		drawnAt(second, 20, new ModelHit("Body", 19));
		Player driver = rider(10, 64.2);
		seat(first, driver);

		assertEquals(new CarModels.ZoneHit(second, "Body", 19),
		             carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow());

		when(driver.getBoundingBox()).thenReturn(new BoundingBox(9.7, 80, -0.3, 10.3, 81.8, 0.3));
		assertEquals(new CarModels.ZoneHit(first, "Body", 9),
		             carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow());
	}

	@Test
	@DisplayName("zoneHit_unhittableRider_stopsOnBody: a rider the shot cannot hit leaves Body; one it can hit gives nothing (GC-5)")
	void zoneHit_unhittableRider_stopsOnBody() {
		UUID id = UUID.randomUUID();
		drawnAt(id, 10, new ModelHit("Body", 9));
		Player driver = rider(10, 64.2);
		seat(id, driver);

		assertEquals(new CarModels.ZoneHit(id, "Body", 9),
		             carModels.zoneHit(origin(0), EAST, 64, null, null, rider -> rider != driver).orElseThrow());
		assertTrue(carModels.zoneHit(origin(0), EAST, 64, null, null, rider -> true).isEmpty());
	}

	@Test
	@DisplayName("zoneHit_shooterInsideBody_passesThatCar: a car whose zone holds the shot's origin gives nothing for the "
				 + "whole shot; the next car still stops it (GC-6)")
	void zoneHit_shooterInsideBody_passesThatCar() {
		UUID     own  = UUID.randomUUID();
		UUID     next = UUID.randomUUID();
		Location eye  = origin(10);
		drawnAt(own, 10, new ModelHit("Body", 0));
		ModelInstance nextModel = drawnAt(next, 20, new ModelHit("Body", 9.5));
		when(nextModel.rayHit(eq(eye), eq(EAST), eq(0.0), any())).thenReturn(Optional.empty());

		assertEquals(new CarModels.ZoneHit(next, "Body", 9.5),
		             carModels.zoneHit(eye, EAST, 64, null, eye, rider -> true).orElseThrow());
		// a stepped bullet's later step, still inside the shooter's car body
		assertEquals(next, carModels.zoneHit(origin(10.5), EAST, 64, null, eye, rider -> true).orElseThrow().cart());
		// without the shot's origin (an older caller) the car the ray starts in still gives Body at 0
		assertEquals(own, carModels.zoneHit(eye, EAST, 64, null).orElseThrow().cart());
	}

	@Test
	@DisplayName("isTyre_needsNameAndGroup: Front_Tyre_Left yes; Body no; Tyre_Rack without a group no")
	void isTyre_needsNameAndGroup() {
		UUID id = UUID.randomUUID();
		drawnAt(id, 10, null);

		assertTrue(carModels.isTyre(id, "Front_Tyre_Left"));
		assertFalse(carModels.isTyre(id, "Body"));
		assertFalse(carModels.isTyre(id, "Tyre_Rack"));
		assertFalse(carModels.isTyre(UUID.randomUUID(), "Front_Tyre_Left"));
	}

	// ---- hidden parts ----

	@Test
	@DisplayName("puncture_hidesThatTyre: only that car's instance hides the tyre; an unknown zone gives false")
	void puncture_hidesThatTyre() {
		UUID a = UUID.randomUUID();
		UUID b = UUID.randomUUID();
		ModelInstance first  = drawnAt(a, 10, null);
		ModelInstance second = drawnAt(b, 20, null);

		assertTrue(carModels.puncture(a, "Front_Tyre_Left"));

		verify(first).show("Front_Tyre_Left", false);
		verify(second, never()).show("Front_Tyre_Left", false);
		assertFalse(carModels.puncture(a, "Spoiler"));
		assertFalse(carModels.puncture(UUID.randomUUID(), "Front_Tyre_Left"));
	}

	@Test
	@DisplayName("puncture_isStoredOnTheCar: a parked car's record holds the name; a driven car's session does")
	void puncture_isStoredOnTheCar() {
		UUID parkedId = UUID.randomUUID();
		drawnAt(parkedId, 10, null);
		carModels.puncture(parkedId, "Front_Tyre_Left");
		assertEquals(Set.of("Front_Tyre_Left"), records.get(parkedId).getHiddenParts());

		UUID           drivenId = UUID.randomUUID();
		VehicleSession session  = drive(cart(drivenId, 30, 0f), 0f, 0);
		ticks(20);
		assertTrue(carModels.puncture(drivenId, "Rear_Tyre_Right"));
		assertEquals(Set.of("Rear_Tyre_Right"), session.getHiddenParts());
	}

	private UUID flatParked(double multiplier, String... stored) {
		UUID id = UUID.randomUUID();
		parkedCar(id, 10, "sports_car");
		records.get(id).setTyreMultiplier(multiplier);
		records.get(id).setHiddenParts(List.of(stored));
		ticks(20);
		return id;
	}

	private Set<String> hiddenOfLast() {
		return hidden.get(spawned.get(spawned.size() - 1));
	}

	@Test
	@DisplayName("restart_hidesOnlyTheStoredTyre: a flat record holding Front_Tyre_Left hides only that group")
	void restart_hidesOnlyTheStoredTyre() {
		flatParked(0.5, "Front_Tyre_Left");

		assertEquals(Set.of("Front_Tyre_Left"), hiddenOfLast());
	}

	@Test
	@DisplayName("twoStoredTyres_bothHidden: two stored tyres hidden, the other two shown")
	void twoStoredTyres_bothHidden() {
		flatParked(0.5, "Front_Tyre_Left", "Rear_Tyre_Right");

		assertEquals(Set.of("Front_Tyre_Left", "Rear_Tyre_Right"), hiddenOfLast());
	}

	@Test
	@DisplayName("storedNameTheModelLacks_isIgnored: Spoiler and Front_Tyre_Left stored: only the tyre is hidden")
	void storedNameTheModelLacks_isIgnored() {
		flatParked(0.5, "Spoiler", "Front_Tyre_Left");

		assertEquals(Set.of("Front_Tyre_Left"), hiddenOfLast());
	}

	@Test
	@DisplayName("flatWithoutStoredParts_hidesAllTyres: an empty set, or only Spoiler, hides all four tyres")
	void flatWithoutStoredParts_hidesAllTyres() {
		flatParked(0.5);
		assertEquals(TYRES, hiddenOfLast());

		flatParked(0.5, "Spoiler");
		assertEquals(TYRES, hiddenOfLast());
	}

	@Test
	@DisplayName("repaired_showsAllTyres: a car that stops being flat shows all four and empties the stored set")
	void repaired_showsAllTyres() {
		UUID id = flatParked(0.5, "Front_Tyre_Left");

		records.get(id).setTyreMultiplier(1.0);
		ticks(1);

		assertTrue(hiddenOfLast().isEmpty());
		assertTrue(records.get(id).getHiddenParts().isEmpty());
	}

	@Test
	@DisplayName("tyresComeFromTheModel: Tyre_A, Tyre_B, Tyre_C flat with no stored name: exactly those are hidden")
	void tyresComeFromTheModel() {
		groupsOfNext = Set.of("Tyre_A", "Tyre_B", "Tyre_C", "Door");

		flatParked(0.5);

		assertEquals(Set.of("Tyre_A", "Tyre_B", "Tyre_C"), hiddenOfLast());
	}

	@Test
	@DisplayName("spikedParked_shotStoresNothing: a flat car with no stored name the model has stays bare after a shot")
	void spikedParked_shotStoresNothing() {
		UUID id = flatParked(0.5);

		assertTrue(carModels.puncture(id, "Front_Tyre_Left"));
		ticks(1);

		assertTrue(records.get(id).getHiddenParts().isEmpty());
		assertEquals(TYRES, hiddenOfLast());

		UUID spoiler = flatParked(0.5, "Spoiler");
		assertTrue(carModels.puncture(spoiler, "Front_Tyre_Left"));
		ticks(1);

		assertEquals(Set.of("Spoiler"), records.get(spoiler).getHiddenParts());
		assertEquals(TYRES, hiddenOfLast());
	}

	/**
	 * Zones laid out on x for a ray going EAST, as {name, from, to} triples: a point inside a zone hits it at 0, a zone
	 * ahead at its near edge, a tie goes to the zone listed first, and a zone the filter rejects is not tested (as
	 * keystone-model's rayHit).
	 */
	private static void zonesOnX(ModelInstance model, Object... nameFromTo) {
		Mockito.doAnswer(a -> {
			double   x    = a.<Location>getArgument(0).getX();
			double   max  = a.<Double>getArgument(2);
			Predicate<String> zones = a.getArgument(3);
			ModelHit          best  = null;
			for (int i = 0; i < nameFromTo.length; i += 3) {
				if (zones != null && !zones.test((String) nameFromTo[i])) continue;
				double from = (Double) nameFromTo[i + 1];
				double to   = (Double) nameFromTo[i + 2];
				double at   = Math.max(0, from - x);
				if (x > to || at > max || best != null && at >= best.distance()) continue;
				best = new ModelHit((String) nameFromTo[i], at);
			}
			return Optional.ofNullable(best);
		}).when(model).rayHit(any(), any(), anyDouble(), any());
	}

	@Test
	@DisplayName("zoneHit_shotTyre_letsTheRayThrough: a hidden tyre's zone stops nothing; the next zone or nothing is hit")
	void zoneHit_shotTyre_letsTheRayThrough() {
		UUID          id    = UUID.randomUUID();
		ModelInstance model = drawnAt(id, 10, null);
		zonesOnX(model, "Front_Tyre_Right", 8.5, 8.85, "Front_Tyre_Left", 11.15, 11.5);
		assertTrue(carModels.puncture(id, "Front_Tyre_Right"));

		CarModels.ZoneHit hit = carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow();
		assertEquals("Front_Tyre_Left", hit.zone());
		assertEquals(11.15, hit.distance(), 0.06);

		assertTrue(carModels.puncture(id, "Front_Tyre_Left"));
		assertTrue(carModels.zoneHit(origin(0), EAST, 64, null).isEmpty(), "both tyres gone: the ray goes on");

		zonesOnX(model, "Front_Tyre_Right", 8.5, 8.85, "Body", 9.0, 11.0);
		hit = carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow();
		assertEquals("Body", hit.zone());
		assertEquals(9.0, hit.distance(), 0.06);
		assertTrue(carModels.zoneHit(origin(0), EAST, 8.95, null).isEmpty(), "max ends before the body");
	}

	@Test
	@DisplayName("zoneHit_shownZoneRightBehindHiddenOne_atItsTrueDistance: the body touching a shot-off tyre is hit where "
				 + "it starts, not late")
	void zoneHit_shownZoneRightBehindHiddenOne_atItsTrueDistance() {
		UUID          id    = UUID.randomUUID();
		ModelInstance model = drawnAt(id, 10, null);
		zonesOnX(model, "Front_Tyre_Right", 8.5, 8.87, "Body", 8.87, 11.0);
		assertTrue(carModels.puncture(id, "Front_Tyre_Right"));

		assertEquals(new CarModels.ZoneHit(id, "Body", 8.87),
		             carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow());
		// a shooter standing in the shot-off tyre's zone is not inside the car: the body still stops the shot
		CarModels.ZoneHit inside = carModels.zoneHit(origin(8.7), EAST, 64, null, origin(8.7), rider -> true)
		                                    .orElseThrow();
		assertEquals("Body", inside.zone());
		assertEquals(0.17, inside.distance(), 1e-9);
	}

	@Test
	@DisplayName("zoneHit_spikedCar_tyresStopNothing: a car flat with no stored name hides every tyre; none stops a ray")
	void zoneHit_spikedCar_tyresStopNothing() {
		UUID          id    = flatParked(0.5);
		ModelInstance model = spawned.get(spawned.size() - 1);
		zonesOnX(model, "Front_Tyre_Right", 8.5, 8.85, "Front_Tyre_Left", 11.15, 11.5);

		assertTrue(carModels.zoneHit(origin(0), EAST, 64, null).isEmpty());
		assertTrue(records.get(id).getHiddenParts().isEmpty(), "the saved state stays as it was");

		zonesOnX(model, "Front_Tyre_Right", 8.5, 8.85, "Body", 9.0, 11.0);
		assertEquals("Body", carModels.zoneHit(origin(0), EAST, 64, null).orElseThrow().zone());
	}

	@Test
	@DisplayName("secondShot_onAShotCar_isStored: flat from Front_Tyre_Left, a shot on Rear_Tyre_Right hides both (G-2)")
	void secondShot_onAShotCar_isStored() {
		UUID id = flatParked(0.5, "Front_Tyre_Left");

		assertTrue(carModels.puncture(id, "Rear_Tyre_Right"));
		ticks(1);

		assertEquals(Set.of("Front_Tyre_Left", "Rear_Tyre_Right"), records.get(id).getHiddenParts());
		assertEquals(Set.of("Front_Tyre_Left", "Rear_Tyre_Right"), hiddenOfLast());
	}

	@Test
	@DisplayName("spikedDriven_shotStoresNothing: a flat driven car with no stored name stays bare after a shot")
	void spikedDriven_shotStoresNothing() {
		UUID           id      = UUID.randomUUID();
		VehicleSession session = drive(cart(id, 30, 0f), 0f, 0);
		when(session.isFlat()).thenReturn(true);
		ticks(20);

		assertTrue(carModels.puncture(id, "Front_Tyre_Left"));
		ticks(1);

		assertTrue(session.getHiddenParts().isEmpty());
		assertEquals(TYRES, hiddenOfLast());
	}

	@Test
	@DisplayName("redraw_reappliesTyres: after a reload a punctured car's new instance has that tyre hidden")
	void redraw_reappliesTyres() {
		UUID id = flatParked(1.0);
		carModels.puncture(id, "Front_Tyre_Left");
		records.get(id).setTyreMultiplier(0.5);
		ticks(1);
		assertEquals(Set.of("Front_Tyre_Left"), hiddenOfLast());

		when(spawned.get(0).current()).thenReturn(false);
		ticks(19);

		assertEquals(2, spawned.size());
		assertEquals(Set.of("Front_Tyre_Left"), hiddenOfLast());
	}

	// ---- a tyre that was hit and holds ----

	@SuppressWarnings("unchecked")
	private IRepository<ParkedCar> repository() {
		IRepository<ParkedCar> repository = mock(IRepository.class);
		when(cars.getParkedCarRepository()).thenReturn(repository);
		return repository;
	}

	@Test
	@DisplayName("sameShot: another hit on a tyre within the gap; another tyre, another car or a later hit is a new shot")
	void sameShot() {
		UUID id = UUID.randomUUID();

		assertFalse(carModels.sameShot(id, "Front_Tyre_Left", 6));
		assertTrue(carModels.sameShot(id, "Front_Tyre_Left", 6));
		assertFalse(carModels.sameShot(id, "Rear_Tyre_Left", 6));
		assertFalse(carModels.sameShot(UUID.randomUUID(), "Front_Tyre_Left", 6));

		ticks(5);
		assertTrue(carModels.sameShot(id, "Front_Tyre_Left", 6));
		ticks(1);
		assertFalse(carModels.sameShot(id, "Front_Tyre_Left", 6), "the gap runs from the counted hit, not the last one");
		ticks(1);
		assertFalse(carModels.sameShot(id, "Front_Tyre_Left", 1), "a gap of 1 is the pellets of one tick");
	}

	@Test
	@DisplayName("wearTyre: with 3 shots two are counted and saved, the tyre stays drawn, the third bursts it")
	void wearTyre_parked() {
		IRepository<ParkedCar> repository = repository();
		UUID                   id         = flatParked(1.0);

		assertTrue(carModels.wearTyre(id, "Front_Tyre_Left", 3));
		ticks(1);
		assertEquals(Set.of("Front_Tyre_Left:1"), records.get(id).getHiddenParts());
		assertTrue(carModels.wearTyre(id, "Front_Tyre_Left", 3));
		ticks(20);
		assertEquals(Set.of("Front_Tyre_Left:2"), records.get(id).getHiddenParts());
		verify(repository, times(2)).save(records.get(id));
		assertTrue(hiddenOfLast().isEmpty());

		assertFalse(carModels.wearTyre(id, "Front_Tyre_Left", 3));
		assertTrue(carModels.puncture(id, "Front_Tyre_Left"));
		assertEquals(Set.of("Front_Tyre_Left"), records.get(id).getHiddenParts());
	}

	@Test
	@DisplayName("wearTyre: one shot to burst stores nothing; a cart with no car stores nothing")
	void wearTyre_firstShotBursts() {
		UUID id = flatParked(1.0);

		assertFalse(carModels.wearTyre(id, "Front_Tyre_Left", 1));
		assertFalse(carModels.wearTyre(UUID.randomUUID(), "Front_Tyre_Left", 2));
		assertTrue(records.get(id).getHiddenParts().isEmpty());
	}

	@Test
	@DisplayName("wearTyre: beside a burst tyre a damaged one stays drawn, and no part is ever asked for by the entry's name")
	void wearTyre_besideABurstOne() {
		repository();
		UUID id = flatParked(0.5, "Front_Tyre_Left");

		assertTrue(carModels.wearTyre(id, "Rear_Tyre_Right", 2));
		ticks(1);
		assertEquals(Set.of("Front_Tyre_Left"), hiddenOfLast());

		records.get(id).setTyreMultiplier(1.0);
		ticks(1);
		assertEquals(Set.of("Rear_Tyre_Right:1"), records.get(id).getHiddenParts(), "only the burst one is dropped");
		assertTrue(hiddenOfLast().isEmpty());
		verify(spawned.get(spawned.size() - 1), never()).show(ArgumentMatchers.contains(":"), anyBoolean());
	}

	@Test
	@DisplayName("wearTyre: a car a spike strip left bare has no tyre to damage")
	void wearTyre_bareCar() {
		UUID id = flatParked(0.5);

		assertFalse(carModels.wearTyre(id, "Front_Tyre_Left", 2));
		assertTrue(records.get(id).getHiddenParts().isEmpty());
	}

	/** Leaks after 10 seconds, as the ray targets set it; returns the tyres that went flat. */
	private List<String> leaks(int seconds) {
		List<String> flat = new ArrayList<>();
		carModels.setLeaks(() -> seconds, (cart, tyre) -> {
			flat.add(tyre);
			carModels.puncture(cart, tyre);
		});
		return flat;
	}

	@Test
	@DisplayName("leak: a damaged tyre goes flat by itself after Leak_Seconds, once, and no other tyre does")
	void leak() {
		repository();
		List<String> flat = leaks(10);
		UUID         id   = flatParked(1.0);
		carModels.wearTyre(id, "Front_Tyre_Left", 2);

		ticks(200);
		assertEquals(List.of(), flat, "seen damaged on the first pass, 20 ticks in");
		ticks(20);
		assertEquals(List.of("Front_Tyre_Left"), flat);
		ticks(400);
		assertEquals(List.of("Front_Tyre_Left"), flat);
	}

	@Test
	@DisplayName("leak: the clock goes on while somebody drives the car away")
	void leak_driven() {
		repository();
		List<String> flat = leaks(10);
		UUID         id   = UUID.randomUUID();
		Minecart     cart = parkedCar(id, 10, "sports_car");
		ticks(20);
		carModels.wearTyre(id, "Rear_Tyre_Left", 2);
		ticks(100);

		parked.remove(id);
		records.remove(id);
		VehicleSession session = drive(cart, 0f, 0.5);
		session.getHiddenParts().add("Rear_Tyre_Left:1");
		ticks(100);
		assertEquals(List.of(), flat);
		ticks(20);
		assertEquals(List.of("Rear_Tyre_Left"), flat);
	}

	@Test
	@DisplayName("leak: a mended tyre starts again when it is hit again; 0 seconds = never")
	void leak_mended() {
		repository();
		List<String> flat = leaks(10);
		UUID         id   = flatParked(1.0);
		carModels.wearTyre(id, "Front_Tyre_Left", 2);
		ticks(180);
		records.get(id).setHiddenParts(List.of());
		ticks(20);
		carModels.wearTyre(id, "Front_Tyre_Left", 2);
		ticks(200);
		assertEquals(List.of(), flat);
		ticks(20);
		assertEquals(List.of("Front_Tyre_Left"), flat);

		List<String> never = leaks(0);
		carModels.wearTyre(id, "Rear_Tyre_Left", 2);
		ticks(2000);
		assertEquals(List.of(), never);
	}

	@Test
	@DisplayName("leak: a tyre that is gone already, on a car a spike strip left bare, does not burst again")
	void leak_bareCar() {
		repository();
		List<String> flat = leaks(10);
		flatParked(0.5, "Front_Tyre_Left:1");

		ticks(400);
		assertEquals(List.of(), flat);
	}

	// ---- paint ----

	private static Car painted(Map<String, Material> paint) {
		return Car.builder().carId("sports_car_black").displayName("Car").itemMaterial(Material.MINECART).lore(List.of())
		          .maxSpeed(0.8).maxDurability(500).model("sports_car").paint(paint).build();
	}

	/** A parked car with no record, as a transient car is. */
	private Minecart park(UUID id, double x, Car car) {
		Minecart cart = cart(id, x, 0f);
		parked.put(id, new ParkedVehicle(vehicle(cart), car, UUID.randomUUID(), 0, 0, 500, null));
		return cart;
	}

	private static List<String> warningsWhile(Runnable run) {
		List<String> warnings = new ArrayList<>();
		org.apache.logging.log4j.core.Logger logger =
				(org.apache.logging.log4j.core.Logger) Logger.getLogger(CarModels.class);
		AbstractAppender capture = new AbstractAppender("car-models-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				if (event.getLevel() == Level.WARN) {
					warnings.add(event.getMessage().getFormattedMessage());
				}
			}
		};
		capture.start();
		logger.addAppender(capture);
		try {
			run.run();
		} finally {
			logger.removeAppender(capture);
		}
		return warnings;
	}

	@Test
	@DisplayName("paint_onEveryDraw: painted once per drawing: the first, after a models reload, after a clear")
	void paint_onEveryDraw() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		park(UUID.randomUUID(), 10, painted(Map.of("Body", Material.BLACK_CONCRETE)));

		ticks(60);
		assertEquals(1, spawned.size());

		when(spawned.get(0).current()).thenReturn(false);
		ticks(20);
		assertEquals(2, spawned.size());

		carModels.onClear();
		ticks(40);
		assertEquals(3, spawned.size());

		for (ModelInstance model : spawned) {
			verify(model, times(1)).paint("Body", Material.BLACK_CONCRETE);
		}
	}

	@Test
	@DisplayName("paint_drivenCar: a driven car (a police car is one) is painted; a car with no Paint is not")
	void paint_drivenCar() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		VehicleSession session = drive(cart(UUID.randomUUID(), 10, 0f), 0f, 0.4);
		when(session.getCar()).thenReturn(painted(Map.of("Body", Material.BLACK_CONCRETE)));
		ticks(20);
		verify(spawned.get(0)).paint("Body", Material.BLACK_CONCRETE);

		parkedCar(UUID.randomUUID(), 30, "sports_car");
		ticks(20);
		assertEquals(2, spawned.size());
		verify(spawned.get(1), never()).paint(anyString(), any());
	}

	@Test
	@DisplayName("ownPaint_overTheTypes: on every draw the car's own paint wins slot by slot, the type's fills the rest; "
				 + "a slot or material that is gone is skipped with no warning; parked and driven")
	void ownPaint_overTheTypes() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body", "Doors", "Trim"));
		Car      car = painted(Map.of("Body", Material.BLACK_CONCRETE, "Doors", Material.WHITE_CONCRETE));
		CarPaint own = new CarPaint("Body=BLUE_CONCRETE,Stripe=RED_CONCRETE,Trim=NO_SUCH_THING", "blue");
		UUID     id  = UUID.randomUUID();
		park(id, 10, car);
		parked.get(id).setPaint(own);
		VehicleSession session = drive(cart(UUID.randomUUID(), 20, 0f), 0f, 0.4);
		when(session.getCar()).thenReturn(car);
		when(session.getPaint()).thenReturn(own);

		assertEquals(List.of(), warningsWhile(() -> ticks(20)));
		spawned.forEach(model -> when(model.current()).thenReturn(false));
		ticks(20);

		assertEquals(4, spawned.size());
		for (ModelInstance model : spawned) {
			verify(model).paint("Body", Material.BLUE_CONCRETE);
			verify(model).paint("Doors", Material.WHITE_CONCRETE);
			verify(model, times(2)).paint(anyString(), any());
		}
	}

	@Test
	@DisplayName("repaint: the drawn model changes at once and the car gets the paint and its name")
	void repaint_atOnce() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		UUID id = UUID.randomUUID();
		park(id, 10, painted(Map.of()));
		ticks(20);

		assertTrue(carModels.repaint(id, "Body", Material.BLUE_CONCRETE, "blue"));

		verify(spawned.get(0)).paint("Body", Material.BLUE_CONCRETE);
		verify(cars).setPaint(id, new CarPaint("Body=BLUE_CONCRETE", "blue"));
	}

	@Test
	@DisplayName("repaint: a car whose model is not drawn is painted all the same")
	void repaint_notDrawn() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		UUID id = UUID.randomUUID();
		park(id, 10, painted(Map.of()));

		assertTrue(carModels.repaint(id, "Body", Material.BLUE_CONCRETE, "blue"));
		verify(cars).setPaint(id, new CarPaint("Body=BLUE_CONCRETE", "blue"));
	}

	@Test
	@DisplayName("repaint: refused for no car, a type without a model and a slot the model does not have")
	void repaint_refused() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		UUID plain = UUID.randomUUID();
		UUID id    = UUID.randomUUID();
		park(plain, 10, car(null));
		park(id, 20, painted(Map.of()));

		assertFalse(carModels.repaint(UUID.randomUUID(), "Body", Material.BLUE_CONCRETE, "blue"));
		assertFalse(carModels.repaint(plain, "Body", Material.BLUE_CONCRETE, "blue"));
		assertFalse(carModels.repaint(id, "Doors", Material.BLUE_CONCRETE, "blue"));
		verify(cars, never()).setPaint(any(), any());
	}

	@Test
	@DisplayName("repaint: a server that draws no models has nothing to paint, so nobody pays for a color he cannot see")
	void repaint_nothingDrawn() {
		when(models.available()).thenReturn(false);
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		UUID id  = UUID.randomUUID();
		Car  car = painted(Map.of());
		park(id, 20, car);

		assertTrue(carModels.paintSlots(car).isEmpty());
		assertFalse(carModels.repaint(id, "Body", Material.BLUE_CONCRETE, "blue"));
		verify(cars, never()).setPaint(any(), any());
	}

	@Test
	@DisplayName("paint_beforeTheTyresAreHidden: a car restored flat is painted first, then loses its tyre")
	void paint_beforeTheTyresAreHidden() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		UUID id = UUID.randomUUID();
		park(id, 10, painted(Map.of("Body", Material.BLACK_CONCRETE)));
		ParkedCar record = new ParkedCar("db", "sports_car_black", "world", 10, 64, 0, 0f, 0, 0, 500, null, null);
		record.setTyreMultiplier(0.5);
		record.getHiddenParts().add("Front_Tyre_Left");
		records.put(id, record);

		ticks(20);

		InOrder order = inOrder(spawned.get(0));
		order.verify(spawned.get(0)).paint("Body", Material.BLACK_CONCRETE);
		order.verify(spawned.get(0)).show("Front_Tyre_Left", false);
	}

	@Test
	@DisplayName("paint_unknownSlot_warnsOncePerTypeAndLoad: with no car in the world, once per load of cars.yml or "
				 + "models.yml, however it was reloaded")
	void paint_unknownSlot_warnsOncePerTypeAndLoad() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		Map<String, Material> paint = Map.of("Body", Material.BLACK_CONCRETE, "Bdy", Material.WHITE_CONCRETE);
		types.register("sports_car_black", painted(paint));
		types.register("sports_car", painted(Map.of("Body", Material.RED_CONCRETE)));
		types.register("pickup_truck", car(null));

		List<String> first = warningsWhile(() -> ticks(60));
		assertEquals(1, first.size(), first::toString);
		assertTrue(first.get(0).contains("sports_car_black") && first.get(0).contains("[Bdy]"), first::toString);

		// models.yml read again, still without the slot
		modelsFile = new Object();
		assertEquals(1, warningsWhile(() -> ticks(40)).size());

		// cars.yml read again: new Car objects
		types.clear();
		types.register("sports_car_black", painted(paint));
		assertEquals(1, warningsWhile(() -> ticks(40)).size());

		// models.yml got the slot
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body", "Bdy"));
		modelsFile = new Object();
		assertEquals(List.of(), warningsWhile(() -> ticks(40)));
		verify(models, never()).spawn(anyString(), any(Location.class));
	}

	@Test
	@DisplayName("paint_unknownSlot_otherSlotsApply: the slot the model has is painted, and no drawn car adds a warning")
	void paint_unknownSlot_otherSlotsApply() {
		when(models.paintSlots("sports_car")).thenReturn(Set.of("Body"));
		Car car = painted(Map.of("Body", Material.BLACK_CONCRETE, "Stripe", Material.WHITE_CONCRETE));
		types.register("sports_car_black", car);
		park(UUID.randomUUID(), 10, car);
		park(UUID.randomUUID(), 20, car);

		assertEquals(1, warningsWhile(() -> ticks(60)).size());
		park(UUID.randomUUID(), 30, car);
		assertEquals(List.of(), warningsWhile(() -> ticks(20)));

		assertEquals(3, spawned.size());
		for (ModelInstance model : spawned) {
			verify(model).paint("Body", Material.BLACK_CONCRETE);
			verify(model, never()).paint(eq("Stripe"), any());
		}
	}

	@Test
	@DisplayName("paint_unknownModel_noSlotWarning: a Model that is not loaded, or no display API, gives no slot warning")
	void paint_unknownModel_noSlotWarning() {
		types.register("sports_car_black", painted(Map.of("Body", Material.BLACK_CONCRETE)));
		when(models.has("sports_car")).thenReturn(false);
		assertEquals(List.of(), warningsWhile(() -> ticks(20)));

		when(models.has("sports_car")).thenReturn(true);
		when(models.available()).thenReturn(false);
		modelsFile = new Object();
		assertEquals(List.of(), warningsWhile(() -> ticks(20)));
	}
}
