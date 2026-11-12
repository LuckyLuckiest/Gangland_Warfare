package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.civilians.npc.combat.DownedTargetFilter;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopRole;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.npc.NpcFanPlacement;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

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
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Shared mocks of the K9 controller tests. One chase: a wanted player (the target, default at x=30), his group with a
 * squad, one PURSUING cop at x=0 (the handler-to-be), an injected ms clock, a dog-body factory that hands out mocked
 * Citizens NPCs, and a dog builder that wraps each in a mocked {@link K9Dog} standing at the handler.
 * <p>
 * The contract the tests pin on {@link K9Controller}: everything Bukkit goes through {@code plugin.getServer()}
 * (players, online players, scheduler); distances are plain {@link Location} math from {@code getEntity().getLocation()};
 * the dog's body is made by {@code dogNpcs}, spawned by the controller and wrapped by {@code dogOf}.
 */
final class K9Fixture {

	static final long T0 = 100_000L;

	final World           world     = mock(World.class);
	final World           otherWorld = mock(World.class);
	final JavaPlugin      plugin    = mock(JavaPlugin.class);
	final Server          server    = mock(Server.class);
	final BukkitScheduler scheduler = mock(BukkitScheduler.class);
	final BukkitTask      task      = mock(BukkitTask.class);
	final CopManager      copManager = mock(CopManager.class);
	final CopSpawnManager spawns    = mock(CopSpawnManager.class);
	final CopRadio        radio     = mock(CopRadio.class);
	final NpcMarkManager  marks     = mock(NpcMarkManager.class);
	final DownedTargetFilter downed = mock(DownedTargetFilter.class);
	final CopConfigProvider provider = mock(CopConfigProvider.class);
	final NpcSquad        squad     = mock(NpcSquad.class);
	final CopGroup        group     = mock(CopGroup.class);

	final AtomicLong                  clock       = new AtomicLong(T0);
	final AtomicReference<K9Settings> settings    = new AtomicReference<>(K9Settings.DEFAULT);
	final AtomicInteger               level       = new AtomicInteger(3);
	/** What {@code squad.millisSinceSighting()} answers (0 = sighted right now: no TRACK). */
	final AtomicLong                  sightingAge = new AtomicLong(0);
	final AtomicBoolean               ceaseFire   = new AtomicBoolean();
	final AtomicBoolean               standoff    = new AtomicBoolean();
	final AtomicBoolean               searching   = new AtomicBoolean();
	final AtomicBoolean               downedTarget = new AtomicBoolean();
	final AtomicReference<CopGroup>   currentGroup = new AtomicReference<>(group);
	/** X coordinates {@code spawns.watched(Location)} answers true for. */
	final Set<Double>                 watchedX    = new HashSet<>();
	final List<Player>                online      = new ArrayList<>();
	final List<CopNpc>                cops        = new ArrayList<>();

	final Deque<Optional<NPC>> factoryQueue   = new ArrayDeque<>();
	final List<Location>       factoryCalls   = new ArrayList<>();
	final List<NPC>            dogNpcs        = new ArrayList<>();
	final List<K9Dog>          dogs           = new ArrayList<>();
	final List<Boolean>        spawnedAtBuild = new ArrayList<>();
	boolean                    spawnWorks     = true;

	final Map<K9Dog, double[]>     dogPos   = new HashMap<>();
	final Map<K9Dog, AtomicBoolean> dogValid = new HashMap<>();
	final Map<K9Dog, AtomicBoolean> dogCanAttack = new HashMap<>();
	final Map<K9Dog, LivingEntity> dogBody  = new HashMap<>();
	final Map<CopNpc, double[]>    copPos   = new HashMap<>();
	final Map<CopNpc, AtomicBoolean> copValid = new HashMap<>();
	final Map<CopNpc, AtomicReference<CopState>> copState = new HashMap<>();

	Player   target;
	UUID     targetId;
	double[] targetPos = {30, 64, 0};
	/** The world the target stands in; {@link #otherWorld} makes every distance to him a cross-world one. */
	final AtomicReference<World> targetWorld = new AtomicReference<>(world);
	/** Other chases (see {@link #chase}): the group {@code copManager.groupOf(id)} answers for their target. */
	final Map<UUID, CopGroup> otherGroups = new HashMap<>();
	final AtomicBoolean targetInWater = new AtomicBoolean();
	final AtomicBoolean targetInVehicle = new AtomicBoolean();
	final AtomicBoolean targetOnline = new AtomicBoolean(true);

	private int nextNpcId = 100;

	final K9Controller controller;

