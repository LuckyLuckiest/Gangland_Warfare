package org.luckyraven.gangland.gadget.car;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleMovementTask;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.diagnostics.Diagnostics;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.model.ModelHit;
import org.luckyraven.keystone.model.ModelInstance;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.result.Result;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Every car model, keyed by its minecart's UUID. The minecart stays the physics, seat, hit target and saved entity; the
 * model is drawn on it. Each tick drops the models whose cart or drawing is no longer valid (so every despawn path,
 * {@code /kill}, entity cleaners and chunk unloads are covered with no hook in any of them) and poses the rest. The parts of
 * a driven car ride its cart as passengers ({@link #follow}); once a second it draws the cars that have none and redraws the ones a reload replaced. The hidden parts live on the car
 * (session, record, or the parked car when it has no record), never here.
 *
 * @since 0.24.0
 */
@CustomLog
public final class CarModels implements BeanLifecycle {

	/** Blocks above the cart's location the model stands (spike S1: 0.0 hides the cart and keeps the wheels down). */
	static final double CART_LIFT = 0.0;

	/** How far past a zone hit the rider test reaches: a zone is at most 16 blocks long. */
	private static final double RIDER_REACH = 16;

	public record ZoneHit(UUID cart, String zone, double distance) {

	}

	private record Tyre(UUID cart, String zone) {

	}

	private final JavaPlugin   plugin;
	private final CarService   cars;
	private final ModelService models;
	private final CarManager   types;
	/** The parsed models.yml: another object each time the file was read, whether or not a model is drawn. */
	private final Supplier<?>  modelsFile;

	private final Map<UUID, ModelInstance> drawn   = new HashMap<>();
	private final Map<UUID, Double>        yaws    = new HashMap<>();
	private final Map<UUID, Double>        spins   = new HashMap<>();
	/** The tick of the last hit that counted as a shot. */
	private final Map<Tyre, Long>          shotAt  = new HashMap<>();
	/** The tick a tyre was first seen damaged, for as long as it is. */
	private final Map<Tyre, Long>          damagedAt = new HashMap<>();
	private final Set<String>              unknown = new HashSet<>();
	/** Model ids whose last spawn failed and was reported; cleared by a spawn of that id that succeeds, and on clear. */
	private final Set<String>              failed  = new HashSet<>();

	/** What the last {@link #checkPaint()} saw. Car compares by identity and every load of cars.yml makes new ones. */
	private Set<Car>         checkedTypes = Set.of();
	private @Nullable Object checkedModels;

	private @Nullable BukkitTask task;
	private long                 ticks;
	private @Nullable Runnable   registerTargets;
	private @Nullable Runnable   unregisterTargets;
	private boolean              targetsRegistered;
	private IntSupplier              leakSeconds = () -> 0;
	private BiConsumer<UUID, String> leaked      = (cart, tyre) -> { };

	public CarModels(JavaPlugin plugin, CarService cars, ModelService models, CarManager types,
	                 Supplier<?> modelsFile) {
		this.plugin     = plugin;
		this.cars       = cars;
		this.models     = models;
		this.types      = types;
		this.modelsFile = modelsFile;
		cars.setDrawable(car -> car.getModel() != null && models.available() && models.has(car.getModel()));
		cars.setDrawnYaw(cart -> {
			Double yaw = yaws.get(cart);
			return yaw == null ? null : yaw.floatValue();
		});
		cars.setDrawnTyres(cart -> {
			ModelInstance model = drawn.get(cart);
			return model == null ? Set.of() : tyres(model);
		});
		cars.setDrivenChange(this::drivenChange);
		cars.setModelCar(this::modelCar);
	}

	/** Starts the tick; once per enable. */
	public void start() {
		if (task == null) task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
	}

	/**
	 * The Bartizan ray-target provider's registration, kept here so it follows this bean's lifecycle: registered now
	 * and after a reload, unregistered on clear and shutdown.
	 */
	public void setRayTargets(Runnable register, Runnable unregister) {
		this.registerTargets   = register;
		this.unregisterTargets = unregister;
		registerTargets();
	}

	/** After how many seconds a damaged tyre goes flat by itself, 0 = never, and what makes it flat. */
	public void setLeaks(IntSupplier seconds, BiConsumer<UUID, String> leaked) {
		this.leakSeconds = seconds;
		this.leaked      = leaked;
	}

	void tick() {
		ticks++;
		for (Iterator<Map.Entry<UUID, ModelInstance>> it = drawn.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<UUID, ModelInstance> entry = it.next();
			UUID   cart   = entry.getKey();
			Entity entity = cartOf(cart);
			if (entity == null || !entity.isValid() || !entry.getValue().valid()) {
				entry.getValue().remove();
				it.remove();
				yaws.remove(cart);
				spins.remove(cart);
				continue;
			}
			pose(cart, entity, entry.getValue());
			applyParts(cart, entry.getValue());
			follow(cart, entity, entry.getValue(), ticks % 20 == 0);
		}
		if (ticks % 20 == 0) {
			shotAt.values().removeIf(at -> ticks - at >= GadgetPhysicsConfig.MAX_SHOT_GAP_TICKS);
			drawMissing();
			leakTyres();
		}
	}

	/** Every tyre that has been damaged for long enough goes flat; a tyre that is mended or gone loses its clock. */
	private void leakTyres() {
		damagedAt.keySet().removeIf(tyre -> {
			TyreState state = tyreState(tyre.cart());
			return state == null || CarTyres.hits(state.stored(), tyre.zone()) == 0;
		});
		long after = leakSeconds.getAsInt() * 20L;
		if (after <= 0) return;

		List<Tyre> due = new ArrayList<>();
		for (Map.Entry<UUID, ModelInstance> entry : drawn.entrySet()) {
			TyreState state = tyreState(entry.getKey());
			if (state == null) continue;
			for (String part : state.stored()) {
				if (!CarTyres.isDamage(part)) continue;
				Tyre tyre = new Tyre(entry.getKey(), part.substring(0, part.indexOf(':')));
				// a spike strip took it since
				if (!entry.getValue().shown(tyre.zone())) continue;
				if (ticks - damagedAt.computeIfAbsent(tyre, seen -> ticks) >= after) due.add(tyre);
			}
		}
		for (Tyre tyre : due) leaked.accept(tyre.cart(), tyre.zone());
	}

	private void drawMissing() {
		if (!models.available()) return;
		checkPaint();

		Map<UUID, Car>      all  = new HashMap<>();
		Map<UUID, CarPaint> owns = new HashMap<>();
		for (Map.Entry<UUID, ParkedVehicle> parked : cars.getParkedVehicles().entrySet()) {
			all.put(parked.getKey(), parked.getValue().getCar());
			owns.put(parked.getKey(), parked.getValue().getPaint());
		}
		for (VehicleSession session : cars.getVehicleRegistry().getAllSessions()) {
			UUID id = session.getEntity().getEntityUUID();
			if (id == null) continue;
			all.put(id, session.getCar());
			owns.put(id, session.getPaint());
		}

		for (Map.Entry<UUID, Car> car : all.entrySet()) {
			String modelId = car.getValue().getModel();
			UUID   cart    = car.getKey();
			if (modelId == null) continue;
			ModelInstance existing = drawn.get(cart);
			if (existing != null && existing.current()) continue;
			// a stale drawing goes before the id check, so a reload that drops the id leaves a plain cart
			if (existing != null) {
				existing.remove();
				drawn.remove(cart);
				spins.remove(cart);
			}
			Entity entity = cartOf(cart);
			if (entity == null || !entity.isValid()) continue;
			if (!models.has(modelId)) {
				if (unknown.add(modelId)) {
					log.warn("cars.yml: unknown Model '{}', the car stays a plain minecart", modelId);
				}
				continue;
			}

			Result<ModelInstance> spawn = models.spawn(modelId, entity.getLocation());
			Optional<Fault>       fault = spawn.faultOpt();
			if (fault.isPresent()) {
				// a footprint chunk not loaded yet is no fault: the car stays plain and is tried again next second.
				if ("unloaded".equals(fault.get().context().get("chunk"))) continue;
				// once per model id until a spawn of it succeeds; the car stays a plain minecart and is tried again
				if (failed.add(modelId)) {
					Diagnostics hub = Diagnostics.activeFor(plugin.getClass());
					if (hub != null) hub.report(fault.get());
				}
				continue;
			}
			failed.remove(modelId);
			ModelInstance model = spawn.orElse(null);
			if (model == null) continue;
			drawn.put(cart, model);
			paint(cart, car.getValue(), owns.get(cart), model);
			pose(cart, entity, model);
			applyParts(cart, model);
			follow(cart, entity, model, true);
		}
	}

	/** Somebody got into the car or out of it, or the car is gone: its model follows at once, not on the next tick. */
	private void drivenChange(UUID cart) {
		ModelInstance model = drawn.get(cart);
		if (model == null) return;
		Entity entity = cartOf(cart);
		if (entity != null) {
			follow(cart, entity, model, true);
			return;
		}
		model.remove();
		drawn.remove(cart);
		yaws.remove(cart);
		spins.remove(cart);
	}

	/**
	 * The model of a driven car rides the cart, so a client draws the two at one place however it smooths the cart, and has
	 * no click boxes, which would take the driver's own clicks. The model of a standing car stands at its pose and can be
	 * clicked. A ride may be refused, and the model then goes by its pose alone; so may the boxes, for example while a chunk
	 * under one is not loaded, and a new drawing has none. Either is asked for again only when {@code ask}.
	 */
	private void follow(UUID cart, Entity entity, ModelInstance model, boolean ask) {
		if (cars.getVehicleRegistry().getByEntity(cart) == null) {
			model.leave();
			if (ask) model.clickable(true);
		} else {
			model.clickable(false);
			if (ask) model.ride(entity);
		}
	}

	/** The cart of the car this entity is drawn for, null for the model of anything else. */
	private @Nullable Entity modelCar(Entity entity) {
		ModelInstance model = models.instanceOf(entity).orElse(null);
		if (model == null) return null;
		for (Map.Entry<UUID, ModelInstance> entry : drawn.entrySet()) {
			if (entry.getValue() == model) return cartOf(entry.getKey());
		}
		return null;
	}

	/**
	 * One warning per car type whose Paint names a slot its model lacks, each time cars.yml or models.yml was read,
	 * whether or not such a car is in the world. Polled, because neither {@code /glw reload files} nor
	 * {@code /glw reload models} runs this bean's lifecycle.
	 */
	private void checkPaint() {
		Set<Car> loaded = new HashSet<>(types.getCars().values());
		Object   file   = modelsFile.get();
		if (file == checkedModels && loaded.equals(checkedTypes)) return;
		checkedTypes  = loaded;
		checkedModels = file;

		for (Car car : loaded) {
			if (car.getModel() == null || !models.has(car.getModel())) continue;
			Set<String> slots   = models.paintSlots(car.getModel());
			Set<String> missing = new LinkedHashSet<>(car.getPaint().keySet());
			missing.removeAll(slots);
			if (missing.isEmpty()) continue;
			log.warn("cars.yml: car '{}' has Paint {}, but its Model '{}' has no such paint slot (it has {})",
			         car.getCarId(), missing, car.getModel(), slots);
		}
	}

	/**
	 * The paint slots of the car type's model, in part order; empty = no model, one that cannot be painted, or a server that
	 * draws none.
	 *
	 * @since 0.24.0
	 */
	public Set<String> paintSlots(Car car) {
		return car.getModel() == null || !models.available() ? Set.of() : models.paintSlots(car.getModel());
	}

	/**
	 * Paints one slot of a parked or driven car over: its model changes at once, the car keeps the paint and color name
	 * ({@link CarPaint#with}) wherever it goes, and its row is saved. False, with nothing changed = the cart is no car, or
	 * its model has no such slot.
	 *
	 * @since 0.24.0
	 */
	public boolean repaint(UUID cart, String slot, Material material, String colorName) {
		VehicleSession session = cars.getVehicleRegistry().getByEntity(cart);
		ParkedVehicle  parked  = session == null ? cars.getParkedVehicles().get(cart) : null;
		if (session == null && parked == null) return false;
		Car car = session != null ? session.getCar() : parked.getCar();
		if (!paintSlots(car).contains(slot)) return false;

		CarPaint paint = (session != null ? session.getPaint() : parked.getPaint()).with(slot, material, colorName);
		cars.setPaint(cart, paint);
		ModelInstance model = drawn.get(cart);
		if (model != null) paint(cart, car, paint, model);
		return true;
	}

	/**
	 * Every new drawing starts in the model's own materials, so this follows each spawn. The car's own paint goes over
	 * its type's; an own slot the model no longer has is skipped.
	 */
	private void paint(UUID cart, Car car, CarPaint own, ModelInstance model) {
		Map<String, Material> paint = new LinkedHashMap<>(car.getPaint());
		paint.putAll(own.materials());
		if (paint.isEmpty()) return;
		Set<String> slots = paintSlots(car);
		paint.forEach((slot, material) -> {
			if (slots.contains(slot)) model.paint(slot, material);
		});
		if (own.isNone()) return;
		log.debug("CAR_EVENT paint {} car={} paint={} color={}", cart, car.getCarId(), own.slots(), car.colorNameOf(own));
	}

	private void pose(UUID cart, Entity entity, ModelInstance model) {
		Location            at      = entity.getLocation();
		VehicleSession      session = cars.getVehicleRegistry().getByEntity(cart);
		VehicleMovementTask move    = session == null ? null : session.getTask();

		double yaw;
		if (move != null) {
			yaw = move.getCurrentYaw();
			yaws.put(cart, yaw);
		} else if (yaws.containsKey(cart)) {
			yaw = yaws.get(cart);
		} else {
			// a car with no record (a transient car) keeps its heading on the parked car, also across a reload
			ParkedCar     record = cars.getParkedCarRecords().get(cart);
			ParkedVehicle parked = record == null ? cars.getParkedVehicles().get(cart) : null;
			yaw = record != null ? record.getYaw()
			    : parked != null && !Float.isNaN(parked.getYaw()) ? parked.getYaw() : at.getYaw();
		}
		model.pose(at.getX(), at.getY() + CART_LIFT, at.getZ(), yaw, 0, 0);

		double max  = session == null ? 0 : session.getCar().getMaxSpeed();
		double spin = move == null || max == 0 ? 0 : Math.max(-1, Math.min(1, move.getCurrentSpeed() / max));
		if (!Double.valueOf(spin).equals(spins.put(cart, spin))) model.spin(spin);
	}

	/**
	 * Not flat: every stored name and every tyre is shown, and of the stored set only the damaged tyres are kept. Flat: the stored names the model
	 * has are hidden and the other tyres shown; flat with no stored name the model has (a spike strip, an older row)
	 * hides every tyre.
	 */
	private void applyParts(UUID cart, ModelInstance model) {
		TyreState state = tyreState(cart);
		if (state == null) return;
		Set<String> stored = state.stored();
		Set<String> tyres  = tyres(model);

		if (!state.flat()) {
			for (String name : stored) {
				if (!CarTyres.isDamage(name)) model.show(name, true);
			}
			for (String tyre : tyres) model.show(tyre, true);
			stored.removeIf(name -> !CarTyres.isDamage(name));
			return;
		}

		Set<String> hide = new HashSet<>();
		for (String name : stored) {
			if (model.groups().contains(name)) hide.add(name);
		}
		boolean all = hide.isEmpty();
		for (String name : hide) model.show(name, false);
		for (String tyre : tyres) {
			if (!hide.contains(tyre)) model.show(tyre, !all);
		}
	}

	/** {@code stored} is the live set on the car: hidden parts and damaged tyres ({@link CarTyres}). */
	private record TyreState(Set<String> stored, boolean flat) {

		/** Flat with no stored name the model has: a spike strip took every tyre. */
		boolean bare(ModelInstance model) {
			return flat && stored.stream().noneMatch(model.groups()::contains);
		}

	}

	/**
	 * The driven car's session has it, else the parked car's record, else (a transient car) the parked car itself. Null for a
	 * cart that is neither driven nor parked.
	 */
	private @Nullable TyreState tyreState(UUID cart) {
		VehicleSession session = cars.getVehicleRegistry().getByEntity(cart);
		if (session != null) return new TyreState(session.getHiddenParts(), session.isFlat());
		ParkedCar record = cars.getParkedCarRecords().get(cart);
		if (record != null) return new TyreState(record.getHiddenParts(), record.getTyreMultiplier() < 1.0);
		ParkedVehicle parked = cars.getParkedVehicles().get(cart);
		return parked == null ? null : new TyreState(parked.getHiddenParts(), parked.getTyreMultiplier() < 1.0);
	}

	/** The model's own groups whose name contains {@code Tyre}. */
	private static Set<String> tyres(ModelInstance model) {
		Set<String> tyres = new LinkedHashSet<>();
		for (String group : model.groups()) {
			if (CarTyres.isTyre(group)) tyres.add(group);
		}
		return tyres;
	}

	/**
	 * The cart of a known car: the held entity, or the live entity with that UUID when the held one went invalid (a
	 * reloaded chunk loads the cart as a new entity object). Null for a car that is neither driven nor parked.
	 */
	public @Nullable Entity cartOf(UUID cart) {
		VehicleSession session = cars.getVehicleRegistry().getByEntity(cart);
		ParkedVehicle  parked  = session == null ? cars.getParkedVehicles().get(cart) : null;
		if (session == null && parked == null) return null;
		Entity held = session != null ? session.getEntity().getBukkitEntity() : parked.getEntity().getBukkitEntity();
		if (held != null && held.isValid()) return held;
		Entity live = plugin.getServer().getEntity(cart);
		return live != null ? live : held;
	}

	/**
	 * The nearest zone of any drawn car that this ray crosses within max blocks, leaving out one cart; the zone of a
	 * hidden part (a shot-off or spiked tyre) is not there, the ray goes on behind it. A car whose
	 * nearest zone is not a tyre gives nothing while the ray also crosses one of its riders, so Bartizan's own entity
	 * scan finds the rider; that test reaches 16 blocks past the zone, never capped at max.
	 */
	public Optional<ZoneHit> zoneHit(Location origin, Vector direction, double max, @Nullable UUID except) {
		return zoneHit(origin, direction, max, except, null, rider -> true);
	}

	/**
	 * As {@link #zoneHit(Location, Vector, double, UUID)}, for one shot: a car with a zone holding {@code shotFrom}
	 * (the shot's own origin, a shooter standing inside the body) gives nothing for the whole shot, and only a rider
	 * {@code hittable} accepts lets a non-tyre hit through to it.
	 */
	public Optional<ZoneHit> zoneHit(Location origin, Vector direction, double max, @Nullable UUID except,
	                                 @Nullable Location shotFrom, Predicate<Entity> hittable) {
		ZoneHit nearest = null;
		for (Map.Entry<UUID, ModelInstance> entry : drawn.entrySet()) {
			UUID cart = entry.getKey();
			if (cart.equals(except)) continue;
			ModelInstance     model = entry.getValue();
			Predicate<String> shown = zone -> !hiddenPart(model, zone);
			// a max of 0 finds only a zone the point is inside
			if (shotFrom != null && model.rayHit(shotFrom, direction, 0, shown).isPresent()) continue;
			Optional<ModelHit> hit = model.rayHit(origin, direction, max, shown);
			if (hit.isEmpty() || nearest != null && hit.get().distance() >= nearest.distance()) continue;
			if (!isTyre(cart, hit.get().zone()) &&
			    crossesRider(cart, origin, direction, hit.get().distance(), hittable)) {
				continue;
			}
			nearest = new ZoneHit(cart, hit.get().zone(), hit.get().distance());
		}
		return Optional.ofNullable(nearest);
	}

	/** A zone named after one of the model's groups while that group is hidden. */
	private static boolean hiddenPart(ModelInstance model, String zone) {
		return model.groups().contains(zone) && !model.shown(zone);
	}

	private boolean crossesRider(UUID cart, Location origin, Vector direction, double zoneDistance,
	                             Predicate<Entity> hittable) {
		Entity entity = cartOf(cart);
		if (entity == null || direction.lengthSquared() == 0) return false;
		Vector start = origin.toVector();
		Vector dir   = direction.clone().normalize();
		for (Entity rider : new ArrayList<>(entity.getPassengers())) {
			// the model's own parts ride the cart too while it is driven
			if (!(rider instanceof LivingEntity)) continue;
			// a rider this shot cannot hit would let the bullet through the car to whatever stands behind it
			if (!hittable.test(rider)) continue;
			RayTraceResult crossed = rider.getBoundingBox().rayTrace(start, dir, zoneDistance + RIDER_REACH);
			if (crossed != null) return true;
		}
		return false;
	}

	/**
	 * Blocks from {@code from} to the car, in the same world: to its cart, or to the click box over its body that is nearer. A
	 * click on the bumper comes from much further away than the cart is wide.
	 */
	public double distance(Location from, Entity cart) {
		double        nearest = from.distance(cart.getLocation());
		ModelInstance model   = drawn.get(cart.getUniqueId());
		if (model == null) return nearest;
		// a display has no size, so only the click boxes and hitboxes bring the car nearer
		for (Entity part : model.entities()) {
			BoundingBox box = part.getBoundingBox();
			double      x   = Math.max(0, Math.max(box.getMinX() - from.getX(), from.getX() - box.getMaxX()));
			double      y   = Math.max(0, Math.max(box.getMinY() - from.getY(), from.getY() - box.getMaxY()));
			double      z   = Math.max(0, Math.max(box.getMinZ() - from.getZ(), from.getZ() - box.getMaxZ()));
			nearest = Math.min(nearest, Math.sqrt(x * x + y * y + z * z));
		}
		return nearest;
	}

	/** The name contains {@code Tyre} and the cart's model has that group. */
	public boolean isTyre(UUID cart, String zone) {
		ModelInstance model = drawn.get(cart);
		return model != null && zone.contains("Tyre") && model.groups().contains(zone);
	}

	/**
	 * Whether a hit on this tyre belongs to a shot that already counted: less than {@code gap} ticks ago. A hit that does
	 * not is remembered as the next shot. So the pellets of one blast are one shot, and an automatic gun does not go
	 * through a tyre in two ticks.
	 */
	public boolean sameShot(UUID cart, String zone, int gap) {
		Tyre tyre = new Tyre(cart, zone);
		Long last = shotAt.get(tyre);
		if (last != null && ticks - last < gap) return true;
		shotAt.put(tyre, ticks);
		return false;
	}

	/**
	 * Counts one shot on a tyre that can take more of them: it is drawn and drives as before, and the count is kept on the
	 * car where {@link #puncture} keeps a burst one. False, with nothing stored = this shot bursts it.
	 */
	public boolean wearTyre(UUID cart, String zone, int shotsToBurst) {
		ModelInstance model = drawn.get(cart);
		TyreState     state = tyreState(cart);
		if (model == null || state == null || state.bare(model)) return false;
		int hits = CarTyres.hits(state.stored(), zone) + 1;
		if (hits >= shotsToBurst) return false;

		CarTyres.setHits(state.stored(), zone, hits);
		log.debug("CAR_EVENT tyre hit {} tyre={} shots={} of={}", cart, zone, hits, shotsToBurst);
		// a driven car's row is written when it is parked; a parked one would lose the damage in a crash
		ParkedCar record = cars.getVehicleRegistry().getByEntity(cart) == null ? cars.getParkedCarRecords().get(cart) : null;
		if (record != null) cars.getParkedCarRepository().save(record);
		return true;
	}

	/**
	 * Stores the part on the car (the driven car's session, the parked car's record, or for a parked car with no record
	 * the parked car itself) and hides it; it stays hidden for as long as the car stays flat. A car already flat with no
	 * stored name the model has (a spike strip took every tyre) stores nothing, so every tyre stays hidden; the shot
	 * still counts. False = no drawn model for the cart, no such group, or a cart that is neither driven nor parked.
	 */
	public boolean puncture(UUID cart, String zone) {
		ModelInstance model = drawn.get(cart);
		if (model == null || !model.groups().contains(zone)) return false;
		TyreState state = tyreState(cart);
		if (state == null) return false;
		if (!state.bare(model)) state.stored().add(zone);
		CarTyres.setHits(state.stored(), zone, 0);
		model.show(zone, false);
		log.debug("CAR_EVENT tyre burst {} tyre={}", cart, zone);
		return true;
	}

	private void removeAll() {
		for (ModelInstance model : drawn.values()) model.remove();
		drawn.clear();
		yaws.clear();
		spins.clear();
	}

	private void registerTargets() {
		if (registerTargets != null && !targetsRegistered) {
			registerTargets.run();
			targetsRegistered = true;
		}
	}

	private void unregisterTargets() {
		if (unregisterTargets != null && targetsRegistered) {
			unregisterTargets.run();
			targetsRegistered = false;
		}
	}

	@Override
	public void onClear() {
		removeAll();
		failed.clear();
		unregisterTargets();
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		registerTargets();
	}

	@Override
	public void onShutdown() {
		removeAll();
		unregisterTargets();
		if (task != null) {
			task.cancel();
			task = null;
		}
	}
}
