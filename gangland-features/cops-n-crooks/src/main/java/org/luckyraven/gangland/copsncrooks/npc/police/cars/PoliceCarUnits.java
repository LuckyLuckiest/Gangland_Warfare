package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.PoliceCarSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.ChaseCalls;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.vehicle.NpcCars;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Police cars (0.23.1, DESIGN-police-cars section 4), shaped like {@code MountedUnits}: a pursuing cop who sees a
 * wanted player driving a gadget car is put in a police car that follows the suspect's tyre trail. Every behaviour is
 * implemented. The ONLY constructor is public (the T-1055 lesson).
 *
 * @since 0.23.1
 */
@CustomLog
public class PoliceCarUnits {

	/** The owner id every police car is spawned for (a non-null owner refuses a player). */
	public static final UUID POLICE = UUID.nameUUIDFromBytes("gangland:police-car".getBytes(StandardCharsets.UTF_8));

	/** The one INFO line when the gadget module is missing while police cars are enabled. */
	private static final String NO_GADGET = "Police cars: the gadget module is not installed, cops chase drivers on foot";
	/** The 1 Hz sweep period, in ticks. */
	private static final long   SWEEP_TICKS = 20L;
	/** A target whose last car move is at most this old (ms) is still driving. */
	private static final long   DRIVING_MS  = 2000L;
	/** How far behind the target (blocks) a police car is spawned. */
	private static final double LEAD        = 32.0;
	/** A target whose last move is older than this (ms) has stopped: the car brakes short of him. */
	private static final long   EARLY_BRAKE_MS       = 500L;
	/** The trail points this close (blocks) to the head are not driven to once he has stopped. */
	private static final double EARLY_BRAKE_DISTANCE = 6.0;
	/** A driving target unseen this long (ms) with no trail left to follow: he gets out. */
	private static final long   UNSEEN_MS           = 5000L;
	/** The most trail points handed to one steer call. */
	private static final int    PATH_POINTS          = 16;
	/** A pedalling car that has moved less than this (blocks) since its baseline has made no progress. */
	private static final double STALL_PROGRESS       = 1.0;
	/** A pedalling car with no progress this long (ms) is stalled and removed. */
	private static final long   STALL_MS             = 5000L;
	/** A walking-back cop this close (blocks) to his standing car gets back in. */
	private static final double SEAT_REACH           = 3.0;
	/** A follower steers no closer than this (blocks) to a DRIVEN or WAITING car of its chase ahead of it or to a dead cop's car of any chase, and no car is spawned this close to a live one (T-1127). */
	private static final double FOLLOW_GAP           = 6.0;
	/**
	 * How far (blocks) behind a waiting car a steered follower may halt and still be parked instead of stall-released.
	 * A steered follower stops one trail step plus the arrive radius short of its trail end, and the trail end sits a
	 * follow gap behind the waiting car, so the reach is that sum plus a 2-block margin (F2).
	 */
	private static final double PARK_REACH           = FOLLOW_GAP + CarTrail.STEP + CarTrail.ARRIVE + 2.0;
	/** No car is spawned on a spot ahead of a DRIVEN car of its chase (spot time at or past that car's cursor) closer than this (blocks) to it (T-1127). */
	private static final double SPAWN_CLEAR          = 24.0;

	private final JavaPlugin                      plugin;
	private final Supplier<CopConfigProvider>     provider;
	private final CopManager                      copManager;
	private final CopSpawnManager                 spawns;
	private final ToIntFunction<Player>           levelOf;
	private final LongSupplier                    clock;
	private final Supplier<Optional<NpcCars>>     cars;
	private final Predicate<CopNpc>               handlerOf;
	private final Predicate<CopNpc>               horseOf;
	/** The cop recognises the suspect and sees him right now, at the sight range of a police horse (0.24.0). */
	private final BiPredicate<CopNpc, Player>     sees;

	private       ChaseCalls                      calls;