	@SuppressWarnings({"unchecked", "rawtypes"})
	K9Fixture() {
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when((Collection) server.getOnlinePlayers()).thenReturn(online);
		when(scheduler.runTaskTimer(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(task);
		when(world.getName()).thenReturn("world");
		when(otherWorld.getName()).thenReturn("nether");
		when(provider.getK9Settings()).thenAnswer(inv -> settings.get());

		target   = player("Bandit", targetPos, targetInWater, targetInVehicle, targetOnline, targetWorld);
		targetId = target.getUniqueId();
		when(server.getPlayer(any(UUID.class))).thenAnswer(inv -> {
			UUID id = inv.getArgument(0);
			if (id.equals(targetId)) return targetOnline.get() ? target : null;
			return online.stream().filter(p -> p.getUniqueId().equals(id)).findFirst().orElse(null);
		});
		online.add(target);

		when(group.getTargetPlayerId()).thenReturn(targetId);
		when(group.getCops()).thenReturn(cops);
		when(group.getSquad()).thenReturn(squad);
		when(group.isCeaseFire()).thenAnswer(inv -> ceaseFire.get());
		when(group.isStandoff(anyLong())).thenAnswer(inv -> standoff.get());
		when(squad.millisSinceSighting()).thenAnswer(inv -> sightingAge.get());
		when(squad.hasFreshSighting()).thenAnswer(inv -> sightingAge.get() <= 1_500L);
		when(copManager.groupOf(any(UUID.class))).thenAnswer(inv -> inv.getArgument(0).equals(targetId)
		                                                            ? currentGroup.get()
		                                                            : otherGroups.get((UUID) inv.getArgument(0)));
		when(copManager.isSearching(any(UUID.class))).thenAnswer(inv -> searching.get());
		when(copManager.fanOutToAttack(any(CopGroup.class), any(Location.class))).thenReturn(CopManager.FanOut.FIGHT);
		when(spawns.watched(any(Location.class))).thenAnswer(
				inv -> watchedX.contains(((Location) inv.getArgument(0)).getX()));
		when(downed.isAttackable(any(LivingEntity.class))).thenAnswer(inv -> !downedTarget.get());
		when(radio.now()).thenAnswer(inv -> clock.get());
		when(radio.sayAs(any(CopGroup.class), any(CopNpc.class), anyString(), any())).thenReturn(true);
		when(radio.compassWord(any(Location.class), any(Location.class))).thenReturn("north");

		cop(0, CopState.PURSUING);

		controller = new K9Controller(plugin, () -> provider, copManager, spawns, radio, marks, downed,
		                              p -> level.get(), clock::get, this::nextDogNpc, this::buildDog);
	}

	// ── players, cops, dogs ──────────────────────────────────────────────────

	Player player(String name, double[] pos, AtomicBoolean inWater, AtomicBoolean inVehicle, AtomicBoolean isOnline,
	              AtomicReference<World> inWorld) {
		UUID   id     = UUID.randomUUID();
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn(name);
		when(player.isOnline()).thenAnswer(inv -> isOnline.get());
		when(player.isValid()).thenReturn(true);
		when(player.isDead()).thenReturn(false);
		when(player.isInWater()).thenAnswer(inv -> inWater.get());
		when(player.isInsideVehicle()).thenAnswer(inv -> inVehicle.get());
		when(player.getWorld()).thenAnswer(inv -> inWorld.get());
		when(player.getLocation()).thenAnswer(inv -> new Location(inWorld.get(), pos[0], pos[1], pos[2]));
		when(player.getEyeLocation()).thenAnswer(inv -> new Location(inWorld.get(), pos[0], pos[1] + 1.6, pos[2]));
		return player;
	}

	/** An online player with no group: the scent task must ignore him. */
	Player bystander() {
		Player p = player("Bystander", new double[]{5, 64, 5}, new AtomicBoolean(), new AtomicBoolean(),
		                  new AtomicBoolean(true), new AtomicReference<>(world));
		online.add(p);
		return p;
	}

	CopNpc cop(double x, CopState state) {
		return cop(x, state, group, cops);
	}

	/** A cop of {@code ofGroup}, added to {@code into} (that group's cop list). */
	CopNpc cop(double x, CopState state, CopGroup ofGroup, List<CopNpc> into) {
		CopNpc                    cop   = mock(CopNpc.class);
		double[]                  pos   = {x, 64, 0};
		AtomicBoolean             valid = new AtomicBoolean(true);
		AtomicReference<CopState> st    = new AtomicReference<>(state);
		LivingEntity              body  = mock(LivingEntity.class);
		NPC                       npc   = mock(NPC.class);
		when(npc.getId()).thenReturn(nextNpcId++);
		when(body.getWorld()).thenReturn(world);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.getLocation()).thenAnswer(inv -> new Location(world, pos[0], pos[1], pos[2]));
		// a despawned Citizens body has no entity: code that reads it after invalidate() must null-check
		when(cop.getEntity()).thenAnswer(inv -> valid.get() ? body : null);
		when(cop.getNpc()).thenReturn(npc);
		when(cop.isValid()).thenAnswer(inv -> valid.get());
		when(cop.isMarkedForRemoval()).thenReturn(false);
		when(cop.getCurrentState()).thenAnswer(inv -> st.get());
		when(cop.getRole()).thenReturn(null);
		when(cop.getGroup()).thenReturn(ofGroup);
		copPos.put(cop, pos);
		copValid.put(cop, valid);
		copState.put(cop, st);
		into.add(cop);
		return cop;
	}

	CopNpc handler() {
		return cops.get(0);
	}

	void setRole(CopNpc cop, boolean medic, boolean commander) {
		CopRole role = new CopRole("Role", "Role", NpcFanPlacement.ANY, null, null, 1.0, null, 0, 0.0, 1.0, 0, null, 0.0,
		                           0.0, medic, commander);
		when(cop.getRole()).thenReturn(role);
	}

	void setState(CopNpc cop, CopState state) {
		copState.get(cop).set(state);
	}

	void invalidate(CopNpc cop) {
		copValid.get(cop).set(false);
	}

	Optional<NPC> nextDogNpc(Location at) {
		factoryCalls.add(at.clone());
		Optional<NPC> queued = factoryQueue.poll();
		if (queued != null) return queued;
		return Optional.of(newNpc(spawnWorks));
	}

	/** A created, not yet spawned Citizens NPC whose {@code spawn} succeeds only when {@code spawns}. */
	NPC newNpc(boolean spawns) {
		NPC           npc     = mock(NPC.class);
		AtomicBoolean spawned = new AtomicBoolean();
		when(npc.getId()).thenReturn(nextNpcId++);
		when(npc.isSpawned()).thenAnswer(inv -> spawned.get());
		when(npc.spawn(any(Location.class))).thenAnswer(inv -> {
			if (spawns) spawned.set(true);
			return spawns;
		});
		dogNpcs.add(npc);
		return npc;
	}

	K9Dog buildDog(NPC npc, Location at) {
		spawnedAtBuild.add(npc.isSpawned());
		K9Dog         dog   = mock(K9Dog.class);
		double[]      pos   = {at.getX(), at.getY(), at.getZ()};
		AtomicBoolean valid = new AtomicBoolean(true);
		AtomicBoolean can   = new AtomicBoolean(true);
		LivingEntity  body  = mock(LivingEntity.class);
		when(body.getWorld()).thenReturn(world);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.getLocation()).thenAnswer(inv -> new Location(world, pos[0], pos[1], pos[2]));
		// a destroyed or vanished Citizens body has no entity and is not valid
		when(dog.getEntity()).thenAnswer(inv -> valid.get() ? body : null);
		doAnswer(inv -> {
			valid.set(false);
			return null;
		}).when(dog).destroy(any());
		when(dog.getNpc()).thenReturn(npc);
		when(dog.isValid()).thenAnswer(inv -> valid.get());
		when(dog.canAttack()).thenAnswer(inv -> can.get());
		when(dog.biteReach()).thenReturn(2.0);
		dogs.add(dog);
		dogPos.put(dog, pos);
		dogValid.put(dog, valid);
		dogCanAttack.put(dog, can);
		dogBody.put(dog, body);
		return dog;
	}

