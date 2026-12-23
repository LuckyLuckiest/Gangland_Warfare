package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import net.citizensnpcs.api.npc.MetadataStore;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.HorseInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawner;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.crime.CrimeService;
import org.mockito.ArgumentCaptor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Shared mocks of the mounted-unit tests. One chase: a wanted player (the target at x=30, level 2), his group, one
 * fresh PURSUING ring cop at x=0 standing in open country (sky visible, no turf, nobody watching, no station spawner),
 * an injected ms clock and knock-off roll, a horse-body factory that hands out mocked Citizens NPCs, and a
 * {@code CopHorse} builder that wraps each in a mocked horse standing at the cop.
 *
 * <p>The contract the tests pin on {@link MountedUnits}: every Bukkit call goes through {@code plugin.getServer()}
 * or the cop's body world; the 1 Hz sweep is the runnable handed to {@code runTaskTimer(plugin, r, 20, 20)}; a
 * vanilla freed horse is made by {@code world.spawnEntity(loc, EntityType.HORSE)}.
 */
final class MountedFixture {

	static final long T0 = 100_000L;

	final World               world      = mock(World.class);
	final JavaPlugin          plugin     = mock(JavaPlugin.class);
	final Server              server     = mock(Server.class);
	final BukkitScheduler     scheduler  = mock(BukkitScheduler.class);
	final BukkitTask          task       = mock(BukkitTask.class);
	final CopManager          copManager = mock(CopManager.class);
	final CopSpawnManager     spawns     = mock(CopSpawnManager.class);
	final CrimeService        crimes     = mock(CrimeService.class);
	final CopConfigProvider   provider   = mock(CopConfigProvider.class);
	final CopGroup            group      = mock(CopGroup.class);

	final AtomicLong                        clock        = new AtomicLong(T0);
	final AtomicReference<MountedSettings>  settings     = new AtomicReference<>(MountedSettings.DEFAULT);
	final AtomicInteger                     level        = new AtomicInteger(2);
	/** What the next knock-off roll answers (0.99: never knocked off at the default 0.25). */
	final AtomicReference<Double>           roll         = new AtomicReference<>(0.99);
	/** How many knock-off rolls were drawn (R7: a cop off his horse draws none). */
	final AtomicInteger                     rolls        = new AtomicInteger();
	/** {@code world.getHighestBlockYAt}: 60 is below the cops (y 64), so the sky is visible. */
	final AtomicInteger                     highestY     = new AtomicInteger(60);
	final AtomicBoolean                     turfClaimed  = new AtomicBoolean();
	/** The suspect drives a gadget car. */
	final AtomicBoolean                     drivesCar    = new AtomicBoolean();
	final AtomicBoolean                     mountWorks   = new AtomicBoolean(true);
	final AtomicBoolean                     targetOnline = new AtomicBoolean(true);
	final AtomicReference<CopGroup>         currentGroup = new AtomicReference<>(group);
	/** X coordinates {@code spawns.watched(Location)} answers true for. */
	final Set<Double>                       watchedX     = new HashSet<>();
	final List<CopSpawner>                  spawners     = new ArrayList<>();
	/** Cops {@code K9Controller.isHandler} answers true for (C-77). */
	final Set<CopNpc>                       handlers     = new HashSet<>();
	final List<CopNpc>                      cops         = new ArrayList<>();
	/** What {@code NpcSupport.create(HORSE, ...)} answers, one entry per call; empty queue = a fresh NPC. */
	final Deque<Optional<NPC>>              factoryQueue = new ArrayDeque<>();
	int                                     factoryCalls;
	boolean                                 spawnWorks   = true;
	final List<NPC>                         horseNpcs    = new ArrayList<>();
	final Map<NPC, MetadataStore>           stores       = new HashMap<>();
	final List<CopHorse>                    horses       = new ArrayList<>();
	final Map<CopHorse, AtomicBoolean>      horseValid   = new HashMap<>();
	/** Where each horse body stands (x, y, z); starts at the cop's feet and only {@link #moveHorse} changes it. */
	final Map<CopHorse, double[]>           horsePos     = new HashMap<>();
	final Map<CopHorse, LivingEntity>       horseBody    = new HashMap<>();
	final List<Horse>                       freed        = new ArrayList<>();
	final Map<Horse, HorseInventory>        freedInv     = new HashMap<>();
	final List<NPC>                         dismounted   = new ArrayList<>();
	final List<NPC[]>                       mountCalls   = new ArrayList<>();

	final Map<CopNpc, double[]>                  copPos   = new HashMap<>();
	final Map<CopNpc, LivingEntity>              copBody  = new HashMap<>();
	final Map<CopNpc, AtomicBoolean>             copValid = new HashMap<>();
	final Map<CopNpc, AtomicBoolean>             copMount = new HashMap<>();
	final Map<CopNpc, AtomicReference<CopState>> copState = new HashMap<>();
	final Map<CopNpc, AtomicLong>                copBorn  = new HashMap<>();
	final Map<CopNpc, AtomicReference<CopGroup>> copGroup = new HashMap<>();

