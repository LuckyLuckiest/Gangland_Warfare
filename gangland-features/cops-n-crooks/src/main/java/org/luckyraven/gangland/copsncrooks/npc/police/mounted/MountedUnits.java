package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import lombok.CustomLog;
import net.citizensnpcs.api.npc.NPC;
import com.cryptomorin.xseries.XMaterial;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawner;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.npc.NpcSupport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Mounted units (0.23.0, DESIGN-k9-carrier section 3): ring-dispatched cops in open country ride Citizens horses,
 * a rider knocked off frees a vanilla horse that is a {@code Horse_Theft} for whoever rides it. An AI-tick hook
 * ({@link #tick}) converts, drives and cleans up; a 1 Hz sweep ({@link #start}) owns rider death and the freed horses.
 *
 * <p>Seams (every Bukkit/Citizens static goes through one): {@code horseNpcs} makes the HORSE body
 * ({@code NpcSupport.create(HORSE, "Police Horse")}, creates only), {@code mounter}/{@code dismounter} are
 * {@code NpcSupport.mount/dismount}, {@code horseOf} wraps a spawned body in a {@link CopHorse}, {@code turfClaimed}
 * is "a turf claims this spot", {@code rng} is the knock-off roll. @since 0.23.0
 */
@CustomLog
public class MountedUnits {

	private final JavaPlugin                        plugin;
	private final Supplier<CopConfigProvider>       provider;
	private final CopManager                        copManager;
	private final CopSpawnManager                   spawns;
	private final CrimeService                      crimes;
	private final ToIntFunction<Player>             levelOf;
	private final Predicate<Location>               turfClaimed;
	private final LongSupplier                      clock;
	private final DoubleSupplier                    rng;
	private final Supplier<Optional<NPC>>           horseNpcs;
	private final BiPredicate<NPC, NPC>             mounter;
	private final Consumer<NPC>                     dismounter;
	private final BiFunction<NPC, Location, CopHorse> horseOf;
	/** C-77: a cop is never both a dog handler and a rider. */
	private final Predicate<CopNpc>                 handlerOf;
	/** The suspect drives a gadget car: the police come by car, no cop is put on a horse (0.24.0). */
	private final Predicate<Player>                 drivesCar;

	/** A cop spawned less than this long ago is a fresh ring dispatch. */
	private static final long FRESH_MILLIS = 1_000L;
	// ponytail: hard-coded, KB-4 probe: a horse paused ~2 s, stalled 741 ticks; a Cops.Mounted.Stall_Seconds key would go through the seam lane
	/** A PURSUING/COMBAT horse that makes less than {@link #MIN_PROGRESS} for this long is stalled (C-75). */
	private static final long   STALL_MILLIS = 5_000L;
	private static final double MIN_PROGRESS = 1.0;
	/** Within this many blocks of the target the horse has arrived and is never stalled. */
	private static final double NEAR_TARGET  = 4.0;
	/** A target further than this is worth riding to (exactly this far is not). */
	private static final double FAR_FROM_TARGET = 8.0;
	/** The rider mounts when this close to his waiting horse (exactly this close counts). */
	private static final double MOUNT_REACH     = 3.0;

	private final Map<CopNpc, Mount> mounts = new LinkedHashMap<>();
	/** One attempt per cop, success or not. */
	private final Set<CopNpc>        tried  = Collections.newSetFromMap(new WeakHashMap<>());
	/** Cops already logged as left without a horse because the suspect drives. */
	private final Set<CopNpc>        passedOver = Collections.newSetFromMap(new WeakHashMap<>());
	private final Map<UUID, Freed>   freed  = new LinkedHashMap<>();
	private       boolean            disabled;
	private       boolean            started;

	/** A rider and his carrier; {@code progressAt}/{@code progressPos} are the stall baseline; {@code waiting[0]}: rider off, horse stands. */
	private record Mount(CopNpc rider, CopHorse horse, CopGroup group, UUID targetId, String targetName, int copId,
	                     int horseId, long[] progressAt, double[] progressPos, boolean[] waiting) {

	}

	/** A vanilla horse freed by a knock-off. */
	private record Freed(Horse horse, long freedAt, String targetName, int copId, int horseId) {

	}

	MountedUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CrimeService crimes, ToIntFunction<Player> levelOf, Predicate<Location> turfClaimed, LongSupplier clock,
	             DoubleSupplier rng, Supplier<Optional<NPC>> horseNpcs, BiPredicate<NPC, NPC> mounter,
	             Consumer<NPC> dismounter, BiFunction<NPC, Location, CopHorse> horseOf, Predicate<CopNpc> handlerOf,
	             Predicate<Player> drivesCar) {
		this.plugin      = plugin;
		this.provider    = provider;
		this.copManager  = copManager;
		this.spawns      = spawns;
		this.crimes      = crimes;
		this.levelOf     = levelOf;
		this.turfClaimed = turfClaimed;
		this.clock       = clock;
		this.rng         = rng;
		this.horseNpcs   = horseNpcs;
		this.mounter     = mounter;
		this.dismounter  = dismounter;
		this.horseOf     = horseOf;
		this.handlerOf   = handlerOf;
		this.drivesCar   = drivesCar;
	}

	MountedUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CrimeService crimes, ToIntFunction<Player> levelOf, Predicate<Location> turfClaimed, LongSupplier clock,
	             DoubleSupplier rng, Supplier<Optional<NPC>> horseNpcs, BiPredicate<NPC, NPC> mounter,
	             Consumer<NPC> dismounter, BiFunction<NPC, Location, CopHorse> horseOf) {
		this(plugin, provider, copManager, spawns, crimes, levelOf, turfClaimed, clock, rng, horseNpcs, mounter,
		     dismounter, horseOf, cop -> false, player -> false);
	}

	public MountedUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                    CopSpawnManager spawns, CrimeService crimes, ToIntFunction<Player> levelOf,
	                    Predicate<Location> turfClaimed, LongSupplier clock) {
		this(plugin, provider, copManager, spawns, crimes, levelOf, turfClaimed, clock, cop -> false, player -> false);
	}

	public MountedUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                    CopSpawnManager spawns, CrimeService crimes, ToIntFunction<Player> levelOf,
	                    Predicate<Location> turfClaimed, LongSupplier clock, Predicate<CopNpc> handlerOf,
	                    Predicate<Player> drivesCar) {
		this(plugin, provider, copManager, spawns, crimes, levelOf, turfClaimed, clock,
		     () -> ThreadLocalRandom.current().nextDouble(), () -> NpcSupport.create(EntityType.HORSE, "Police Horse"),
		     new Mounter(), new Dismounter(),
		     new DefaultHorseFactory(plugin, provider), handlerOf, drivesCar);
	}

	/** Mounts through NpcSupport as a record, so the reflected unit names no Citizens type in a synthetic method (CitizensBlindScan). */
	private record Mounter() implements BiPredicate<NPC, NPC> {

		@Override
		public boolean test(NPC rider, NPC horse) {
			return NpcSupport.mount(rider, horse);
		}
	}

	/** Dismounts through NpcSupport as a record, for the same Citizens-blind reason as Mounter. */
	private record Dismounter() implements Consumer<NPC> {

		@Override
		public void accept(NPC npc) {
			NpcSupport.dismount(npc);
		}
	}

	/** Default horse wrapper as a record, so the reflected unit names no Citizens type in a synthetic method (CitizensBlindScan). */
	private record DefaultHorseFactory(JavaPlugin plugin, Supplier<CopConfigProvider> provider)
			implements BiFunction<NPC, Location, CopHorse> {

		@Override
		public CopHorse apply(NPC npc, Location at) {
			return new CopHorse(plugin, npc, at, provider.get(), provider.get().getMountedSettings());
		}
	}

	/** AI-tick hook, after the cops ticked: converts qualifying ring cops, drives and cleans up this target's riders. */
	public void tick(Player target, @Nullable CopGroup group) {
		UUID id = target.getUniqueId();
		for (Mount m : mountsOf(id)) {
			if (group == null || group != m.group() || !target.isOnline()) {
				end(m);
			} else if (step(m)) {
				drive(m, target);
			} else if (m.waiting()[0] && mounts.containsKey(m.rider())) {
				remount(m, target);
			}
		}
		if (group == null || disabled || !target.isOnline()) return;
		MountedSettings s = settings();
		if (!s.enabled()) return;
		for (CopNpc cop : new ArrayList<>(group.getCops())) {
			tryMount(target, group, cop, s);
			if (disabled) return;
		}
	}

	private MountedSettings settings() {
		return provider.get().getMountedSettings();
	}

	private static void logState(String targetName, int copId, int horseId, String state, Location at) {
		log.debug("MOUNTED {} cop={} horse={} state={} at={},{},{}", targetName, copId, horseId, state,
		          at.getBlockX(), at.getBlockY(), at.getBlockZ());
	}

	/**
	 * One attempt per cop: a fresh PURSUING/COMBAT ring cop in open country gets a horse, or stays on foot. While the
	 * suspect drives a gadget car nobody gets one and nobody's attempt is used up: the police come by car (0.24.0).
	 */
	private void tryMount(Player target, CopGroup group, CopNpc cop, MountedSettings s) {
		if (!cop.isValid() || cop.isMounted() || tried.contains(cop) || handlerOf.test(cop)) return;
		CopState state = cop.getCurrentState();
		if (state != CopState.PURSUING && state != CopState.COMBAT) return;
		LivingEntity body = cop.getEntity();
		if (body == null || levelOf.applyAsInt(target) < s.minLevel()) return;
		if (clock.getAsLong() - cop.getSpawnedAt() >= FRESH_MILLIS) return;
		Location at    = body.getLocation();
		World    world = at.getWorld();
		if (world == null || world.getHighestBlockYAt(at.getBlockX(), at.getBlockZ()) > at.getBlockY()) return;
		if (nearStationSpawner(cop.getSpawnLocation() == null ? at : cop.getSpawnLocation()) || turfClaimed.test(at)
		    || spawns.watched(at)) return;
		if (drivesCar.test(target)) {
			if (passedOver.add(cop)) {
				log.debug("MOUNTED {} cop={} horse=- state=not_mounted_suspect_drives at={},{},{}", target.getName(),
				          cop.getNpc().getId(), at.getBlockX(), at.getBlockY(), at.getBlockZ());
			}
			return;
		}

		tried.add(cop);
		Optional<NPC> made = horseNpcs.get();
		if (made.isEmpty()) {
			log.warn("Mounted units need Citizens: no horse can be created, cops stay on foot for this run");
			disabled = true;
			return;
		}
		NPC horseNpc = made.get();
		horseNpc.spawn(at);
		if (!horseNpc.isSpawned()) {
			horseNpc.destroy();
			return;
		}
		CopHorse horse = horseOf.apply(horseNpc, at);
		if (!mounter.test(cop.getNpc(), horseNpc)) {
			horse.destroy();
			return;
		}
		cop.setMounted(true);
		LivingEntity horseBody = horse.getEntity();
		Location     stood     = horseBody != null ? horseBody.getLocation() : at;
		int copId = cop.getNpc().getId(), horseId = horseNpc.getId();
		mounts.put(cop, new Mount(cop, horse, group, target.getUniqueId(), target.getName(), copId, horseId,
		                          new long[]{clock.getAsLong()},
		                          new double[]{stood.getX(), stood.getY(), stood.getZ()}, new boolean[1]));
		logState(target.getName(), copId, horseId, "mounted", at);
	}

	/** A station spawner within {@code Spawner_Preference_Radius} of {@code from}: not a ring dispatch (as CopSpawnManager). */
	private boolean nearStationSpawner(Location from) {
		double radius = provider.get().getSpawnerPreferenceRadius();
		for (CopSpawner spawner : spawns.getSpawners()) {
			Location loc = spawner.getLocation();
			if (spawner.getStationId() == null || loc == null || !Objects.equals(loc.getWorld(), from.getWorld())) continue;
			double dx = loc.getX() - from.getX(), dz = loc.getZ() - from.getZ();
			if (dx * dx + dz * dz <= radius * radius) return true;
		}
		return false;
	}

	/** This target's mounts only (B3): another wanted player's tick never touches them. */
	private List<Mount> mountsOf(UUID targetId) {
		List<Mount> out = new ArrayList<>();
		for (Mount m : mounts.values()) {
			if (m.targetId().equals(targetId)) out.add(m);
		}
		return out;
	}

	/**
	 * True while the rider is mounted and riding. False when the mount ended (invalid rider, released rider, vanished
	 * horse, stalled); a rider who got off or a waiting mount is kept, so step is false but the mount is not ended.
	 */
	private boolean step(Mount m) {
		if (!m.rider().isValid()) {
			end(m);
			return false;
		}
		if (m.rider().getGroup() != m.group()) {
			end(m);
			return false;
		}
		if (!m.horse().isValid()) {
			end(m);
			return false;
		}
		if (m.waiting()[0]) return false;
		CopState state = m.rider().getCurrentState();
		if (state != CopState.PURSUING && state != CopState.COMBAT && state != CopState.RETURNING && state != CopState.IDLE) {
			getOff(m);
			return false;
		}
		if (stalled(m)) {
			Location at = bodyLocation(m);
			end(m);
			if (at != null) logState(m.targetName(), m.copId(), m.horseId(), "stalled", at);
			return false;
		}
		return true;
	}

	/** C-75: a PURSUING/COMBAT horse that moved under {@link #MIN_PROGRESS} for {@link #STALL_MILLIS}, away from its target. */
	private boolean stalled(Mount m) {
		CopState     state = m.rider().getCurrentState();
		LivingEntity body  = m.horse().getEntity();
		Location     here  = body != null ? body.getLocation() : null;
		if ((state != CopState.PURSUING && state != CopState.COMBAT) || here == null || here.getWorld() == null) {
			resetBaseline(m, here);
			return false;
		}
		double dx = here.getX() - m.progressPos()[0], dy = here.getY() - m.progressPos()[1],
				dz = here.getZ() - m.progressPos()[2];
		Player target = plugin.getServer().getPlayer(m.targetId());
		boolean near = target != null && Objects.equals(target.getWorld(), here.getWorld())
		               && target.getLocation().distance(here) <= NEAR_TARGET;
		if (near || Math.sqrt(dx * dx + dy * dy + dz * dz) >= MIN_PROGRESS) {
			resetBaseline(m, here);
			return false;
		}
		return clock.getAsLong() - m.progressAt()[0] >= STALL_MILLIS;
	}

	private void resetBaseline(Mount m, @Nullable Location here) {
		m.progressAt()[0] = clock.getAsLong();
		if (here == null) return;
		m.progressPos()[0] = here.getX();
		m.progressPos()[1] = here.getY();
		m.progressPos()[2] = here.getZ();
	}

	/** The horse rides the rider's errand: down the target while PURSUING/COMBAT, else home; the rider's own navigation stays paused. */
	private void drive(Mount m, Player target) {
		CopNpc   rider = m.rider();
		CopState state = rider.getCurrentState();
		if (state == CopState.PURSUING || state == CopState.COMBAT) {
			double sight = provider.get().getVisibilityCheckDistance();
			if (m.horse().canSee(target, sight)) {
				m.horse().pursue(target, null, sight);
			} else {
				// T-1069: out of the horse's sight, ride to where the squad last saw the target
				CopGroup group = m.group();
				Location seen = group == null || group.getSquad() == null ? null : group.getSquad().lastKnownLocation();
				m.horse().navigateTo(seen != null ? seen : target.getLocation());
			}
		} else {
			Location beat = rider.getBeatAnchor();
			m.horse().navigateTo(beat != null ? beat : rider.getSpawnLocation());
		}
		rider.pauseNavigation();
	}

	/**
	 * The rider gets off and the horse waits where it stands (C-81). Runs once; {@link #step} then skips the mount.
	 */
	private void getOff(Mount m) {
		Location at = bodyLocation(m);
		m.waiting()[0] = true;
		dismounter.accept(m.rider().getNpc());
		m.rider().setMounted(false);
		m.horse().stopNavigation();
		if (at != null) logState(m.targetName(), m.copId(), m.horseId(), "dismounted", at);
	}

	/**
	 * A waiting horse (C-81): chasing, the rider walks back and mounts it when the target is far; heading home he
	 * does the same, or gives the horse up when it is beyond {@code Remount_Radius}. Never for a dog handler.
	 */
	private void remount(Mount m, Player target) {
		CopNpc   rider = m.rider();
		CopState state = rider.getCurrentState();
		boolean  chase = state == CopState.PURSUING || state == CopState.COMBAT;
		boolean  home  = state == CopState.RETURNING || state == CopState.IDLE;
		if (!chase && !home) return;
		LivingEntity riderBody = rider.getEntity(), horseBody = m.horse().getEntity();
		Location     from      = riderBody != null ? riderBody.getLocation() : null;
		Location     spot      = horseBody != null ? horseBody.getLocation() : null;
		double       radius    = settings().remountRadius();
		boolean sameWorld = from != null && spot != null && from.getWorld() != null
		                    && Objects.equals(from.getWorld(), spot.getWorld());
		boolean inRadius  = radius > 0 && sameWorld && from.distance(spot) <= radius;
		if (home && !inRadius) {
			Location at = bodyLocation(m);
			mounts.remove(rider);
			m.horse().destroy();
			if (at != null) logState(m.targetName(), m.copId(), m.horseId(), "abandoned", at);
			return;
		}
		if (handlerOf.test(rider) || !inRadius) return;
		if (chase) {
			Location at = target.getLocation();
			if (Objects.equals(at.getWorld(), from.getWorld()) && at.distance(from) <= FAR_FROM_TARGET) return;
		}
		if (from.distance(spot) > MOUNT_REACH) {
			rider.navigateTo(spot);
			return;
		}
		if (!mounter.test(rider.getNpc(), m.horse().getNpc())) return;
		rider.setMounted(true);
		m.waiting()[0] = false;
		resetBaseline(m, spot);
		logState(m.targetName(), m.copId(), m.horseId(), "remounted", spot);
	}

	/** Mount over, horse NPC destroyed, cop on foot (a waiting rider is already off); no free horse. */
	private void end(Mount m) {
		mounts.remove(m.rider());
		if (!m.waiting()[0]) {
			dismounter.accept(m.rider().getNpc());
			m.rider().setMounted(false);
		}
		m.horse().destroy();
	}

	/** Horse body location, else the rider's body, else the cop's spawn point. Read BEFORE {@link #end}, which destroys the horse. */
	private @Nullable Location bodyLocation(Mount m) {
		LivingEntity body = m.horse().getEntity();
		if (body == null) body = m.rider().getEntity();
		return body != null ? body.getLocation() : m.rider().getSpawnLocation();
	}

	/** The rider is off: his carrier is destroyed and, in a world, a tamed saddled vanilla horse stands where it was. */
	private void knockOff(Mount m) {
		Location at     = bodyLocation(m);
		boolean  waited = m.waiting()[0];
		end(m);
		if (at == null) return;
		if (!waited) logState(m.targetName(), m.copId(), m.horseId(), "knocked", at);
		World world = at.getWorld();
		if (world == null) return;
		// spawnEntity, never spawn(.., Consumer): T-71
		if (!(world.spawnEntity(at, EntityType.HORSE) instanceof Horse horse)) return;
		horse.setTamed(true);
		horse.getInventory().setSaddle(XMaterial.SADDLE.parseItem());
		horse.setPersistent(false);
		freed.put(horse.getUniqueId(), new Freed(horse, clock.getAsLong(), m.targetName(), m.copId(), m.horseId()));
		logState(m.targetName(), m.copId(), m.horseId(), "freed", at);
	}

	/** {@code CopManager.addCopAttackedHook}: a player hit a cop; a rider is knocked off at {@code Knock_Off_Chance}. */
	public void onRiderHit(CopNpc cop, Player attacker) {
		Mount m = mounts.get(cop);
		if (m != null && !m.waiting()[0] && rng.getAsDouble() < settings().knockOffChance()) knockOff(m);
	}

	/**
	 * A cop died ({@code CopDeathEvent}, silent or announced): a tracked rider is knocked off and his horse freed; an
	 * untracked cop, or a second signal for the same rider, does nothing. Death is signalled, never inferred from an
	 * invalid body ({@code CopGroup.release} despawns living cops).
	 */
	public void onRiderDeath(CopNpc cop) {
		Mount m = mounts.get(cop);
		if (m != null) knockOff(m);
	}

	/** True when the entity is the body of a horse this unit owns, ridden or waiting; a freed horse is not one. */
	public boolean isPoliceHorse(Entity entity) {
		for (Mount m : mounts.values()) {
			if (Objects.equals(m.horse().getEntity(), entity)) {
				return true;
			}
		}
		return false;
	}

	/** Whether this unit holds cop as a rider, seated or with his horse waiting (C-81). */
	public boolean holds(CopNpc cop) {
		return mounts.containsKey(cop);
	}

	/** Starts the 1 Hz sweep (rider death, freed-horse theft and expiry); idempotent. */
	public void start() {
		if (started) return;
		started = true;
		plugin.getServer().getScheduler().runTaskTimer(plugin, this::sweep, 20L, 20L);
	}

	/** 1 Hz: ended chases and invalid riders clean up (no free horse); freed horses are polled for a thief and expiry. */
	private void sweep() {
		for (Mount m : new ArrayList<>(mounts.values())) {
			Player target = plugin.getServer().getPlayer(m.targetId());
			if (target == null || copManager.groupOf(m.targetId()) != m.group()) {
				end(m);
			} else {
				step(m);
			}
		}
		long ttl = settings().freeHorseSeconds() * 1000L;
		for (Freed f : new ArrayList<>(freed.values())) {
			Horse horse = f.horse();
			if (horse.isDead()) {
				logState(f.targetName(), f.copId(), f.horseId(), "gone valid=" + horse.isValid(), horse.getLocation());
				freed.remove(horse.getUniqueId());
				continue;
			}
			Player thief = horse.isValid() ? riderOf(horse) : null;
			if (thief != null) {
				freed.remove(horse.getUniqueId());
				Location at = horse.getLocation();
				crimes.commit(thief, "Horse_Theft", at);
				horse.setPersistent(true);
				logState(thief.getName(), f.copId(), f.horseId(), "stolen", at);
			} else if (clock.getAsLong() - f.freedAt() >= ttl) {
				freed.remove(horse.getUniqueId());
				Location at = horse.getLocation();
				horse.remove();
				logState(f.targetName(), f.copId(), f.horseId(), "expired", at);
			}
		}
	}

	/** First real player passenger; Citizens marks its player-type NPCs with "NPC" metadata (D-23-07). */
	private static @Nullable Player riderOf(Horse horse) {
		for (org.bukkit.entity.Entity e : horse.getPassengers()) {
			if (e instanceof Player p && !p.hasMetadata("NPC")) return p;
		}
		return null;
	}

	/** Shutdown hook: every horse NPC destroyed (rider dismounted first), untaken freed horses removed. */
	public void endAll() {
		for (Mount m : new ArrayList<>(mounts.values())) {
			end(m);
		}
		for (Freed f : freed.values()) {
			f.horse().remove();
		}
		freed.clear();
		tried.clear();
	}
}
