package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import net.citizensnpcs.api.npc.NPC;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.PoliceCarSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.vehicle.CarFacts;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.logging.Logger;
import org.luckyraven.keystone.npc.NpcSquad;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Shared mocks of the police-car tests (0.23.1 lane C3a). One chase: a wanted player "Runner" (level 2) in his group,
 * one PURSUING ring cop standing at x=10, an injected ms clock, an {@code NpcCars} mock that hands out mocked car
 * entities and records every call, and a log capture. The unit is ALWAYS built through the public constructor
 * (T-1055: a dropped {@code handlerOf}/{@code horseOf} must turn a test red).
 *
 * <p>The contract the tests pin: every Bukkit call goes through {@code plugin.getServer()} (never a {@code Bukkit}
 * static); the 1 Hz sweep is the runnable handed to {@code runTaskTimer(plugin, r, 20, 20)}; settings, the cars lookup
 * and the clock are read per use.
 *
 * <p>The standard scene ({@link #chase()}): the target drives along +x on y=64, z=0 from x=0 to x=60, a trail point
 * every 3 blocks and 200 ms apart (point i at x=3i, time T0+200i, i=1..20), so the clock ends at T0+4000 with the
 * target at x=60. The squad saw him {@link #sightedAgo} (1000) ms ago, so with the default 32-block lead the car is
 * spawned on point x=27 (time T0+1800) and may follow points up to x=45 (time T0+3000).
 */
final class PoliceCarFixture implements AutoCloseable {

	static final long T0 = 1_000_000L;

	/** One recorded {@code NpcCars.steer}. */
	record Steer(Entity car, boolean forward, List<Location> path) {

	}

	/** One recorded {@code NpcCars.spawn}. */
	record Spawn(String carId, Location at, UUID owner) {

	}

	/** Captures what {@link PoliceCarUnits} logs: every line at DEBUG and above, INFO and WARN lines apart. */
	static final class Log implements AutoCloseable {

		final List<String> lines    = new ArrayList<>();
		final List<String> infos    = new ArrayList<>();
		final List<String> warnings = new ArrayList<>();

		private final org.apache.logging.log4j.core.Logger logger;
		private final Level                                savedLevel;
		private final AbstractAppender                     capture;

		Log() {
			logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(PoliceCarUnits.class);
			savedLevel = logger.getLevel();
			capture    = new AbstractAppender("police-car-capture-" + System.nanoTime(), null, null, true) {
				@Override
				public void append(LogEvent event) {
					String message = event.getMessage().getFormattedMessage();
					lines.add(message);
					if (event.getLevel() == Level.INFO) {
						infos.add(message);
					}
					if (event.getLevel().isMoreSpecificThan(Level.WARN)) {
						warnings.add(message);
					}
				}
			};
			capture.start();
			Configurator.setLevel(logger.getName(), Level.DEBUG);
			logger.addAppender(capture);
		}

		/** The captured lines that match {@code regex} (whole line). */
		List<String> matching(String regex) {
			Pattern      pattern = Pattern.compile(regex);
			List<String> found   = new ArrayList<>();
			for (String line : lines) {
				if (pattern.matcher(line).matches()) {
					found.add(line);
				}
			}
			return found;
		}

		/** The POLICE_CAR lines whose state is {@code state}. */
		List<String> state(String state) {
			return matching("POLICE_CAR .* state=" + Pattern.quote(state) + " at=.*");
		}

		@Override
		public void close() {
			logger.removeAppender(capture);
			Configurator.setLevel(logger.getName(), savedLevel);
		}
	}

	final World             world      = mock(World.class);
	final JavaPlugin        plugin     = mock(JavaPlugin.class);
	final Server            server     = mock(Server.class);
	final BukkitScheduler   scheduler  = mock(BukkitScheduler.class);
	final BukkitTask        task       = mock(BukkitTask.class);
	final CopManager        copManager = mock(CopManager.class);
	final CopSpawnManager   spawns     = mock(CopSpawnManager.class);
	final CopConfigProvider provider   = mock(CopConfigProvider.class);
	final NpcCars           cars       = mock(NpcCars.class);
	final CopGroup          group      = mock(CopGroup.class);
	final NpcSquad          squad      = mock(NpcSquad.class);
	final Log               log        = new Log();

	final AtomicLong                         clock        = new AtomicLong(T0);
	final AtomicReference<PoliceCarSettings> settings     = new AtomicReference<>(PoliceCarSettings.DEFAULT);
	final AtomicInteger                      level        = new AtomicInteger(2);
	final AtomicBoolean                      carsPresent  = new AtomicBoolean(true);
	final AtomicInteger                      carsLookups  = new AtomicInteger();
	final AtomicBoolean                      seatWorks    = new AtomicBoolean(true);
	/** The gadget ejects the driver on park (the real park does). */
	final AtomicBoolean                      parkEjects   = new AtomicBoolean(true);
	final AtomicBoolean                      fresh        = new AtomicBoolean(true);
	/** What {@code squad.millisSinceSighting()} answers. */
	final AtomicLong                         sightedAgo   = new AtomicLong(1000L);
	/** What the {@code sees} seam answers: the cop in the police car sees the suspect himself. */
	final AtomicBoolean                      ownSight     = new AtomicBoolean();
	final AtomicBoolean                      targetOnline = new AtomicBoolean(true);
	final AtomicReference<CopGroup>          currentGroup = new AtomicReference<>(group);
	/** Car type ids {@code cars.spawn} answers empty for. */
	final Set<String>                        unknownTypes = new HashSet<>();
	/** X coordinates {@code spawns.watched(Location)} answers true for. */
	final Set<Double>                        watchedX     = new HashSet<>();
	/** Cops {@code handlerOf} answers true for (a dog handler, C-77). */
	final Set<CopNpc>                        handlers     = new HashSet<>();
	/** Cops {@code horseOf} answers true for (the mounted unit holds them, C-81). */
	final Set<CopNpc>                        horses       = new HashSet<>();
	final List<CopNpc>                       cops         = new ArrayList<>();
	final List<Spawn>                        spawnCalls   = new ArrayList<>();
	final List<Steer>                        steers       = new ArrayList<>();
	final List<Entity>                       carsMade     = new ArrayList<>();
	/** "steer" and "pause", in call order, for the F17 order assertion. */
	final List<String>                       events       = new ArrayList<>();

	final Map<Entity, Location[]>                    carAt     = new IdentityHashMap<>();
	final Map<Entity, AtomicBoolean>                 carValid  = new IdentityHashMap<>();
	/** The cars the gadget module still holds: in from {@code spawn}, out once {@code remove} really removed them. */
	final Set<Entity>                                carsHeld  = Collections.newSetFromMap(new IdentityHashMap<>());
	/** {@code cars.remove} fails (the car stays held and valid) while this is set. */
	final AtomicBoolean                              removeFails = new AtomicBoolean();
	final Map<CopNpc, Location[]>                    copLoc    = new HashMap<>();
	final Map<CopNpc, LivingEntity>                  copBody   = new HashMap<>();
	final Map<CopNpc, AtomicBoolean>                 copValid  = new HashMap<>();
	final Map<CopNpc, AtomicBoolean>                 copSeated = new HashMap<>();
	final Map<CopNpc, AtomicReference<CopState>>     copState  = new HashMap<>();
	final Map<CopNpc, AtomicReference<CopGroup>>     copGroup  = new HashMap<>();
	final Map<LivingEntity, AtomicReference<Entity>> vehicle   = new IdentityHashMap<>();
	/** What the wanted player sits in: a gadget car ({@code cars.factsOf} knows it) until a test sets another or null. */
	final AtomicReference<Entity>                    targetSeat = new AtomicReference<>(mock(Entity.class));

	Player   target;
	UUID     targetId;
	double[] targetPos = {0, 64, 0};
	private int nextId = 100;

	final PoliceCarUnits units;

	@SuppressWarnings({"unchecked", "rawtypes"})
	PoliceCarFixture() {
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when((java.util.Collection) server.getOnlinePlayers()).thenReturn(new ArrayList<>());
		when(scheduler.runTaskTimer(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(task);
		when(world.getName()).thenReturn("world");
		when(provider.getPoliceCarSettings()).thenAnswer(inv -> settings.get());
		when(provider.getVisibilityCheckDistance()).thenReturn(48.0);
		when(spawns.watched(any(Location.class))).thenAnswer(
				inv -> watchedX.contains(((Location) inv.getArgument(0)).getX()));
		target   = player("Runner");
		targetId = target.getUniqueId();
		carsHeld.add(targetSeat.get());
		when(cars.factsOf(any(Entity.class))).thenAnswer(
				inv -> carsHeld.contains((Entity) inv.getArgument(0)) ? Optional.of(new CarFacts("sports_car", "Sports Car", "red"))
				                                                      : Optional.empty());
		when(server.getPlayer(any(UUID.class))).thenAnswer(inv -> {
			UUID id = inv.getArgument(0);
			return id.equals(targetId) && targetOnline.get() ? target : null;
		});
		when(group.getTargetPlayerId()).thenReturn(targetId);
		when(group.getCops()).thenReturn(cops);
		when(group.getSquad()).thenReturn(squad);
		wireSquad(squad);
		when(copManager.groupOf(any(UUID.class))).thenAnswer(
				inv -> inv.getArgument(0).equals(targetId) ? currentGroup.get() : null);
		wireCars();
		cop(10, CopState.PURSUING);
		units = new PoliceCarUnits(plugin, () -> provider, copManager, spawns, p -> level.get(), clock::get, () -> {
			carsLookups.incrementAndGet();
			return carsPresent.get() ? Optional.of(cars) : Optional.empty();
		}, handlers::contains, horses::contains, (cop, player) -> ownSight.get());
	}

	private void wireSquad(NpcSquad s) {
		when(s.hasFreshSighting()).thenAnswer(inv -> fresh.get());
		when(s.millisSinceSighting()).thenAnswer(inv -> sightedAgo.get());
	}

	@SuppressWarnings("unchecked")
	private void wireCars() {
		when(cars.spawn(anyString(), any(Location.class), any(UUID.class))).thenAnswer(inv -> {
			String   id = inv.getArgument(0);
			Location at = ((Location) inv.getArgument(1)).clone();
			spawnCalls.add(new Spawn(id, at, inv.getArgument(2)));
			if (unknownTypes.contains(id)) {
				return Optional.empty();
			}
			return Optional.of(newCar(at));
		});
		when(cars.seat(any(Entity.class), any(LivingEntity.class))).thenAnswer(inv -> {
			if (!seatWorks.get()) {
				return false;
			}
			vehicle.get((LivingEntity) inv.getArgument(1)).set(inv.getArgument(0));
			return true;
		});
		doAnswer(inv -> {
			if (parkEjects.get()) {
				for (AtomicReference<Entity> v : vehicle.values()) {
					if (v.get() == inv.getArgument(0)) {
						v.set(null);
					}
				}
			}
			return null;
		}).when(cars).park(any(Entity.class));
		doAnswer(inv -> {
			Entity car = inv.getArgument(0);
			// as GadgetNpcCars does: refused, without a word, while a live real player sits in it
			if (removeFails.get() || car.getPassengers().stream().anyMatch(
					e -> e instanceof Player p && p.isValid() && !p.isDead() && !p.hasMetadata("NPC"))) {
				return null;
			}
			carsHeld.remove(car);
			AtomicBoolean valid = carValid.get(car);
			if (valid != null) {
				valid.set(false);
			}
			return null;
		}).when(cars).remove(any(Entity.class));
		doAnswer(inv -> {
			steers.add(new Steer(inv.getArgument(0), inv.getArgument(1),
			                     new ArrayList<>((List<Location>) inv.getArgument(2))));
			events.add("steer");
			return null;
		}).when(cars).steer(any(Entity.class), anyBoolean(), anyList());
	}

	// -- players, cops, cars ------------------------------------------------------

	Player player(String name) {
		UUID   id     = UUID.randomUUID();
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn(name);
		when(player.isOnline()).thenAnswer(inv -> targetOnline.get());
		when(player.isValid()).thenReturn(true);
		when(player.getWorld()).thenReturn(world);
		when(player.getVehicle()).thenAnswer(inv -> targetSeat.get());
		when(player.getLocation()).thenAnswer(inv -> new Location(world, targetPos[0], targetPos[1], targetPos[2]));
		return player;
	}

	/** A second chase group (another squad, no cops), for "the group changed". */
	CopGroup newGroup() {
		CopGroup g = mock(CopGroup.class);
		NpcSquad s = mock(NpcSquad.class);
		wireSquad(s);
		when(g.getTargetPlayerId()).thenReturn(targetId);
		when(g.getCops()).thenReturn(new ArrayList<>());
		when(g.getSquad()).thenReturn(s);
		return g;
	}

	/** A cop of {@link #group}, standing at (x, 64, 0) in {@code state}, on foot. */
	CopNpc cop(double x, CopState state) {
		CopNpc                    cop    = mock(CopNpc.class);
		Location[]                at     = {new Location(world, x, 64, 0)};
		AtomicBoolean             valid  = new AtomicBoolean(true);
		AtomicBoolean             seated = new AtomicBoolean();
		AtomicReference<CopState> st     = new AtomicReference<>(state);
		AtomicReference<CopGroup> grp    = new AtomicReference<>(group);
		AtomicReference<Entity>   veh    = new AtomicReference<>();
		LivingEntity              body   = mock(LivingEntity.class);
		NPC                       npc    = mock(NPC.class);
		int                       copId  = nextId++;
		when(npc.getId()).thenReturn(copId);
		when(body.getWorld()).thenAnswer(inv -> at[0].getWorld());
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.getEntityId()).thenReturn(5000 + copId);
		when(body.getLocation()).thenAnswer(inv -> at[0].clone());
		when(body.getVehicle()).thenAnswer(inv -> veh.get());
		when(body.teleport(any(Location.class))).thenAnswer(inv -> {
			at[0] = ((Location) inv.getArgument(0)).clone();
			return true;
		});
		when(cop.getEntity()).thenAnswer(inv -> valid.get() ? body : null);
		when(cop.getNpc()).thenReturn(npc);
		when(cop.isValid()).thenAnswer(inv -> valid.get());
		when(cop.getCurrentState()).thenAnswer(inv -> st.get());
		when(cop.getGroup()).thenAnswer(inv -> grp.get());
		when(cop.getTargetPlayerId()).thenReturn(targetId);
		when(cop.getSpawnLocation()).thenAnswer(inv -> at[0].clone());
		when(cop.isMounted()).thenAnswer(inv -> seated.get());
		doAnswer(inv -> {
			seated.set(inv.getArgument(0));
			return null;
		}).when(cop).setMounted(anyBoolean());
		doAnswer(inv -> {
			events.add("pause");
			return null;
		}).when(cop).pauseNavigation();
		copLoc.put(cop, at);
		copBody.put(cop, body);
		copValid.put(cop, valid);
		copSeated.put(cop, seated);
		copState.put(cop, st);
		copGroup.put(cop, grp);
		vehicle.put(body, veh);
		cops.add(cop);
		return cop;
	}

	CopNpc rider() {
		return cops.get(0);
	}

	LivingEntity body(CopNpc cop) {
		return copBody.get(cop);
	}

	int npcId(CopNpc cop) {
		return cop.getNpc().getId();
	}

	void setState(CopNpc cop, CopState state) {
		copState.get(cop).set(state);
	}

	void invalidate(CopNpc cop) {
		copValid.get(cop).set(false);
	}

	/** {@code body.getVehicle()} of the cop answers {@code entity} from now on. */
	void setVehicle(CopNpc cop, Entity entity) {
		vehicle.get(copBody.get(cop)).set(entity);
	}

	Entity newCar(Location at) {
		Entity        car   = mock(Entity.class);
		Location[]    pos   = {at.clone()};
		AtomicBoolean valid = new AtomicBoolean(true);
		when(car.getLocation()).thenAnswer(inv -> pos[0].clone());
		when(car.getWorld()).thenAnswer(inv -> pos[0].getWorld());
		when(car.isValid()).thenAnswer(inv -> valid.get());
		when(car.getEntityId()).thenReturn(9000 + carsMade.size());
		when(car.getUniqueId()).thenReturn(UUID.randomUUID());
		carAt.put(car, pos);
		carValid.put(car, valid);
		carsHeld.add(car);
		carsMade.add(car);
		return car;
	}

	/** The newest car {@code NpcCars.spawn} made. */
	Entity car() {
		return carsMade.get(carsMade.size() - 1);
	}

	/** The car now stands at x (same y, z, world). */
	void carTo(Entity car, double x) {
		Location l = carAt.get(car)[0];
		carAt.get(car)[0] = new Location(l.getWorld(), x, l.getY(), l.getZ());
	}

	/** The car now stands in no world at all. */
	void carToNullWorld(Entity car) {
		Location l = carAt.get(car)[0];
		carAt.get(car)[0] = new Location(null, l.getX(), l.getY(), l.getZ());
	}

	/** {@code car.getPassengers()} answers {@code who} from now on (C3b: thief detection). */
	void passengers(Entity car, Entity... who) {
		when(car.getPassengers()).thenReturn(List.of(who));
	}

	/** A live, valid real player (no NPC metadata): the thief of a freed or waiting car. */
	Player thief(String name) {
		return player(name);
	}

	/** A Citizens player-type NPC body: a Player WITH the "NPC" metadata. */
	Player npcPlayer(String name) {
		Player p = player(name);
		when(p.hasMetadata("NPC")).thenReturn(true);
		return p;
	}

	/** A dying Citizens-style body: a Player without NPC metadata that is dead and no longer valid (design 14 #3). */
	Player dyingPlayer(String name) {
		Player p = player(name);
		when(p.isDead()).thenReturn(true);
		when(p.isValid()).thenReturn(false);
		return p;
	}

	/** A Player that is dead but still valid (W5 conjunct: the {@code isDead} test alone must exclude him). */
	Player deadValidPlayer(String name) {
		Player p = player(name);
		when(p.isDead()).thenReturn(true);
		return p;
	}

	/** A Player that is alive but no longer valid (W5 conjunct: the {@code isValid} test alone must exclude him). */
	Player invalidLivePlayer(String name) {
		Player p = player(name);
		when(p.isValid()).thenReturn(false);
		return p;
	}

	Steer lastSteer() {
		return steers.get(steers.size() - 1);
	}

	// -- driving -------------------------------------------------------------------

	/** The target drives along +x to x1, one trail point per 3 blocks, {@code dt} ms apart, from the current clock. */
	void driveTo(double x1, long dt) {
		double x = targetPos[0];
		while (x < x1) {
			x = Math.min(x + 3.0, x1);
			clock.addAndGet(dt);
			targetPos[0] = x;
			units.onCarMove(target, new Location(world, x, 64, 0));
		}
	}

	/** The standard scene: see the class comment. */
	void chase() {
		driveTo(60, 200);
	}

	/** The standard scene, one tick (the conversion tick); returns the new car. {@link #steers} starts empty after it. */
	Entity convert() {
		chase();
		tick();
		steers.clear();
		events.clear();
		return car();
	}

	/** The target crawls at x: a car move too short to be a new trail point that keeps him "driving". */
	void creep(double x) {
		units.onCarMove(target, new Location(world, x, 64, 0));
	}

	void advance(long ms) {
		clock.addAndGet(ms);
	}

	/** One AI tick of the wanted player's chase. */
	void tick() {
		units.tick(target, currentGroup.get());
	}

	/** The 1 Hz sweep: the runnable {@code start()} schedules. */
	Runnable sweepTask() {
		ArgumentCaptor<Runnable> r = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskTimer(eq(plugin), r.capture(), eq(20L), eq(20L));
		return r.getValue();
	}

	/** Starts the sweep and runs it once. */
	void sweep() {
		units.start();
		sweepTask().run();
	}

	@Override
	public void close() {
		log.close();
	}
}
