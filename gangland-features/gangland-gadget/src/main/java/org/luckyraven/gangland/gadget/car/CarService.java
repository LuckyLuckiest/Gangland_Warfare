package org.luckyraven.gangland.gadget.car;

import io.netty.channel.Channel;
import lombok.CustomLog;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleMovementTask;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.MinecartVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.car.vehicle.packet.VehicleInputInterceptor;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.nms.input.PlayerInputInterceptor;
import org.luckyraven.gangland.item.fuel.FuelKey;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * High-level API for placing, mounting, picking up, and destroying active car vehicles.
 *
 * <h3>Lifecycle</h3>
 * <ol>
 *   <li>Player right-clicks the car item on a block → {@link #placeCar} spawns the entity and
 *       registers a {@link ParkedVehicle}. The caller consumes the item.</li>
 *   <li>Player right-clicks the entity → {@link #mountCar} creates a {@link VehicleSession},
 *       mounts the player, and starts the movement task.</li>
 *   <li>Player dismounts (shift) → {@link #parkCar} tears down the session, returns to parked.</li>
 *   <li>Player shift+right-clicks the entity (while parked) → {@link #pickupCar} returns the item.</li>
 * </ol>
 *
 * <h3>Cross-reload persistence</h3>
 * Parked vehicle state (car ID, location, fuel, durability, placer UUID) is stored in the database
 * via {@link IRepository}. On plugin enable, {@link #reloadParkedVehicles} loads all records and
 * re-spawns the Minecart entities so the cars appear in the world exactly where they were left.
 */
@CustomLog
@Getter
public class CarService implements BeanLifecycle {

	/** The tyres a spike strip takes from a car with no drawn model to count them on. */
	private static final int PLAIN_TYRES = 4;

	private final CarManager             carManager;
	private final VehicleRegistry        vehicleRegistry;
	private final JavaPlugin             plugin;
	private final IRepository<ParkedCar> parkedCarRepository;
	private final FuelService            fuelService;
	private final GadgetPhysicsConfig    physicsConfig;

	/**
	 * Placed-but-not-driven vehicles, keyed by entity UUID.
	 */
	private final Map<UUID, ParkedVehicle> parkedVehicles = new ConcurrentHashMap<>();

	/**
	 * Database records for placed vehicles, keyed by entity UUID. Retained across mount/unmount cycles so the same
	 * {@code dbId} is reused on update, avoiding orphaned DB rows.
	 */
	private final Map<UUID, ParkedCar> parkedCarRecords = new ConcurrentHashMap<>();

	/**
	 * Entity UUIDs of cars placed through {@link #placeTransient}: never saved, no record, no item on pickup.
	 */
	private final Set<UUID> transientCars = ConcurrentHashMap.newKeySet();

	/**
	 * Whether this server draws a car's model ({@code CarModels} sets it); a car it does not draw is a plain minecart
	 * and is saved as one. False until set.
	 */
	private Predicate<Car> drawable = car -> false;

	/** The yaw {@code CarModels} last drew a car's model with, null for none (it sets it). */
	private Function<UUID, Float> drawnYaw = cart -> null;

	/** The tyre groups of the model {@code CarModels} drew for a car, empty for none (it sets it). */
	private Function<UUID, Set<String>> drawnTyres = cart -> Set.of();

	/** Told the cart's UUID when a car started or stopped being driven, or went ({@code CarModels} sets it). */
	private Consumer<UUID> drivenChange = cart -> { };

	/** The cart of the car an entity of a drawn model belongs to, null for none ({@code CarModels} sets it). */
	private Function<Entity, Entity> modelCar = entity -> null;

	/** What a driver is told when his car is destroyed; the module configuration sets it. */
	private Supplier<String> wreckedLine = () -> "";

	// PersistentDataContainer keys stored on the Minecart entity
	private final NamespacedKey pdcCarId;
	private final NamespacedKey pdcFuel;
	private final NamespacedKey pdcFuelMax;
	private final NamespacedKey pdcDurability;
	private final NamespacedKey pdcPlacer;
	private final NamespacedKey pdcExhaustSide;
	private final NamespacedKey pdcDbId;
	private final NamespacedKey pdcFlat;

	public CarService(CarManager carManager, VehicleRegistry vehicleRegistry, JavaPlugin plugin,
	                  IRepository<ParkedCar> parkedCarRepository, FuelService fuelService,
	                  GadgetPhysicsConfig physicsConfig) {
		this.carManager          = carManager;
		this.vehicleRegistry     = vehicleRegistry;
		this.plugin              = plugin;
		this.parkedCarRepository = parkedCarRepository;
		this.fuelService         = fuelService;
		this.physicsConfig       = physicsConfig;

		this.pdcCarId       = new NamespacedKey(plugin, "car_id");
		this.pdcFuel        = new NamespacedKey(plugin, "car_fuel");
		this.pdcFuelMax     = new NamespacedKey(plugin, "car_fuel_max");
		this.pdcDurability  = new NamespacedKey(plugin, "car_durability");
		this.pdcPlacer      = new NamespacedKey(plugin, "car_placer");
		this.pdcExhaustSide = new NamespacedKey(plugin, "car_exhaust_side");
		this.pdcDbId        = new NamespacedKey(plugin, "car_db_id");
		this.pdcFlat        = new NamespacedKey(plugin, "car_flat");

		parkedCarRepository.setDataSupplier(() -> new ArrayList<>(parkedCarRecords.values()));
	}

	// ------------------------------------------------------------------
	// Placement
	// ------------------------------------------------------------------

	/**
	 * Spawns a car entity at the given location without mounting any player. The caller is responsible for consuming
	 * the item from the player's hand.
	 *
	 * @param fuel initial fuel value (read from the item's NBT)
	 * @param maxFuel max fuel capacity (read from the item's NBT; falls back to the car config value)
	 * @param durability initial durability value (read from the item's NBT)
	 * @param paint the car's own paint (read from the item's NBT)
	 * @param tyres the car's tyre state (read from the item's NBT)
	 *
	 * @return {@code true} if the entity was placed successfully
	 */
	public boolean placeCar(Player player, String carId, Location location, int fuel, int maxFuel, int durability,
	                        @Nullable ExhaustSide exhaustSide, CarPaint paint, CarTyres tyres) {
		Car car = carManager.getCar(carId);
		if (car == null) return false;

		VehicleEntity entity = createVehicleEntity(car);

		Location spawnLoc = location.clone();
		spawnLoc.setYaw(player.getLocation().getYaw());
		entity.spawn(spawnLoc);

		UUID entityUUID = entity.getEntityUUID();
		if (entityUUID == null) return false;

		storePdc(entity, carId, fuel, maxFuel, durability, player.getUniqueId());
		storePdcExhaustSide(entity, exhaustSide);

		ParkedVehicle pv = new ParkedVehicle(entity, car, player.getUniqueId(), fuel, maxFuel, durability,
		                                     exhaustSide);
		pv.setPaint(paint);
		if (!tyres.isWhole()) {
			pv.setTyreMultiplier(tyres.multiplier());
			pv.setHiddenParts(tyres.hiddenParts());
			if (tyres.isFlat()) markFlat(entity.getBukkitEntity(), tyres.multiplier());
			log.debug("CAR_EVENT place {} car={} tyres={} hidden={}", player.getName(), carId, tyres.multiplier(),
			          tyres.hidden());
		}
		ParkedCar record = buildRecord(entityUUID, pv, spawnLoc);
		parkedVehicles.put(entityUUID, pv);
		if (record != null) {
			storePdcDbId(entity, record.getDbId());
			parkedCarRecords.put(entityUUID, record);
			parkedCarRepository.save(record);
		}
		return true;
	}

	// ------------------------------------------------------------------
	// Mounting
	// ------------------------------------------------------------------

	/**
	 * Mounts {@code player} into the parked vehicle identified by {@code entityUUID}, moving it from the parked
	 * registry to an active {@link VehicleSession}. The database record is intentionally kept so it can be updated with
	 * the new location when the car is parked again.
	 *
	 * @return {@code true} if the player was successfully mounted
	 */
	public boolean mountCar(Player player, UUID entityUUID) {
		ParkedVehicle parked = parkedVehicles.remove(entityUUID);
		if (parked == null) return false;

		if (vehicleRegistry.isPlayerDriving(player.getUniqueId())) {
			// Put it back — player is already in a vehicle
			parkedVehicles.put(entityUUID, parked);
			return false;
		}

		VehicleEntity entity = parked.getEntity();
		Car           car    = parked.getCar();

		// Entity may have died between reload and this interaction (e.g. minecart physics on
		// non-rail terrain after a server restart). Only re-spawn when the entity is definitively
		// gone (null or isDead=true). Do NOT re-spawn for isValid()=false — the entity still exists
		// physically in that case and despawn()+spawn() would leave two entities in the world.
		Entity bukkitEntity = entity.getBukkitEntity();
		if (bukkitEntity == null || bukkitEntity.isDead()) {
			// A transient car has no record to respawn from: drop it for good (it is already out of parkedVehicles).
			if (transientCars.remove(entityUUID)) return false;
			ParkedCar record = parkedCarRecords.remove(entityUUID);
			if (record == null) {
				parkedVehicles.put(entityUUID, parked);
				return false;
			}
			World spawnWorld = Bukkit.getWorld(record.getWorld());
			if (spawnWorld == null) {
				parkedCarRecords.put(entityUUID, record);
				parkedVehicles.put(entityUUID, parked);
				return false;
			}
			Location respawnLoc = new Location(spawnWorld, record.getX(), record.getY(), record.getZ(), record.getYaw(),
			                                   0f);
			entity.despawn();
			entity.spawn(respawnLoc);
			storePdc(entity, record.getCarId(), record.getFuel(), parked.getMaxFuel(), record.getDurability(),
			         record.getPlacerUUID());
			storePdcDbId(entity, record.getDbId());
			if (record.getTyreMultiplier() < 1.0) {
				markFlat(entity.getBukkitEntity(), record.getTyreMultiplier());
			}

			UUID newEntityUUID = entity.getEntityUUID();
			if (newEntityUUID == null || !entity.isAlive()) {
				parkedCarRecords.put(entityUUID, record);
				parkedVehicles.put(entityUUID, parked);
				return false;
			}
			parkedCarRecords.put(newEntityUUID, record);
		}

		int maxFuel = parked.getMaxFuel();

		VehicleSession session = new VehicleSession(entity, car, player, parked.getPlacerUUID(),
		                                            parked.getDurability(), parked.getFuel(), maxFuel,
		                                            parked.getExhaustSide());
		session.setPaint(parked.getPaint());
		applyStoredTyres(session, parked);
		VehicleMovementTask task = new VehicleMovementTask(session, this, physicsConfig);
		seedHeading(task, parked);
		session.setTask(task);

		// Register before mounting so CarDismountListener can find the session if Minecraft
		// physics immediately eject the player (e.g. no-rail minecart after server restart).
		vehicleRegistry.register(session);

		entity.mount(player);
		drivenChange.accept(entity.getEntityUUID());

		Channel channel = PlayerInputInterceptor.getChannel(player);
		if (channel != null) {
			channel.pipeline()
			       .addBefore("packet_handler", VehicleInputInterceptor.HANDLER_NAME,
			                  new VehicleInputInterceptor(session));
		}

		task.runTaskTimer(plugin, 1L, 1L);
		return true;
	}

	// ------------------------------------------------------------------
	// Park (dismount without returning item)
	// ------------------------------------------------------------------

	/**
	 * Ends an active driving session and leaves the vehicle entity in the world as a parked car. The current fuel and
	 * durability are preserved. The car item is NOT returned to the player. Call this when a player voluntarily
	 * dismounts; use {@link #destroyCar} only when the car should be fully removed.
	 */
	public void parkCar(UUID entityUUID) {
		VehicleSession session = vehicleRegistry.getByEntity(entityUUID);
		if (session == null) return;

		session.removeDisplays();
		removeInputHandler(session.getDriver());

		float driveYaw = driveYaw(session);
		stopTask(session);

		int  durability  = session.getCurrentDurability();
		int  currentFuel = session.getCurrentFuel();
		UUID placerUUID  = session.getPlacerUUID();

		int maxFuel = session.getMaxFuel();

		storePdc(session.getEntity(), session.getCar().getCarId(), currentFuel, maxFuel, durability, placerUUID);
		storePdcExhaustSide(session.getEntity(), session.getExhaustSide());
		syncFlatPdc(session);

		ParkedVehicle pv = new ParkedVehicle(session.getEntity(), session.getCar(), placerUUID, currentFuel, maxFuel,
		                                     durability, session.getExhaustSide());
		// what a car with no record (a transient car) is drawn and re-seated from; in memory only
		pv.setPaint(session.getPaint());
		pv.setTyreMultiplier(tyreMultiplierOf(session));
		pv.setHiddenParts(hiddenPartsOf(session));
		pv.setYaw(savedYaw(session.getCar(), driveYaw, Float.NaN));
		parkedVehicles.put(entityUUID, pv);
		vehicleRegistry.unregister(entityUUID);
		drivenChange.accept(entityUUID);

		// Build updated record. Prefer the per-tick lastKnownLocation; fall back to live entity location.
		Entity   entity  = session.getEntity().getBukkitEntity();
		Location loc     = null;
		Location tracked = session.getLastKnownLocation();
		if (tracked != null && tracked.getWorld() != null) {
			loc = tracked;
		} else if (entity != null && entity.getLocation().getWorld() != null) {
			loc = entity.getLocation();
		}
		// A transient car has no database record: it stays parked in memory and nothing is saved.
		if (loc != null && !transientCars.contains(entityUUID)) {
			ParkedCar existing = parkedCarRecords.get(entityUUID);
			String    dbId     = existing != null ? existing.getDbId() : UUID.randomUUID().toString();
			ParkedCar record = new ParkedCar(dbId, session.getCar().getCarId(), loc.getWorld().getName(), loc.getX(),
			                                 loc.getY(), loc.getZ(), savedYaw(session.getCar(), driveYaw, loc.getYaw()),
			                                 currentFuel, maxFuel, durability, placerUUID, session.getExhaustSide());
			record.setTyreMultiplier(tyreMultiplierOf(session));
			record.setHiddenParts(hiddenPartsOf(session));
			record.setPaint(session.getPaint());
			parkedCarRecords.put(entityUUID, record);
			parkedCarRepository.save(record);
		}

		// Clear any leftover passenger. Critical for the disconnect path: when checkGuards parks the car because the
		// driver went offline, the player is still mounted in saved entity data — without this eject they'd auto-mount
		// the parked minecart on rejoin, then walk off and push it, leaving a duplicate when reloadParkedVehicles
		// spawns a fresh car at the persisted location. A no-op when the player already dismounted normally.
		if (entity != null && !entity.isDead()) {
			entity.eject();
		}
	}

	/**
	 * Preserves the database record for a driven vehicle whose underlying entity has been force-removed (e.g. another
	 * plugin killed the minecart, it fell into the void, or Minecraft itself despawned it while the player was
	 * mounted). Unlike {@link #parkCar}, this does not re-insert a {@link ParkedVehicle} — the live entity is already
	 * gone — it only updates the persisted record so {@link #reloadParkedVehicles} can respawn the car at the last
	 * known location on the next enable.
	 *
	 * @param entityUUID UUID of the entity whose session should be force-parked
	 * @param fallbackLoc location to use if the entity's own location is no longer available (typically the driver's
	 * 		current location); may be {@code null}, in which case the existing DB record location is kept
	 */
	public void forcePark(UUID entityUUID, @Nullable Location fallbackLoc) {
		VehicleSession session = vehicleRegistry.getByEntity(entityUUID);
		if (session == null) return;

		session.removeDisplays();
		removeInputHandler(session.getDriver());

		float driveYaw = driveYaw(session);
		stopTask(session);

		int  durability  = session.getCurrentDurability();
		int  currentFuel = session.getCurrentFuel();
		UUID placerUUID  = session.getPlacerUUID();
		int  maxFuel     = session.getMaxFuel();

		vehicleRegistry.unregister(entityUUID);
		drivenChange.accept(entityUUID);

		// A transient car has no record to preserve: remove it through the held entity reference (even when its chunk
		// is unloaded) and forget the mark.
		if (transientCars.remove(entityUUID)) {
			session.getEntity().despawn();
			return;
		}

		Location resolved = null;
		Location tracked  = session.getLastKnownLocation();
		if (tracked != null && tracked.getWorld() != null) {
			resolved = tracked;
		} else {
			Entity bukkitEntity = session.getEntity().getBukkitEntity();
			if (bukkitEntity != null && bukkitEntity.isValid() && bukkitEntity.getLocation().getWorld() != null) {
				resolved = bukkitEntity.getLocation();
			} else if (fallbackLoc != null && fallbackLoc.getWorld() != null) {
				resolved = fallbackLoc;
			}
		}

		ParkedCar existing = parkedCarRecords.get(entityUUID);
		String    dbId     = existing != null ? existing.getDbId() : UUID.randomUUID().toString();

		String world;
		double x, y, z;
		float  yaw;
		if (resolved != null) {
			world = resolved.getWorld().getName();
			x     = resolved.getX();
			y     = resolved.getY();
			z     = resolved.getZ();
			yaw   = resolved.getYaw();
		} else if (existing != null) {
			world = existing.getWorld();
			x     = existing.getX();
			y     = existing.getY();
			z     = existing.getZ();
			yaw   = existing.getYaw();
		} else {
			return;
		}

		ParkedCar record = new ParkedCar(dbId, session.getCar().getCarId(), world, x, y, z,
		                                 savedYaw(session.getCar(), driveYaw, yaw), currentFuel, maxFuel, durability,
		                                 placerUUID, session.getExhaustSide());
		record.setTyreMultiplier(tyreMultiplierOf(session));
		record.setHiddenParts(hiddenPartsOf(session));
		record.setPaint(session.getPaint());
		syncFlatPdc(session);
		parkedCarRecords.put(entityUUID, record);
		parkedCarRepository.save(record);

		// Remove any orphaned remnant of the original entity. If !isAlive triggered because the chunk unloaded
		// (entity invalid, not dead), the minecart still exists in world data and would re-appear when the chunk
		// reloads — duplicating the freshly spawned car on next reloadParkedVehicles().
		session.getEntity().despawn();
	}

	// ------------------------------------------------------------------
	// Pickup
	// ------------------------------------------------------------------

	/**
	 * Removes a parked vehicle from the world and returns the car item (with saved fuel, durability, paint and tyres) to
	 * {@code player}'s inventory. A flat tyre stays flat and a damaged one damaged:
	 * only {@link #fitTyres} mends them.
	 */
	public void pickupCar(Player player, UUID entityUUID) {
		if (transientCars.contains(entityUUID)) return;
		ParkedVehicle parked = parkedVehicles.remove(entityUUID);
		if (parked == null) return;

		CarTyres tyres = tyresOf(entityUUID, parked);
		drivenChange.accept(entityUUID);
		parked.getEntity().despawn();

		ParkedCar record = parkedCarRecords.remove(entityUUID);
		if (record != null) {
			parkedCarRepository.delete(record);
		}

		if (!tyres.isWhole()) {
			log.debug("CAR_EVENT pickup {} car={} tyres={} hidden={}", player.getName(), parked.getCar().getCarId(),
			          tyres.multiplier(), tyres.hidden());
		}
		ItemStack   item    = parked.getCar().buildItem(player, parked.getPaint(), tyres);
		ItemBuilder builder = new ItemBuilder(item);
		builder.addTag(CarKey.CAR_DURABILITY.getKey(), parked.getDurability());
		builder.addTag(FuelKey.FUEL_CURRENT.getKey(), parked.getFuel());
		builder.addTag(FuelKey.FUEL_MAX.getKey(), parked.getMaxFuel());
		builder.addTag(CarKey.CAR_OWNER.getKey(), player.getUniqueId().toString());
		if (parked.getExhaustSide() != null) {
			builder.addTag(CarKey.CAR_EXHAUST_SIDE.getKey(), parked.getExhaustSide().name());
		}
		giveOrDrop(player, builder.build());
	}

	// ------------------------------------------------------------------
	// Destroy (active sessions + parked)
	// ------------------------------------------------------------------

	/**
	 * Destroys an active car vehicle and optionally returns the car item to the driver. Also handles parked vehicles
	 * (no item is returned for those — use {@link #pickupCar} instead). A player whose car has no durability left is told
	 * that it is wrecked.
	 */
	public void destroyCar(UUID entityUUID, boolean returnItem) {
		// --- active session ---
		VehicleSession session = vehicleRegistry.getByEntity(entityUUID);
		if (session != null) {
			session.removeDisplays();
			removeInputHandler(session.getDriver());

			VehicleMovementTask task = session.getTask();
			if (task == null) return;

			stopTask(session);

			// Unregister before despawn so CarDismountListener finds no session when
			// the entity eject fires, allowing the player to dismount naturally.
			vehicleRegistry.unregister(entityUUID);
			drivenChange.accept(entityUUID);

			session.getEntity().despawn();
			transientCars.remove(entityUUID);

			Player driver = session.getDriver();
			if (session.isDestroyed() && driver != null) {
				log.debug("CAR_EVENT wrecked {} car={}", driver.getName(), session.getCar().getCarId());
				String line = wreckedLine.get();
				if (driver.isOnline() && !line.isBlank()) driver.sendMessage(line);
			}
			if (returnItem && driver != null && driver.isOnline() && !session.isDestroyed()) {
				giveOrDrop(driver, session.buildReturnItem());
			}

			ParkedCar record = parkedCarRecords.remove(entityUUID);
			if (record != null) {
				parkedCarRepository.delete(record);
			}
			return;
		}

		// --- parked vehicle ---
		ParkedVehicle parked = parkedVehicles.remove(entityUUID);
		if (parked != null) {
			drivenChange.accept(entityUUID);
			parked.getEntity().despawn();
			transientCars.remove(entityUUID);
			ParkedCar record = parkedCarRecords.remove(entityUUID);
			if (record != null) {
				parkedCarRepository.delete(record);
			}
		}
	}

	/**
	 * Destroys all active and parked vehicles. Called on plugin disable to ensure clean shutdown. Active sessions are
	 * converted to parked entries so their location and stats are persisted and the Minecart re-appears on the next
	 * server start.
	 */
	public void destroyAll() {
		// Snapshot the active sessions so the two passes below iterate the same set regardless of
		// incidental mutation (e.g. a checkGuards tick mid-shutdown).
		Collection<VehicleSession> activeSessions = new ArrayList<>(vehicleRegistry.getAllSessions());

		// Pass 1 — dismount every driver and cancel their movement task. This must complete for ALL
		// sessions before we start persisting records, otherwise a still-mounted driver in a later
		// session leaks a RootVehicle NBT tag to their .dat (Minecraft serializes the mounted minecart
		// into the player entity when saveAll fires later in the shutdown sequence), and the rogue
		// minecart that NBT restores on rejoin duplicates the car reloadParkedVehicles spawns from the
		// DB record.
		for (VehicleSession session : activeSessions) {
			session.removeDisplays();
			removeInputHandler(session.getDriver());

			stopTask(session);

			Entity live = session.getEntity().getBukkitEntity();
			if (live != null && !live.isDead()) {
				live.eject();
			}
		}

		// Pass 2 — now that every driver is unmounted, convert each session into a parked entry and
		// build/update its DB record.
		for (VehicleSession session : activeSessions) {
			UUID entityUUID = session.getEntity().getEntityUUID();
			if (entityUUID == null) continue;

			// A transient car is never persisted: remove it and move on.
			if (transientCars.contains(entityUUID)) {
				session.getEntity().despawn();
				continue;
			}

			int  durability  = session.getCurrentDurability();
			int  currentFuel = session.getCurrentFuel();
			UUID placerUUID  = session.getPlacerUUID();

			ParkedVehicle pv = new ParkedVehicle(session.getEntity(), session.getCar(), placerUUID, currentFuel,
			                                     session.getMaxFuel(), durability, session.getExhaustSide());
			parkedVehicles.put(entityUUID, pv);
			syncFlatPdc(session);

			Location loc     = null;
			Location tracked = session.getLastKnownLocation();
			if (tracked != null && tracked.getWorld() != null) {
				loc = tracked;
			} else {
				Entity entity = session.getEntity().getBukkitEntity();
				if (entity != null && entity.getLocation().getWorld() != null) {
					loc = entity.getLocation();
				}
			}
			if (loc != null) {
				ParkedCar existing = parkedCarRecords.get(entityUUID);
				String    dbId     = existing != null ? existing.getDbId() : UUID.randomUUID().toString();
				// the task was cancelled in pass 1; a cancelled task still holds its last drive yaw
				ParkedCar record = new ParkedCar(dbId, session.getCar().getCarId(), loc.getWorld().getName(),
				                                 loc.getX(), loc.getY(), loc.getZ(),
				                                 savedYaw(session.getCar(), driveYaw(session), loc.getYaw()),
				                                 currentFuel, session.getMaxFuel(), durability, placerUUID,
				                                 session.getExhaustSide());
				record.setTyreMultiplier(tyreMultiplierOf(session));
				record.setHiddenParts(hiddenPartsOf(session));
				record.setPaint(session.getPaint());
				parkedCarRecords.put(entityUUID, record);
				// Persist the driven-location record immediately. Relying on PeriodicalUpdates.forceUpdate() is
				// unreliable here: whichever order the bean shutdown visits us in, parkedCarRecords.clear() below
				// wipes the map, so a post-destroyAll forceUpdate would see no records, and a pre-destroyAll one
				// would miss the just-converted session records. Saving inline mirrors how parkCar persists.
				parkedCarRepository.save(record);
			}
		}
		vehicleRegistry.clear();

		// Persist every already-parked record synchronously (plugin.isEnabled() is false in onShutdown, so
		// AbstractRepository.save runs inline) before despawning/clearing. A park queued just before shutdown by
		// CarQuitListener is still async while the plugin was enabled and can be cancelled by
		// Server.getScheduler().cancelTasks right after disablePlugin returns; this closes that race (gi=53).
		for (ParkedCar record : parkedCarRecords.values()) {
			parkedCarRepository.save(record);
		}

		for (ParkedVehicle parked : parkedVehicles.values()) {
			parked.getEntity().despawn();
		}
		parkedVehicles.clear();
		parkedCarRecords.clear();
		transientCars.clear();
	}

	// ------------------------------------------------------------------
	// Config reload
	// ------------------------------------------------------------------

	/**
	 * Refreshes the {@link Car} definition references held by all in-memory parked vehicles and active sessions. Must
	 * be called after {@link CarManager} has been reloaded from config (e.g. on {@code /glw reload}) so that existing
	 * in-world cars immediately pick up the updated configuration.
	 */
	public void refreshCarDefinitions() {
		for (UUID entityUUID : new ArrayList<>(parkedVehicles.keySet())) {
			ParkedVehicle old = parkedVehicles.get(entityUUID);
			if (old == null) continue;

			Car freshCar = carManager.getCar(old.getCar().getCarId());
			if (freshCar == null) continue;

			ParkedVehicle parkedVehicle = new ParkedVehicle(old.getEntity(), freshCar, old.getPlacerUUID(),
			                                                old.getFuel(), old.getMaxFuel(), old.getDurability(),
			                                                old.getExhaustSide());
			parkedVehicle.keepStateOf(old);
			parkedVehicles.put(entityUUID, parkedVehicle);
		}

		for (VehicleSession session : vehicleRegistry.getAllSessions()) {
			Car freshCar = carManager.getCar(session.getCar().getCarId());
			if (freshCar != null) session.setCar(freshCar);
		}
	}

	// ------------------------------------------------------------------
	// Reload persistence
	// ------------------------------------------------------------------

	/**
	 * Loads parked vehicle data from the database and re-spawns each car entity. Call this once on plugin enable after
	 * {@link CarManager} is ready.
	 *
	 * <p>Minecart entities are normally despawned on shutdown, but they can survive if the server
	 * crashed or entity chunk-saves raced ahead of the plugin's cleanup. This method first scans loaded worlds for any
	 * leftover car-tagged minecarts keyed by their {@code car_db_id} PDC value, reclaims those instead of spawning a
	 * duplicate, and removes any orphans that no longer have a matching database record.
	 */
	public void reloadParkedVehicles() {
		Collection<ParkedCar> records = parkedCarRepository.loadAll();

		for (ParkedCar record : records) {
			Car car = carManager.getCar(record.getCarId());
			if (car == null) continue;

			World world = Bukkit.getWorld(record.getWorld());
			if (world == null) continue;

			Location spawnLoc = new Location(world, record.getX(), record.getY(), record.getZ(), record.getYaw(), 0f);

			// Force-load the chunk so any entity that survived from a previous session
			// (crash or chunk-save race) is present before we check for it.
			spawnLoc.getChunk().load();

			Minecart survivor = findSurvivor(spawnLoc.getChunk(), record.getDbId());

			// Use the persisted max fuel from the DB record; fall back to config if not set (0 = legacy row).
			int maxFuel = record.getMaxFuel() > 0 ? record.getMaxFuel() : car.getMaxFuel();

			VehicleEntity entity;
			if (survivor != null) {
				// Reclaim the surviving entity — do not spawn a duplicate. It keeps its own yaw otherwise, which for a
				// car with a model is not the row's heading the model is drawn with.
				entity = new MinecartVehicle(car, survivor);
				entity.setFacing(record.getYaw());
			} else {
				entity = createVehicleEntity(car);
				entity.spawn(spawnLoc);
			}

			UUID entityUUID = entity.getEntityUUID();
			if (entityUUID == null) continue;

			storePdc(entity, record.getCarId(), record.getFuel(), maxFuel, record.getDurability(),
			         record.getPlacerUUID());
			storePdcDbId(entity, record.getDbId());
			if (record.getTyreMultiplier() < 1.0) {
				markFlat(entity.getBukkitEntity(), record.getTyreMultiplier());
			} else {
				// a survivor saved before its new tyres
				clearFlat(entity.getBukkitEntity());
			}

			ParkedVehicle parkedVehicle = new ParkedVehicle(entity, car, record.getPlacerUUID(), record.getFuel(),
			                                                maxFuel, record.getDurability(), record.getExhaustSide());
			parkedVehicle.setPaint(record.getPaint());
			parkedVehicles.put(entityUUID, parkedVehicle);
			parkedCarRecords.put(entityUUID, record);
		}
	}

	/**
	 * Adds fuel to a parked (undriven) vehicle, capped at the fuel definition's max capacity. Updates both the
	 * in-memory record and the entity PDC. Does nothing if fuel is not enabled for this car or the tank is full.
	 *
	 * @param entityUUID UUID of the parked car entity
	 * @param amount fuel ticks to add
	 */
	public boolean refuelParkedCar(UUID entityUUID, int amount) {
		ParkedVehicle parked = parkedVehicles.get(entityUUID);
		if (parked == null || amount <= 0) return false;

		Car car = parked.getCar();
		if (!car.isFuelEnabled() || car.getFuelKey() == null) return false;

		int toAdd = Math.max(0, Math.min(amount, parked.getMaxFuel() - parked.getFuel()));
		if (toAdd == 0) return false;

		parked.addFuel(toAdd);
		storePdc(parked.getEntity(), car.getCarId(), parked.getFuel(), parked.getMaxFuel(), parked.getDurability(),
		         parked.getPlacerUUID());

		ParkedCar record = parkedCarRecords.get(entityUUID);
		if (record != null) {
			record.setFuel(parked.getFuel());
			parkedCarRepository.save(record);
		}

		return true;
	}

	// ------------------------------------------------------------------
	// Damage
	// ------------------------------------------------------------------

	/**
	 * Applies damage to a parked vehicle and persists the updated durability. Destroys the vehicle without returning an
	 * item if durability reaches zero.
	 */
	public void damageParkedCar(UUID entityUUID, int amount) {
		ParkedVehicle parked = parkedVehicles.get(entityUUID);
		if (parked == null) return;

		parked.damage(amount);

		if (parked.isDestroyed()) {
			destroyCar(entityUUID, false);
		} else {
			ParkedCar record = parkedCarRecords.get(entityUUID);
			if (record != null) {
				record.setDurability(parked.getDurability());
				parkedCarRepository.save(record);
			}
		}
	}

	// ------------------------------------------------------------------
	// Repair
	// ------------------------------------------------------------------

	/**
	 * The durability points a parked car lacks to its type's maximum; 0 = none, or not a parked car.
	 *
	 * @since 0.24.0
	 */
	public int missingDurability(UUID entityUUID) {
		ParkedVehicle parked = parkedVehicles.get(entityUUID);
		return parked == null ? 0 : Math.max(0, parked.getCar().getMaxDurability() - parked.getDurability());
	}

	/**
	 * Gives a parked car its type's maximum durability and saves its row. Its tyres stay as they are.
	 *
	 * @return {@code false} = nothing to repair, or not a parked car
	 *
	 * @since 0.24.0
	 */
	public boolean repair(UUID entityUUID) {
		int missing = missingDurability(entityUUID);
		if (missing == 0) return false;

		ParkedVehicle parked = parkedVehicles.get(entityUUID);
		Car           car    = parked.getCar();
		parked.setDurability(car.getMaxDurability());
		storePdc(parked.getEntity(), car.getCarId(), parked.getFuel(), parked.getMaxFuel(), parked.getDurability(),
		         parked.getPlacerUUID());

		ParkedCar record = parkedCarRecords.get(entityUUID);
		if (record != null) {
			record.setDurability(parked.getDurability());
			parkedCarRepository.save(record);
		}
		log.debug("CAR_EVENT repair {} car={} points={} durability={}", entityUUID, car.getCarId(), missing,
		          parked.getDurability());
		return true;
	}

	/**
	 * The tyres a garage has to replace on a parked car: the shot ones and the damaged ones, or every tyre of its drawn model
	 * when a spike strip took them (four for a car with no drawn model). 0 = whole tyres, or not a parked car.
	 *
	 * @since 0.24.0
	 */
	public int missingTyres(UUID entityUUID) {
		ParkedVehicle parked = parkedVehicles.get(entityUUID);
		if (parked == null) return 0;
		CarTyres tyres = tyresOf(entityUUID, parked);
		Set<String> drawn   = drawnTyres.apply(entityUUID);
		int         damaged = (int) tyres.hiddenParts().stream().filter(CarTyres::isDamage).count();
		int         shot    = (int) tyres.hiddenParts().stream().filter(part -> !CarTyres.isDamage(part))
		                                 .filter(drawn.isEmpty() ? CarTyres::isTyre : drawn::contains).count();
		if (tyres.isFlat() && shot == 0) return drawn.isEmpty() ? PLAIN_TYRES : drawn.size();
		// an entry of a tyre the model no longer has counts too: a sell sign refuses the car for it
		return drawn.isEmpty() ? shot + damaged : Math.min(shot + damaged, drawn.size());
	}

	/**
	 * Fits new tyres to a parked car and saves its row: full speed, no flat flag, no damaged tyre, and its hidden tyre parts
	 * are shown again at the model's next pass. Nothing else makes a flat or damaged tyre whole.
	 *
	 * @return {@code false} = no tyre to replace, or not a parked car
	 *
	 * @since 0.24.0
	 */
	public boolean fitTyres(UUID entityUUID) {
		int missing = missingTyres(entityUUID);
		if (missing == 0) return false;

		ParkedVehicle parked = parkedVehicles.get(entityUUID);
		parked.setTyreMultiplier(1.0);
		parked.getHiddenParts().removeIf(CarTyres::isTyre);
		clearFlat(parked.getEntity().getBukkitEntity());

		ParkedCar record = parkedCarRecords.get(entityUUID);
		if (record != null) {
			record.setTyreMultiplier(1.0);
			record.getHiddenParts().removeIf(CarTyres::isTyre);
			parkedCarRepository.save(record);
		}
		log.debug("CAR_EVENT tyres {} car={} fitted={}", entityUUID, parked.getCar().getCarId(), missing);
		return true;
	}

	/** The tyre state of a parked car: its record's, or its own when it has none (a transient car). */
	private CarTyres tyresOf(UUID entityUUID, ParkedVehicle parked) {
		ParkedCar record = parkedCarRecords.get(entityUUID);
		return record != null ? CarTyres.of(record.getTyreMultiplier(), record.getHiddenParts())
		                      : CarTyres.of(parked.getTyreMultiplier(), parked.getHiddenParts());
	}

	/**
	 * Writes the flat-tyre multiplier (PDC {@code car_flat}) onto a car entity.
	 */
	public void markFlat(@Nullable Entity entity, double multiplier) {
		if (entity == null) return;
		entity.getPersistentDataContainer().set(pdcFlat, PersistentDataType.DOUBLE, multiplier);

		UUID uuid = entity.getUniqueId();
		ParkedCar record = uuid == null ? null : parkedCarRecords.get(uuid);
		if (record != null) {
			record.setTyreMultiplier(multiplier);
			// as damageParkedCar does: a crash before the next save would lose the tyre and its hidden parts
			parkedCarRepository.save(record);
		}
		ParkedVehicle parked = uuid == null ? null : parkedVehicles.get(uuid);
		if (parked != null) {
			parked.setTyreMultiplier(multiplier);
		}
	}

	private void clearFlat(@Nullable Entity entity) {
		if (entity == null) return;
		entity.getPersistentDataContainer().remove(pdcFlat);
	}

	private double tyreMultiplierOf(VehicleSession session) {
		return session.isFlat() ? session.getSpeedMultiplier() : 1.0;
	}

	/** The hidden parts a session hands to its record: once the car is no longer flat, only its damaged tyres. */
	private Collection<String> hiddenPartsOf(VehicleSession session) {
		return CarTyres.of(tyreMultiplierOf(session), session.getHiddenParts()).hiddenParts();
	}

	/** The movement task's yaw, NaN without a task. */
	private static float driveYaw(VehicleSession session) {
		VehicleMovementTask task = session.getTask();
		return task == null ? Float.NaN : task.getCurrentYaw();
	}

	/**
	 * The yaw a record saves: a car with a model keeps its drive yaw (the minecart's own yaw is not its heading after a
	 * drive), a plain car, or one this server cannot draw, the cart's yaw, as before.
	 */
	private float savedYaw(Car car, float driveYaw, float cartYaw) {
		return drawable.test(car) && !Float.isNaN(driveYaw) ? driveYaw : cartYaw;
	}

	/**
	 * Gives a parked or driven car that paint of its own and saves its row; {@link CarModels#repaint} also draws it.
	 *
	 * @since 0.24.0
	 */
	public void setPaint(UUID entityUUID, CarPaint paint) {
		VehicleSession session = vehicleRegistry.getByEntity(entityUUID);
		if (session != null) session.setPaint(paint);
		ParkedVehicle parked = parkedVehicles.get(entityUUID);
		if (parked != null) parked.setPaint(paint);
		ParkedCar record = parkedCarRecords.get(entityUUID);
		if (record != null) {
			record.setPaint(paint);
			parkedCarRepository.save(record);
		}
	}

	/** The chat line a driver gets when his car is destroyed under him; blank = none. */
	public void setWreckedLine(Supplier<String> wreckedLine) {
		this.wreckedLine = wreckedLine;
	}

	/** Set by {@code CarModels}: whether this server draws a car's model. */
	public void setDrawable(Predicate<Car> drawable) {
		this.drawable = drawable;
	}

	/**
	 * Mirrors the session's flat state onto the entity PDC: flat writes {@code car_flat}, healthy removes a stale one.
	 */
	private void syncFlatPdc(VehicleSession session) {
		Entity entity = session.getEntity().getBukkitEntity();
		if (session.isFlat()) {
			markFlat(entity, session.getSpeedMultiplier());
		} else {
			clearFlat(entity);
		}
	}

	/**
	 * Re-applies the flat-tyre multiplier stored on the session's entity PDC (no flag = not flat) and the parts of its record.
	 */
	public void applyStoredTyres(VehicleSession session) {
		applyStoredTyres(session, null);
	}

	/** As {@link #applyStoredTyres(VehicleSession)}; a car with no record takes its hidden parts from {@code parked}. */
	private void applyStoredTyres(VehicleSession session, @Nullable ParkedVehicle parked) {
		Entity entity = session.getEntity().getBukkitEntity();
		if (entity == null) return;
		UUID      entityUUID = session.getEntity().getEntityUUID();
		ParkedCar record     = entityUUID == null ? null : parkedCarRecords.get(entityUUID);
		if (record != null) session.setHiddenParts(record.getHiddenParts());
		else if (parked != null) session.setHiddenParts(parked.getHiddenParts());

		Double stored = entity.getPersistentDataContainer().get(pdcFlat, PersistentDataType.DOUBLE);
		if (stored == null || stored < 0.0) {
			// a car that is not flat may still have damaged tyres
			session.setHiddenParts(hiddenPartsOf(session));
			return;
		}
		session.setSpeedMultiplier(stored);
		session.setFlat(true);
		log.info("CAR flat restored {} mult={}", session.getBody().getName(), stored);
	}

	/**
	 * A car this server draws starts its task at the yaw its model already shows (the last drawn yaw, then the record's,
	 * then the parked car's own, then the cart's), so entering does not turn the body and getting out without driving
	 * saves the same yaw. A car without a model starts at the seat's look yaw, as before.
	 */
	private void seedHeading(VehicleMovementTask task, ParkedVehicle parked) {
		if (!drawable.test(parked.getCar())) return;
		UUID   id   = parked.getEntity().getEntityUUID();
		Entity cart = parked.getEntity().getBukkitEntity();
		Float  yaw  = id == null ? null : drawnYaw.apply(id);
		if (yaw == null) {
			ParkedCar record = id == null ? null : parkedCarRecords.get(id);
			if (record != null) yaw = record.getYaw();
			else if (!Float.isNaN(parked.getYaw())) yaw = parked.getYaw();
			else if (cart != null) yaw = cart.getLocation().getYaw();
		}
		if (yaw != null) task.seedYaw(yaw);
	}

	/** Set by {@code CarModels}: the yaw it last drew a car's model with, null for none. */
	public void setDrawnYaw(Function<UUID, Float> drawnYaw) {
		this.drawnYaw = drawnYaw;
	}

	/**
	 * Set by {@code CarModels}: called once the car's driver is seated, and after a car was parked, taken away or
	 * destroyed but before its cart is emptied or removed, so a model that rides the cart gets off first.
	 */
	public void setDrivenChange(Consumer<UUID> drivenChange) {
		this.drivenChange = drivenChange;
	}

	/** Set by {@code CarModels}: the cart of the car whose model has this entity, null for none. */
	public void setModelCar(Function<Entity, Entity> modelCar) {
		this.modelCar = modelCar;
	}

	/**
	 * The one answer to "which car was clicked or hit": the entity itself when it is a parked or driven cart, the cart when
	 * it is a click box over a car's model, else null.
	 *
	 * @since 0.24.0
	 */
	@Nullable
	public Entity carOf(Entity entity) {
		UUID id = entity.getUniqueId();
		return isParkedVehicle(id) || vehicleRegistry.getByEntity(id) != null ? entity : modelCar.apply(entity);
	}

	/** The tyre groups of the drawn model of a car, empty for none. */
	public Set<String> drawnTyres(UUID cart) {
		return drawnTyres.apply(cart);
	}

	/** Set by {@code CarModels}: the tyre groups of the model it drew for a car, empty for none. */
	public void setDrawnTyres(Function<UUID, Set<String>> drawnTyres) {
		this.drawnTyres = drawnTyres;
	}

	/**
	 * Returns {@code true} if the entity UUID belongs to a parked (undriven) vehicle.
	 */
	public boolean isParkedVehicle(UUID entityUUID) {
		return parkedVehicles.containsKey(entityUUID);
	}

	// ------------------------------------------------------------------
	// Queries
	// ------------------------------------------------------------------

	/**
	 * Returns the parked vehicle for the given entity UUID, or {@code null}.
	 */
	@Nullable
	public ParkedVehicle getParkedVehicle(UUID entityUUID) {
		return parkedVehicles.get(entityUUID);
	}

	/**
	 * Gets the active session for a given player, or {@code null} if the player is not driving.
	 */
	@Nullable
	public VehicleSession getSession(Player player) {
		return vehicleRegistry.getByPlayer(player.getUniqueId());
	}

	/**
	 * TDD stub (lane gadget-npc-drive): the active session of a car entity, or null.
	 */
	@Nullable
	public VehicleSession sessionOf(UUID entityUUID) {
		return vehicleRegistry.getByEntity(entityUUID);
	}

	/**
	 * Spawns a parked, never-saved car at {@code at} and returns its entity UUID. Full tank and durability, no database
	 * identity, no record: it lives only as long as the entity does.
	 *
	 * @return the entity UUID, or {@code null} if the car id is unknown or {@code at} has no world
	 */
	@Nullable
	public UUID placeTransient(String carId, Location at, UUID owner) {
		Car car = carManager.getCar(carId);
		if (car == null || at.getWorld() == null) return null;

		VehicleEntity entity = createVehicleEntity(car);
		entity.spawn(at.clone());

		Entity bukkitEntity = entity.getBukkitEntity();
		UUID   entityUUID   = entity.getEntityUUID();
		if (bukkitEntity == null || entityUUID == null) return null;

		bukkitEntity.setPersistent(false);
		storePdc(entity, carId, car.getMaxFuel(), car.getMaxFuel(), car.getMaxDurability(), owner);
		parkedVehicles.put(entityUUID, new ParkedVehicle(entity, car, owner, car.getMaxFuel(), car.getMaxFuel(),
		                                                 car.getMaxDurability(), null));
		transientCars.add(entityUUID);
		return entityUUID;
	}

	/**
	 * Returns {@code true} for a car placed through {@link #placeTransient}.
	 */
	public boolean isTransient(UUID entityUUID) {
		return transientCars.contains(entityUUID);
	}

	/**
	 * Seats an NPC body in a parked car and starts the same movement task a player gets. No database respawn and no
	 * Netty input interceptor. A body that did not end up seated rolls the mount back and the car stays parked.
	 *
	 * @return {@code true} if the body is seated and the task runs
	 */
	public boolean mountNpc(LivingEntity body, UUID entityUUID) {
		ParkedVehicle parked = parkedVehicles.remove(entityUUID);
		if (parked == null) return false;

		if (vehicleRegistry.isPlayerDriving(body.getUniqueId())) {
			parkedVehicles.put(entityUUID, parked);
			return false;
		}

		VehicleEntity entity       = parked.getEntity();
		Entity        bukkitEntity = entity.getBukkitEntity();
		if (bukkitEntity == null || bukkitEntity.isDead()) {
			// A dead transient car is gone for good; a dead persistent one stays parked for the player respawn path.
			if (!transientCars.remove(entityUUID)) parkedVehicles.put(entityUUID, parked);
			return false;
		}

		VehicleSession session = VehicleSession.npcDriven(entity, parked.getCar(), body, parked.getPlacerUUID(),
		                                                  parked.getDurability(), parked.getFuel(), parked.getMaxFuel(),
		                                                  parked.getExhaustSide());
		session.setPaint(parked.getPaint());
		applyStoredTyres(session, parked);
		VehicleMovementTask task = new VehicleMovementTask(session, this, physicsConfig);
		seedHeading(task, parked);
		session.setTask(task);

		// Register before mounting so the enter/dismount listeners can find the session.
		vehicleRegistry.register(session);
		entity.mount(body);

		if (body.getVehicle() != bukkitEntity) {
			vehicleRegistry.unregister(entityUUID);
			session.removeDisplays();
			parkedVehicles.put(entityUUID, parked);
			return false;
		}
		drivenChange.accept(entityUUID);

		task.runTaskTimer(plugin, 1L, 1L);
		return true;
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		if (!firstLoad) refreshCarDefinitions();
	}

	// ------------------------------------------------------------------
	// Internal helpers
	// ------------------------------------------------------------------

	@Override
	public void onShutdown() {
		destroyAll();
	}

	/**
	 * Scans a single chunk for a {@link Minecart} whose {@code car_db_id} PDC value matches {@code dbId}. Returns
	 * {@code null} if none is found or the entity is dead.
	 */
	@Nullable
	private Minecart findSurvivor(org.bukkit.Chunk chunk, String dbId) {
		for (Entity e : chunk.getEntities()) {
			if (!(e instanceof Minecart mc) || mc.isDead()) continue;
			String stored = mc.getPersistentDataContainer().get(pdcDbId, PersistentDataType.STRING);
			if (dbId.equals(stored)) return mc;
		}
		return null;
	}

	private VehicleEntity createVehicleEntity(Car car) {
		return new MinecartVehicle(car);
	}

	/**
	 * Builds a {@link ParkedCar} DB record from a {@link ParkedVehicle} using the provided location. Reuses the
	 * existing {@code dbId} from {@link #parkedCarRecords} if one exists for this entity, otherwise generates a new
	 * UUID.
	 */
	@Nullable
	ParkedCar buildRecord(UUID entityUUID, ParkedVehicle pv, Location loc) {
		if (loc.getWorld() == null) return null;
		ParkedCar existing = parkedCarRecords.get(entityUUID);
		String    dbId     = existing != null ? existing.getDbId() : UUID.randomUUID().toString();
		// a car with a model keeps the record's own yaw: its heading, not the cart's
		float     yaw      = existing != null && drawable.test(pv.getCar()) ? existing.getYaw() : loc.getYaw();
		ParkedCar record = new ParkedCar(dbId, pv.getCar().getCarId(), loc.getWorld().getName(), loc.getX(), loc.getY(),
		                                 loc.getZ(), yaw, pv.getFuel(), pv.getMaxFuel(), pv.getDurability(),
		                                 pv.getPlacerUUID(), pv.getExhaustSide());
		record.setPaint(pv.getPaint());
		record.setTyreMultiplier(existing != null ? existing.getTyreMultiplier() : pv.getTyreMultiplier());
		record.setHiddenParts(existing != null ? existing.getHiddenParts() : pv.getHiddenParts());
		return record;
	}

	private void storePdc(VehicleEntity vehicleEntity, String carId, int fuel, int maxFuel, int durability,
	                      @Nullable UUID placerUUID) {
		Entity entity = vehicleEntity.getBukkitEntity();
		if (entity == null) return;

		PersistentDataContainer pdc = entity.getPersistentDataContainer();
		pdc.set(pdcCarId, PersistentDataType.STRING, carId);
		pdc.set(pdcFuel, PersistentDataType.INTEGER, fuel);
		pdc.set(pdcFuelMax, PersistentDataType.INTEGER, maxFuel);
		pdc.set(pdcDurability, PersistentDataType.INTEGER, durability);
		if (placerUUID != null) {
			pdc.set(pdcPlacer, PersistentDataType.STRING, placerUUID.toString());
		}
	}

	private void storePdcDbId(VehicleEntity vehicleEntity, String dbId) {
		Entity entity = vehicleEntity.getBukkitEntity();
		if (entity == null) return;
		entity.getPersistentDataContainer().set(pdcDbId, PersistentDataType.STRING, dbId);
	}

	private void storePdcExhaustSide(VehicleEntity vehicleEntity, @Nullable ExhaustSide exhaustSide) {
		if (exhaustSide == null) return;
		Entity entity = vehicleEntity.getBukkitEntity();
		if (entity == null) return;
		entity.getPersistentDataContainer().set(pdcExhaustSide, PersistentDataType.STRING, exhaustSide.name());
	}

	/**
	 * Gives {@code item} to {@code player}'s inventory, dropping at their feet whatever doesn't fit instead of
	 * discarding {@code Inventory.addItem}'s overflow (gi=50 — pickupCar/destroyCar used to lose the car item
	 * outright on a full inventory, after the parked entity and DB row were already removed). Mirrors
	 * {@code CarGiveCommand.giveCarItem}'s existing drop-leftover pattern.
	 */
	private void giveOrDrop(Player player, ItemStack item) {
		Map<Integer, ItemStack> left = player.getInventory().addItem(item);
		for (ItemStack leftover : left.values()) {
			player.getWorld().dropItemNaturally(player.getLocation(), leftover);
		}
	}

	private void removeInputHandler(@Nullable Player player) {
		if (player == null) return;
		Channel channel = PlayerInputInterceptor.getChannel(player);
		if (channel != null && channel.pipeline().get(VehicleInputInterceptor.HANDLER_NAME) != null) {
			channel.pipeline().remove(VehicleInputInterceptor.HANDLER_NAME);
		}
	}

	private void stopTask(VehicleSession session) {
		VehicleMovementTask task = session.getTask();
		if (task != null && !task.isCancelled()) {
			task.cancel();
		}
		session.getEntity().release();
	}
}