	/** The live police cars of every chase. */
	private final List<Unit>          units   = new ArrayList<>();
	/** Every other police car that still stands: a dead cop's, one a player took, one whose removal failed. */
	private final List<Crewless>      crewless = new ArrayList<>();
	/** One conversion attempt per cop, success or not. */
	private final Set<CopNpc>         tried   = Collections.newSetFromMap(new WeakHashMap<>());
	/** The suspect's tyre trail, per player. */
	private final Map<UUID, CarTrail> trails  = new HashMap<>();
	/** Car type ids already warned about as unknown. */
	private final Set<String>         unknownTypes = new HashSet<>();
	/** The missing-gadget INFO has been written; cleared once the gadget is back. */
	private       boolean             warned;
	private       boolean             started;

	/** A police car on a chase: the cop driving it, the car, and the suspect whose trail it follows. */
	private static final class Unit {

		final UUID     targetId;
		final String   targetName;
		final CopNpc   cop;
		/** The suspect's cop group this car was converted in: a different or null group ends the chase. */
		final CopGroup group;
		final int      copId;
		final int      bodyId;
		Entity         car;
		/** Time of the last trail point the car has reached. */
		long           cursor;
		/** The stall baseline: when it was taken and where the car stood. */
		long           baseAt;
		Location       basePos;
		/** WAITING: he got out and the car stands; false while he is DRIVEN (still seated and steering). */
		boolean        waiting;
		/** When this cop last saw the suspect himself (0 = not yet), and whether only that keeps the trail open now. */
		long           sawAt;
		boolean        ownSight;
		/** The spot of the WAITING car that cut this unit's path, else null. */
		Location       blocker;

		Unit(UUID targetId, String targetName, CopNpc cop, CopGroup group, int copId, int bodyId, Entity car, long cursor, long baseAt,
		     Location basePos) {
			this.targetId   = targetId;
			this.targetName = targetName;
			this.cop      = cop;
			this.group    = group;
			this.copId    = copId;
			this.bodyId   = bodyId;
			this.car      = car;
			this.cursor   = cursor;
			this.baseAt   = baseAt;
			this.basePos  = basePos;
		}
	}

	/** A police car without a crew, kept until the gadget module holds it no longer: see {@link #tend}. */
	private static final class Crewless {

		final Entity   car;
		final UUID     targetId;
		final String   targetName;
		final CopGroup group;
		final int      copId;
		final int      bodyId;
		/** Its Free_Car_Seconds run from here: the cop's death, or the last time a player was seen in it. */
		long           since;
		/** A player sat in it: it is no part of the chase any more, only the clock ends it. */
		boolean        taken;
		/** Its use is over whatever the clock says: every sweep tries to remove it. */
		boolean        due;

		Crewless(Unit u, long since) {
			this.car        = u.car;
			this.targetId   = u.targetId;
			this.targetName = u.targetName;
			this.group      = u.group;
			this.copId      = u.copId;
			this.bodyId     = u.bodyId;
			this.since      = since;
		}
	}