	K9Dog dog() {
		return dogs.get(dogs.size() - 1);
	}

	LivingEntity dogBody() {
		return dogBody.get(dog());
	}

	void moveDog(double x) {
		dogPos.get(dog())[0] = x;
	}

	void moveTarget(double x) {
		targetPos[0] = x;
	}

	/** The dog's body vanished with no death event: not valid, and no entity (a despawned Citizens body). */
	void dogInvalid() {
		dogValid.get(dog()).set(false);
	}

	// ── a second chase (per-player memory, isolation) ────────────────────────

	/** Another wanted player with his own group, squad and one PURSUING cop at {@code copX}; he stands 30 east of it. */
	final class Chase {

		final double[]     pos   = new double[3];
		final Player       player;
		final UUID         id;
		final CopGroup     group = mock(CopGroup.class);
		final NpcSquad     squad = mock(NpcSquad.class);
		final List<CopNpc> cops  = new ArrayList<>();
		final CopNpc       handler;

		Chase(String name, double copX) {
			pos[0] = copX + 30;
			pos[1] = 64;
			player = player(name, pos, new AtomicBoolean(), new AtomicBoolean(), new AtomicBoolean(true),
			                new AtomicReference<>(world));
			id     = player.getUniqueId();
			when(group.getTargetPlayerId()).thenReturn(id);
			when(group.getCops()).thenReturn(cops);
			when(group.getSquad()).thenReturn(squad);
			when(group.isCeaseFire()).thenReturn(false);
			when(group.isStandoff(anyLong())).thenReturn(false);
			when(squad.millisSinceSighting()).thenReturn(0L);
			when(squad.hasFreshSighting()).thenReturn(true);
			handler = cop(copX, CopState.PURSUING, group, cops);
			online.add(player);
			otherGroups.put(id, group);
		}