	Player   target;
	UUID     targetId;
	double[] targetPos = {30, 64, 0};
	private int nextId = 100;

	final MountedUnits units;

	@SuppressWarnings({"unchecked", "rawtypes"})
	MountedFixture() {
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when((Collection) server.getOnlinePlayers()).thenReturn(new ArrayList<>());
		when(scheduler.runTaskTimer(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(task);
		when(world.getName()).thenReturn("world");
		when(world.getHighestBlockYAt(anyInt(), anyInt())).thenAnswer(inv -> highestY.get());
		when(world.spawnEntity(any(Location.class), eq(EntityType.HORSE))).thenAnswer(inv -> newFreedHorse());
		when(provider.getMountedSettings()).thenAnswer(inv -> settings.get());
		when(provider.getSpawnerPreferenceRadius()).thenReturn(80.0);
		when(provider.getVisibilityCheckDistance()).thenReturn(48.0);
		when(spawns.getSpawners()).thenReturn((List) spawners);
		when(spawns.watched(any(Location.class))).thenAnswer(
				inv -> watchedX.contains(((Location) inv.getArgument(0)).getX()));
		target   = player("Bandit");
		targetId = target.getUniqueId();
		when(server.getPlayer(any(UUID.class))).thenAnswer(inv -> {
			UUID id = inv.getArgument(0);
			return id.equals(targetId) && targetOnline.get() ? target : null;
		});
		when(group.getTargetPlayerId()).thenReturn(targetId);
		when(group.getCops()).thenReturn(cops);
		when(copManager.groupOf(any(UUID.class))).thenAnswer(
				inv -> inv.getArgument(0).equals(targetId) ? currentGroup.get() : null);
		cop(0, CopState.PURSUING);
		units = new MountedUnits(plugin, () -> provider, copManager, spawns, crimes, p -> level.get(),
		                         location -> turfClaimed.get(), clock::get, () -> {
			                         rolls.incrementAndGet();
			                         return roll.get();
			                         }, this::nextHorseNpc,
		                         this::mount, dismounted::add, this::buildHorse, handlers::contains,
		                         player -> drivesCar.get());
	}

	// ── players, cops, horses ────────────────────────────────────────────────

	Player player(String name) {
		UUID   id     = UUID.randomUUID();
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn(name);
		when(player.isOnline()).thenAnswer(inv -> targetOnline.get());
		when(player.isValid()).thenReturn(true);
		when(player.getWorld()).thenReturn(world);
		when(player.getLocation()).thenAnswer(inv -> new Location(world, targetPos[0], targetPos[1], targetPos[2]));
		return player;
	}

	/** A FRESH cop (spawned 200 ms ago) of {@link #group}, standing at (x, 64, 0), on the ring (his spawn spot is where he stands). */
	CopNpc cop(double x, CopState state) {
		CopNpc                    cop   = mock(CopNpc.class);
		double[]                  pos   = {x, 64, 0};
		AtomicBoolean             valid = new AtomicBoolean(true);
		AtomicBoolean             seated = new AtomicBoolean();
		AtomicReference<CopState> st    = new AtomicReference<>(state);
		AtomicLong                born  = new AtomicLong(T0 - 200);
		AtomicReference<CopGroup> grp   = new AtomicReference<>(group);
		LivingEntity              body  = mock(LivingEntity.class);
		NPC                       npc   = mock(NPC.class);
		when(npc.getId()).thenReturn(nextId++);
		when(body.getWorld()).thenReturn(world);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.getLocation()).thenAnswer(inv -> new Location(world, pos[0], pos[1], pos[2]));
		when(cop.getEntity()).thenAnswer(inv -> valid.get() ? body : null);
		when(cop.getNpc()).thenReturn(npc);
		when(cop.isValid()).thenAnswer(inv -> valid.get());
		when(cop.getCurrentState()).thenAnswer(inv -> st.get());
		when(cop.getRole()).thenReturn(null);
		when(cop.getGroup()).thenAnswer(inv -> grp.get());
		when(cop.getTargetPlayerId()).thenReturn(targetId);
		when(cop.getSpawnedAt()).thenAnswer(inv -> born.get());
		when(cop.getSpawnLocation()).thenAnswer(inv -> new Location(world, pos[0], pos[1], pos[2]));
		when(cop.isMounted()).thenAnswer(inv -> seated.get());
		doAnswer(inv -> {
			seated.set(inv.getArgument(0));
			return null;
		}).when(cop).setMounted(anyBoolean());
		copPos.put(cop, pos);
		copBody.put(cop, body);
		copValid.put(cop, valid);
		copMount.put(cop, seated);
		copState.put(cop, st);
		copBorn.put(cop, born);
		copGroup.put(cop, grp);
		cops.add(cop);
		return cop;
	}

	CopNpc rider() {
		return cops.get(0);
	}

	void setState(CopNpc cop, CopState state) {
		copState.get(cop).set(state);
	}

	void invalidate(CopNpc cop) {
		copValid.get(cop).set(false);
	}

	/** The cop was spawned {@code ms} ago on the injected clock. */
	void spawnedAgo(CopNpc cop, long ms) {
		copBorn.get(cop).set(clock.get() - ms);
	}

	/** A station spawner (assigned to station 1) at (x, 64, 0). */
	void stationSpawnerAt(double x) {
		CopSpawner spawner = mock(CopSpawner.class);
		when(spawner.getLocation()).thenReturn(new Location(world, x, 64, 0));
		when(spawner.getStationId()).thenReturn(1);
		spawners.add(spawner);
	}

	Optional<NPC> nextHorseNpc() {
		factoryCalls++;
		Optional<NPC> queued = factoryQueue.poll();
		if (queued != null) return queued;
		return Optional.of(newNpc(spawnWorks));
	}

	/** A created, not yet spawned Citizens NPC whose {@code spawn} succeeds only when {@code spawns}. */
	NPC newNpc(boolean spawns) {
		NPC           npc     = mock(NPC.class);
		AtomicBoolean spawned = new AtomicBoolean();
		MetadataStore store   = mock(MetadataStore.class);
		when(npc.data()).thenReturn(store);
		stores.put(npc, store);
		when(npc.getId()).thenReturn(nextId++);
		when(npc.isSpawned()).thenAnswer(inv -> spawned.get());
		when(npc.spawn(any(Location.class))).thenAnswer(inv -> {
			if (spawns) spawned.set(true);
			return spawns;
		});
		horseNpcs.add(npc);
		return npc;
	}

	boolean mount(NPC rider, NPC carrier) {
		mountCalls.add(new NPC[]{rider, carrier});
		return mountWorks.get();
	}

	CopHorse buildHorse(NPC npc, Location at) {
		CopHorse      horse = mock(CopHorse.class);
		when(horse.canSee(any(org.bukkit.entity.LivingEntity.class), org.mockito.ArgumentMatchers.anyDouble())).thenReturn(true); // default: the horse sees its target; T-1069 tests stub false
		AtomicBoolean valid = new AtomicBoolean(true);
		LivingEntity  body  = mock(LivingEntity.class);
		double[]      pos   = {at.getX(), at.getY(), at.getZ()};
		when(body.getWorld()).thenReturn(world);
		when(body.getLocation()).thenAnswer(inv -> new Location(world, pos[0], pos[1], pos[2]));
		when(horse.getNpc()).thenReturn(npc);
		when(horse.getEntity()).thenAnswer(inv -> valid.get() ? body : null);
		when(horse.isValid()).thenAnswer(inv -> valid.get());
		// the real CopHorse.destroy() (AbstractNpc) destroys its Citizens NPC too
		doAnswer(inv -> {
			valid.set(false);
			npc.destroy();
			return null;
		}).when(horse).destroy();
		horses.add(horse);
		horseValid.put(horse, valid);
		horsePos.put(horse, pos);
		horseBody.put(horse, body);
		return horse;
	}

	Horse newFreedHorse() {
		Horse          horse = mock(Horse.class);
		HorseInventory inv   = mock(HorseInventory.class);
		when(horse.getUniqueId()).thenReturn(UUID.randomUUID());
		when(horse.getWorld()).thenReturn(world);
		when(horse.getLocation()).thenReturn(new Location(world, 1, 64, 0));
		when(horse.isValid()).thenReturn(true);
		when(horse.isDead()).thenReturn(false);
		when(horse.getInventory()).thenReturn(inv);
		when(horse.getPassengers()).thenReturn(new ArrayList<>());
		freed.add(horse);
		freedInv.put(horse, inv);
		return horse;
	}

	// ── driving ──────────────────────────────────────────────────────────────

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

	/** Mounts the first cop (one tick) and returns his horse wrapper. */
	CopHorse mounted() {
		tick();
		return horses.get(horses.size() - 1);
	}

	/** Mounts the first cop, then the death is signalled ({@code CopDeathEvent}) and his body goes: the horse is freed. Returns the vanilla horse. */
	Horse knockOffByDeath() {
		mounted();
		units.onRiderDeath(rider());
		invalidate(rider());
		return freed.get(freed.size() - 1);
	}

	/** The horse body now stands at x (same y and z): the probe's "the horse is making progress". */
	void moveHorse(CopHorse horse, double x) {
		horsePos.get(horse)[0] = x;
	}

	/** {@code n} simulated seconds: each advances the clock one second, ticks the AI hook and runs the sweep (started by an earlier {@link #sweep}). */
	void runSeconds(int n) {
		Runnable sweep = sweepTask();
		for (int i = 0; i < n; i++) {
			advanceSeconds(1);
			tick();
			sweep.run();
		}
	}

	void advanceSeconds(long seconds) {
		clock.addAndGet(seconds * 1000L);
	}
}