	public PoliceCarUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                      CopSpawnManager spawns, ToIntFunction<Player> levelOf, LongSupplier clock,
	                      Supplier<Optional<NpcCars>> cars, Predicate<CopNpc> handlerOf, Predicate<CopNpc> horseOf,
	                      BiPredicate<CopNpc, Player> sees) {
		this.plugin     = plugin;
		this.provider   = provider;
		this.copManager = copManager;
		this.spawns     = spawns;
		this.levelOf    = levelOf;
		this.clock      = clock;
		this.cars       = cars;
		this.handlerOf  = handlerOf;
		this.horseOf    = horseOf;
		this.sees       = sees;
	}

	/** Who says on the radio that a police car joined the chase (0.24.0); none by default. */
	public void setCalls(ChaseCalls calls) {
		this.calls = calls;
	}

	/** AI-tick hook, after the cops ticked: converts, drives and cleans up this target's police cars. */
	public void tick(Player target, @Nullable CopGroup group) {
		if (!provider.get().getPoliceCarSettings().enabled()) {
			return;
		}
		Optional<NpcCars> api = cars.get();
		if (api.isEmpty()) {
			if (!warned) {
				warned = true;
				log.info(NO_GADGET);
			}
			return;
		}
		warned = false;
		long now = clock.getAsLong();
		boolean chaseOn = group != null && target.isOnline();
		for (Unit u : unitsOf(target.getUniqueId())) {
			if (!chaseOn || u.group != group) {
				release(u, true, "abandoned", api.get());
				continue;
			}
			step(u, target, group, api.get(), now);
		}
		if (group == null || !target.isOnline()) {
			return;
		}
		convert(target, group, provider.get().getPoliceCarSettings(), api.get(), now);
	}

	/** One AI tick of a police car: gets him out (R7) or steers along the suspect's trail, then pauses the rider's own navigation. */
	private void step(Unit u, Player target, @Nullable CopGroup group, NpcCars api, long now) {
		if (cleanup(u, api)) {
			return;
		}
		if (u.waiting) {
			if (u.cop.isMounted() || horseOf.test(u.cop)) {
				release(u, false, "abandoned", api);
				return;
			}
			tryRemount(u, target, group, api, now);
			return;
		}
		CarTrail trail = trails.get(u.targetId);
		LivingEntity body = u.cop.getEntity();
		if (body == null) {
			return;
		}
		Location carAt = u.car.getLocation();
		boolean seated = body.getVehicle() == u.car;
		CopState state = u.cop.getCurrentState();
		if (!seated || (state != CopState.PURSUING && state != CopState.COMBAT)) {
			getOut(u, target, api, carAt, seated);
			return;
		}
		if (trail == null || carAt.getWorld() == null) {
			return;
		}
		long ago = lastSighting(u, target, group, now, carAt);
		u.cursor = trail.progress(u.cursor, carAt, PATH_POINTS);
		List<Location> raw = trail.path(u.cursor, now - ago, PATH_POINTS);
		CarTrail.Point head = trail.head();
		if (head != null && now - trail.lastAt() > EARLY_BRAKE_MS) {
			while (!raw.isEmpty() && gap(raw.get(raw.size() - 1), head.at()) <= EARLY_BRAKE_DISTANCE) {
				raw.remove(raw.size() - 1);
			}
		}
		List<Location> path = CarTrail.ahead(raw, carAt);
		List<Location> steerPath = behindOtherCars(u, path);
		boolean driving = now - trail.lastAt() <= DRIVING_MS;
		if ((!driving && (path.isEmpty() || gap(carAt, target.getLocation()) <= provider.get().getPoliceCarSettings()
		                                                                                .bailDistance()))
		    || (path.isEmpty() && driving && ago >= UNSEEN_MS)) {
			getOut(u, target, api, carAt, true);
			return;
		}
		if (path.isEmpty() || gap(carAt, u.basePos) >= STALL_PROGRESS) {
			u.baseAt  = now;
			u.basePos = carAt;
		} else if (now - u.baseAt >= STALL_MS) {
			// At the trail end, cut short by a waiting car of this chase: park behind it instead of the stalled release (F2).
			if (!driving && u.blocker != null && gap(carAt, u.blocker) <= PARK_REACH) {
				getOut(u, target, api, carAt, true);
				return;
			}
			release(u, true, "stalled", api);
			return;
		}
		api.steer(u.car, !steerPath.isEmpty(), steerPath);
		u.cop.pauseNavigation();
	}

	/**
	 * How long ago (ms) the suspect was last seen, by the squad or by the cop in this car. The squad knows him within
	 * {@code Alert_Range}; the cop at the wheel sees him as far as a police horse does, because his car starts 32 blocks
	 * back from a standstill and is past that range before it is up to speed (0.24.0, F2). His look is his own: it keeps
	 * this car on the trail and tells the squad nothing.
	 */
	private long lastSighting(Unit u, Player target, @Nullable CopGroup group, long now, Location carAt) {
		boolean squadSees = group != null && group.getSquad().hasFreshSighting();
		boolean own       = sees.test(u.cop, target);
		if (own) {
			u.sawAt = now;
		}
		if (own && !squadSees && !u.ownSight) {
			logState(target.getName(), u, "own_sight", carAt);
		}
		u.ownSight = own && !squadSees;
		return Math.min(group == null ? Long.MAX_VALUE : group.getSquad().millisSinceSighting(), now - u.sawAt);
	}

	/** The path cut short of the nearest DRIVEN or WAITING car of this chase that is ahead of this one (larger cursor, same world), or of a dead cop's car of any chase; the whole path when none. */
	private List<Location> behindOtherCars(Unit u, List<Location> path) {
		int cut = path.size();
		u.blocker = null;
		for (Unit o : unitsOf(u.targetId)) {
			if (o == u || !o.car.isValid() || (!o.waiting && o.cursor < u.cursor)) {
				continue;
			}
			Location oAt = o.car.getLocation();
			if (oAt.getWorld() == null) {
				continue;
			}
			// Equal cursors: only the car strictly nearer the head of the path being steered is "ahead" (T-1127, m1).
			if (!o.waiting && o.cursor == u.cursor && (path.isEmpty() || gap(oAt, path.get(0)) >= gap(u.car.getLocation(), path.get(0)))) {
				continue;
			}
			for (int i = 0; i < cut; i++) {
				Location point = path.get(i);
				if (oAt.getWorld().equals(point.getWorld()) && gap(point, oAt) < FOLLOW_GAP) {
					cut = i;
					// The blocker is whoever set the final cut: a driven car clears a stale waiting-car blocker.
					u.blocker = o.waiting ? oAt : null;
					break;
				}
			}
		}
		// A freed (standing, thiefless) car of any chase is an obstacle too (T-1135).
		for (Location f : freedBlockers()) {
			for (int i = 0; i < cut; i++) {
				if (f.getWorld().equals(path.get(i).getWorld()) && gap(path.get(i), f) < FOLLOW_GAP) {
					cut = i;
					u.blocker = null;
					break;
				}
			}
		}
		return cut == path.size() ? path : new ArrayList<>(path.subList(0, cut));
	}

	/** Where each dead cop's car stands that is still an obstacle: valid, in a world, never taken and with no live player in it (checked now, no sweep needed). */
	private List<Location> freedBlockers() {
		List<Location> out = new ArrayList<>();
		for (Crewless c : crewless) {
			Location at = !c.taken && c.car.isValid() && thiefOf(c.car) == null ? c.car.getLocation() : null;
			if (at != null && at.getWorld() != null) {
				out.add(at);
			}
		}
		return out;
	}

	/** A WAITING cop, still chasing a driver he can see, walks back to his car and gets in again; silent while any condition is missing. */
	private void tryRemount(Unit u, Player target, @Nullable CopGroup group, NpcCars api, long now) {
		CopState state = u.cop.getCurrentState();
		CarTrail trail = trails.get(u.targetId);
		double radius = provider.get().getPoliceCarSettings().remountRadius();
		LivingEntity body = u.cop.getEntity();
		if ((state != CopState.PURSUING && state != CopState.COMBAT) || trail == null || now - trail.lastAt() > DRIVING_MS
		    || group == null || !group.getSquad().hasFreshSighting() || radius <= 0 || handlerOf.test(u.cop) || body == null) {
			return;
		}
		Location carAt = u.car.getLocation();
		if (body.getWorld() == null || !body.getWorld().equals(carAt.getWorld()) || gap(body.getLocation(), carAt) > radius) {
			return;
		}
		u.cop.navigateTo(carAt);
		if (gap(body.getLocation(), carAt) <= SEAT_REACH) {
			u.cop.stopNavigation();
			if (!api.seat(u.car, body)) {
				return;
			}
			u.cop.setMounted(true);
			u.waiting = false;
			u.cursor  = trail.nearest(carAt);
			u.baseAt  = now;
			u.basePos = carAt;
			logState(target.getName(), u, "remounted", carAt);
		}
	}

	/** Ends a unit whose rider is gone, whose car is gone or whose rider is heading home; true when it ended. */
	private boolean cleanup(Unit u, NpcCars api) {
		CopState state = u.cop.getCurrentState();
		if (!u.cop.isValid() || u.cop.getGroup() != u.group) {
			release(u, true, "abandoned", api);
		} else if (!u.car.isValid()) {
			release(u, false, "wrecked", api);
		} else if (state == CopState.RETURNING || state == CopState.IDLE) {
			release(u, true, "abandoned", api);
		} else {
			return false;
		}
		return true;
	}

	/** The one way a unit ends: dropped, parked only while DRIVEN, flag cleared only if DRIVEN, car removed through the held reference and kept as crewless while it is not gone. */
	private void release(Unit u, boolean park, String state, NpcCars api) {
		units.remove(u);
		boolean driven = !u.waiting;
		Location at = u.car.getLocation();
		if (park && driven) {
			api.park(u.car);
		}
		if (driven) {
			u.cop.setMounted(false);
		}
		logState(u.targetName, u, state, at);
		uncrew(u, true, api);
	}

	/** The car of a unit that ended or never began: removed now when it is {@code due}, tended by the sweep while it stands. */
	private void uncrew(Unit u, boolean due, NpcCars api) {
		Crewless c = new Crewless(u, clock.getAsLong());
		c.due = due;
		crewless.add(c);
		tend(c, api);
	}

	/** He gets out: the car is parked if he is still in it and stays where it stands, he is on foot and WAITING. */
	private void getOut(Unit u, Player target, NpcCars api, Location carAt, boolean seated) {
		if (seated) {
			api.park(u.car);
		}
		u.cop.setMounted(false);
		u.waiting = true;
		logState(target.getName(), u, "parked", carAt);
	}

	/* Plain arithmetic: Location.distance throws on a null world. */
	private static double gap(Location a, Location b) {
		double dx = a.getX() - b.getX();
		double dy = a.getY() - b.getY();
		double dz = a.getZ() - b.getZ();
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** The suspect sits in a gadget car; his trail stays fresh for {@link #DRIVING_MS} after he has left it. */
	private static boolean drives(Player target, NpcCars api) {
		Entity seat = target.getVehicle();
		return seat != null && api.factsOf(seat).isPresent();
	}

	/**
	 * Puts the first eligible pursuing cop of this chase into a new police car 32 blocks back on the trail; none while the
	 * suspect sits in no gadget car: there is nothing to chase by car, and the attempt would be spent on it.
	 */
	private void convert(Player target, CopGroup group, PoliceCarSettings s, NpcCars api, long now) {
		if (levelOf.applyAsInt(target) < s.minLevel() || !drives(target, api)) {
			return;
		}
		CarTrail trail = trails.get(target.getUniqueId());
		if (trail == null || now - trail.lastAt() > DRIVING_MS || !group.getSquad().hasFreshSighting()
		    || unitsOf(target.getUniqueId()).size() >= s.maxPerChase()) {
			return;
		}
		long seenUntil = now - group.getSquad().millisSinceSighting();
		CarTrail.Point p = trail.behind(target.getLocation(), LEAD, l -> !spawns.watched(l));
		if (p == null) {
			return;
		}
		List<Location> ahead = trail.path(p.time(), seenUntil, 1);
		if (ahead.isEmpty()) {
			return;
		}
		Location spot = p.at();
		for (Unit o : unitsOf(target.getUniqueId())) {
			Location oAt = o.car.isValid() ? o.car.getLocation() : null;
			if (oAt != null && oAt.getWorld() != null && oAt.getWorld().equals(spot.getWorld()) && gap(oAt, spot) < FOLLOW_GAP) {
				return;
			}
			if (oAt != null && !o.waiting && p.time() >= o.cursor && oAt.getWorld() != null && oAt.getWorld().equals(spot.getWorld())
			    && gap(oAt, spot) < SPAWN_CLEAR) {
				return;
			}
		}
		// A freed car blocks the spawn: near the spot or on the stretch of trail ahead of it (T-1135). Not counted in the cap.
		List<Location> blockers = freedBlockers();
		List<Location> stretch = null;
		for (Location f : blockers) {
			if (!f.getWorld().equals(spot.getWorld())) {
				continue;
			}
			if (gap(f, spot) < FOLLOW_GAP) {
				return;
			}
			if (stretch == null) {
				stretch = trail.path(p.time() - 1, Long.MAX_VALUE, CarTrail.SIZE);
			}
			if (stretch.stream().anyMatch(l -> f.getWorld().equals(l.getWorld()) && gap(l, f) < FOLLOW_GAP)) {
				return;
			}
		}
		for (CopNpc cop : new ArrayList<>(group.getCops())) {
			LivingEntity body = cop.getEntity();
			if (!cop.isValid() || cop.isMounted() || horseOf.test(cop) || tried.contains(cop) || handlerOf.test(cop)
			    || (cop.getCurrentState() != CopState.PURSUING && cop.getCurrentState() != CopState.COMBAT)
			    || body == null || body.getWorld() == null || spawns.watched(body.getLocation())) {
				continue;
			}
			attempt(target, group, cop, body, s, api, p, ahead.get(0), now);
			return;
		}
	}

	/** The one conversion attempt a cop ever gets: success or not, he is never tried again. */
	private void attempt(Player target, CopGroup group, CopNpc cop, LivingEntity body, PoliceCarSettings s, NpcCars api,
	                     CarTrail.Point p, Location next, long now) {
		tried.add(cop);
		Location at = p.at();
		at.setDirection(next.toVector().subtract(at.toVector()));
		String           type = s.carType();
		Optional<Entity> made = api.spawn(type, at, POLICE);
		if (made.isEmpty()) {
			// a server that kept an old cars.yml has no police_cruiser: the police still get a car
			String fallback = PoliceCarSettings.DEFAULT.carType();
			if (!type.equals(fallback)) {
				made = api.spawn(fallback, at, POLICE);
			}
			if (unknownTypes.add(type)) {
				if (made.isPresent()) {
					log.warn("Police cars: unknown Car_Type '{}', sending {} instead", type, fallback);
				} else {
					log.warn("Police cars: unknown Car_Type '{}', no police cars", type);
				}
			}
			if (made.isEmpty()) {
				return;
			}
		}
		Entity car = made.get();
		body.teleport(car.getLocation());
		cop.stopNavigation();
		Unit unit = new Unit(target.getUniqueId(), target.getName(), cop, group, cop.getNpc().getId(), body.getEntityId(), car,
		                     p.time(), now, car.getLocation());
		if (!api.seat(car, body)) {
			uncrew(unit, true, api);
			return;
		}
		cop.setMounted(true);
		units.add(unit);
		logState(target.getName(), unit, "spawned", car.getLocation());
		if (calls != null) {
			// convert let him through while he drives; when the line is due he must still do so
			calls.pursuit(target, group, cop, car.getLocation(),
			              () -> units.contains(unit) && !unit.waiting && drives(target, api));
		}
		// drive off now: waiting for the next AI tick gives a suspect at full speed another 8 blocks
		step(unit, target, group, api, now);
	}

	/** {@code CarMoveEvent}: samples the suspect's tyre trail while he has a cop group. */
	public void onCarMove(Player driver, Location to) {
		UUID id = driver.getUniqueId();
		if (copManager.groupOf(id) == null) {
			return;
		}
		trails.computeIfAbsent(id, k -> new CarTrail()).sample(to, clock.getAsLong());
	}

	/** {@code CopDeathEvent}: a driver or waiting cop died; his car is freed (never removed here). */
	public void onDriverDeath(CopNpc cop) {
		Optional<NpcCars> api = cars.get();
		if (api.isEmpty()) {
			return;
		}
		for (Unit u : new ArrayList<>(units)) {
			if (u.cop == cop) {
				free(u, api.get());
			}
		}
	}

	/** The car of a dead cop: a DRIVEN car is parked and its flag cleared, a WAITING car is left as it stands. */
	private void free(Unit u, NpcCars api) {
		units.remove(u);
		Location at = u.car.getLocation();
		if (!u.waiting) {
			api.park(u.car);
			u.cop.setMounted(false);
		}
		crewless.add(new Crewless(u, clock.getAsLong()));
		logState(u.targetName, u, "freed", at);
	}

	/** The thief in a car: a live, valid real player without NPC metadata; a dead or dying body or a seated NPC is not one. */
	private static @Nullable Player thiefOf(Entity car) {
		for (Entity e : car.getPassengers()) {
			if (e instanceof Player p && !p.hasMetadata("NPC") && !p.isDead() && p.isValid()) {
				return p;
			}
		}
		return null;
	}

	/** Quit: drops the player's trail. */
	public void forget(UUID playerId) {
		trails.remove(playerId);
	}

	/** Starts the 1 Hz sweep; idempotent. */
	public void start() {
		if (started) {
			return;
		}
		started = true;
		plugin.getServer().getScheduler().runTaskTimer(plugin, this::sweep, SWEEP_TICKS, SWEEP_TICKS);
	}

	/** The 1 Hz sweep: ends units whose chase is over or whose car or rider is gone, tends the crewless cars, drops the trails of groupless players. */
	private void sweep() {
		Optional<NpcCars> api = cars.get();
		if (api.isPresent()) {
			// first, so that a removal that fails below waits for the next sweep
			for (Crewless c : new ArrayList<>(crewless)) {
				tend(c, api.get());
			}
			for (Unit u : new ArrayList<>(units)) {
				if (u.waiting && thiefOf(u.car) != null) {
					units.remove(u);
					uncrew(u, false, api.get());
				} else if (chaseOver(u.targetId, u.group)) {
					release(u, true, "abandoned", api.get());
				} else {
					cleanup(u, api.get());
				}
			}
		}
		trails.keySet().removeIf(id -> copManager.groupOf(id) == null);
	}

	/**
	 * The chase a car belongs to has ended: he is offline, his squad is gone or another one, or he is not wanted any more.
	 * The cops who search for him after an escape still chase him; those walking home after any other end do not.
	 */
	private boolean chaseOver(UUID targetId, CopGroup group) {
		Player target = plugin.getServer().getPlayer(targetId);
		return target == null || !target.isOnline() || copManager.groupOf(targetId) != group
		       || (levelOf.applyAsInt(target) <= 0 && !copManager.isSearching(targetId));
	}

	/**
	 * One look at a crewless car. A player in it takes it and stops its clock. With nobody in it, it is removed once it is
	 * due, lost with its chunk, left for Free_Car_Seconds or, unless a player took it, once its chase is over. It is
	 * forgotten only when the gadget module holds it no longer; until then the next sweep tries again.
	 */
	private void tend(Crewless c, NpcCars api) {
		long    now   = clock.getAsLong();
		boolean valid = c.car.isValid();
		Player  thief = valid ? thiefOf(c.car) : null;
		if (thief != null) {
			if (!c.taken) {
				logState(thief.getName(), c.copId, c.bodyId, c.car, "stolen", c.car.getLocation());
			}
			c.taken = true;
			c.due   = false;
			c.since = now;
			return;
		}
		boolean expired = !c.due && now - c.since >= provider.get().getPoliceCarSettings().freeCarSeconds() * 1000L;
		if (!c.due && valid && !expired && (c.taken || !chaseOver(c.targetId, c.group))) {
			return;
		}
		Location at = c.car.getLocation();
		api.remove(c.car);
		if (api.factsOf(c.car).isPresent()) {
			return;
		}
		crewless.remove(c);
		if (!c.due && valid) {
			logState(c.targetName, c.copId, c.bodyId, c.car, expired ? "expired" : "abandoned", at);
		}
	}

	/** Shutdown/reload hook: every car removed, state cleared but for a car a player sits in; the sweep task keeps running. */
	public void endAll() {
		Optional<NpcCars> api = cars.get();
		if (api.isPresent()) {
			for (Unit u : new ArrayList<>(units)) {
				release(u, true, "abandoned", api.get());
			}
			for (Crewless c : new ArrayList<>(crewless)) {
				c.due = true;
				tend(c, api.get());
			}
		} else {
			// no gadget module, no cars: it took every one of them with it
			crewless.clear();
		}
		units.clear();
		tried.clear();
		trails.clear();
	}

	/** This target's police cars only: another wanted player's tick never touches them. */
	private List<Unit> unitsOf(UUID targetId) {
		List<Unit> out = new ArrayList<>();
		for (Unit u : units) {
			if (u.targetId.equals(targetId)) {
				out.add(u);
			}
		}
		return out;
	}

	private static void logState(String targetName, Unit unit, String state, Location at) {
		logState(targetName, unit.copId, unit.bodyId, unit.car, state, at);
	}

	private static void logState(String targetName, int copId, int bodyId, Entity car, String state, Location at) {
		log.debug("POLICE_CAR {} cop={} car={} body={} state={} at={},{},{}", targetName, copId,
		          car.getEntityId(), bodyId, state, at.getBlockX(), at.getBlockY(), at.getBlockZ());
	}
}