		/** The chase is over: his group is no longer registered. */
		void end() {
			otherGroups.remove(id);
		}

		/** Within Attack_Range of his handler and in the handler's sight. */
		void allowAttack() {
			pos[0] = copPos.get(handler)[0] + 10;
			when(handler.hasLineOfSight(player)).thenReturn(true);
		}
	}

	Chase chase(String name, double copX) {
		return new Chase(name, copX);
	}

	/** One AI tick of {@code chase}: its pair spawns. */
	K9Unit spawn(Chase chase) {
		controller.tick(chase.player, chase.group);
		K9Unit unit = controller.unitFor(chase.id);
		if (unit == null) throw new AssertionError("the pair of " + chase.player.getName() + " did not spawn");
		return unit;
	}

	/** A second group hunting the fixture's target (a new chase of the same player), over the fixture's cops. */
	CopGroup newGroupOfTarget() {
		CopGroup other = mock(CopGroup.class);
		when(other.getTargetPlayerId()).thenReturn(targetId);
		when(other.getCops()).thenReturn(cops);
		when(other.getSquad()).thenReturn(squad);
		when(other.isCeaseFire()).thenReturn(false);
		when(other.isStandoff(anyLong())).thenReturn(false);
		return other;
	}

	// ── driving the controller ───────────────────────────────────────────────

	void advance(long ms) {
		clock.addAndGet(ms);
	}

	/** {@code n} times: one second passes and the 1 Hz body runs. */
	void seconds(int n) {
		for (int i = 0; i < n; i++) {
			advance(1_000L);
			controller.second();
		}
	}

	void tick() {
		controller.tick(target, group);
	}

	/** One AI tick that spawns the pair (target and group as the fixture set them up). */
	K9Unit spawnPair() {
		tick();
		K9Unit unit = controller.unitFor(targetId);
		if (unit == null) throw new AssertionError("the pair did not spawn");
		return unit;
	}

	/** The target within Attack_Range of the handler and in the handler's sight; then one AI tick sends the dog. */
	K9Unit sendAttack() {
		K9Unit unit = spawnPair();
		allowAttack();
		tick();
		if (unit.state() != K9Unit.State.ATTACK) throw new AssertionError("not sent to attack: " + unit.state());
		return unit;
	}

	void allowAttack() {
		moveTarget(10);
		when(handler().hasLineOfSight(target)).thenReturn(true);
	}

	/** Four seconds of scent while the target walks x = 31..34, then the squad has not seen him for 6 s. */
	void recordScent(int samples) {
		for (int i = 1; i <= samples; i++) {
			moveTarget(30 + i);
			seconds(1);
		}
	}

	K9Unit sendTrack() {
		K9Unit unit = spawnPair();
		recordScent(4);
		sightingAge.set(6_000L);
		tick();
		if (unit.state() != K9Unit.State.TRACK) throw new AssertionError("not sent to track: " + unit.state());
		return unit;
	}

	/** An attack that ended (the target got into a vehicle): the pair is at RETURN. */
	K9Unit returning() {
		K9Unit unit = sendAttack();
		moveDog(10);
		targetInVehicle.set(true);
		tick();
		if (unit.state() != K9Unit.State.RETURN) throw new AssertionError("not returning: " + unit.state());
		targetInVehicle.set(false);
		return unit;
	}

	void said(String key, int times) {
		verify(radio, org.mockito.Mockito.times(times)).sayAs(eq(group), any(CopNpc.class), eq(key), any());
	}

	Location at(double x) {
		return new Location(world, x, 64, 0);
	}
}
