package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import lombok.CustomLog;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/**
 * Police chopper logic (0.23.0, P-CH-1..P-CH-10): launches up to two bodies per chase through an injected launcher,
 * lights a suspect standing under open sky, takes the damage of player hits off its health to a crash, and removes everything on every exit path.
 * The body is reached only through {@link ChopperBody}. Main thread only (the cop AI tick and the controller's own
 * 1 Hz sweep); every time comes from the {@link LongSupplier}.
 *
 * @since 0.23.0
 */
@CustomLog
public class ChopperController implements BeanLifecycle {

	private static final class Chase {

		final UUID          id;
		Player              target;
		final ChopperUnit[] slots = {new ChopperUnit(1), new ChopperUnit(2)};
		boolean             lit;
		/** The slot whose spotlight reached him last, for the callsign of the line that says he is lost. */
		@Nullable ChopperUnit spotter;
		boolean             ownsGlow;

		Chase(UUID id, Player target) {
			this.id     = id;
			this.target = target;
		}
	}

	/** Builds the flying body of one helicopter. */
	@FunctionalInterface
	public interface Launcher {

		/**
		 * @param type   what the helicopter is, from {@link ChopperSettings#type(int)}
		 * @param centre where the body starts
		 * @param anchor the squad's last-known location, null in another world
		 *
		 * @return empty when the body cannot be placed (the controller retries next tick)
		 */
		Optional<ChopperBody> launch(ChopperSettings.Type type, Location centre, Supplier<@Nullable Location> anchor);
	}

	private final JavaPlugin                  plugin;
	private final Supplier<CopConfigProvider> provider;
	private final CopManager                  copManager;
	private final CopRadio                    radio;
	private final ChaseArcs                   chaseArcs;
	private final CrimeService                crimeService;
	private final WantedMessages              messages;
	private final ToIntFunction<Player>       levelOf;
	private final LongSupplier                clock;
	private final Launcher                    launcher;

	private final Map<UUID, Chase> chases = new HashMap<>();
	private @Nullable BukkitTask   task;
	private volatile boolean      rayTargetsRegistered;
	private @Nullable Runnable    registerTargets;
	private @Nullable Runnable    unregisterTargets;

	// ponytail: per-tick damage map of the damage-event path, cleared on its first hit of each game tick; no
	// cross-tick state kept, so two blasts of one shooter on one body in one tick count as the larger one
	private long                          lastHitTick  = Long.MIN_VALUE;
	private final Map<List<UUID>, Double> hitsThisTick = new HashMap<>();

	public ChopperController(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                         CopRadio radio, ChaseArcs chaseArcs, CrimeService crimeService, WantedMessages messages,
	                         ToIntFunction<Player> levelOf, LongSupplier clock, Launcher launcher) {
		this.plugin       = plugin;
		this.provider     = provider;
		this.copManager   = copManager;
		this.radio        = radio;
		this.chaseArcs    = chaseArcs;
		this.crimeService = crimeService;
		this.messages     = messages;
		this.levelOf      = levelOf;
		this.clock        = clock;
		this.launcher     = launcher;
	}

	private ChopperSettings settings() {
		CopConfigProvider cfg = provider.get();
		ChopperSettings   s   = cfg == null ? null : cfg.getChopperSettings();
		return s == null ? ChopperSettings.DEFAULT : s;
	}

	private static String xyz(Location l) {
		return l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ();
	}

	private static boolean wanted(int slot, int level, ChopperSettings cfg) {
		if (slot == 1) {
			return level >= cfg.minLevel();
		}
		return cfg.secondMinLevel() > 0 && level >= cfg.secondMinLevel();
	}

	/** True when {@code player} stands within {@code beamRadius} (horizontal) of the chopper with nothing solid straight above him. */
	public static boolean lit(Player player, Location chopper, double beamRadius) {
		Location eye   = player.getEyeLocation();
		World    world = eye.getWorld();
		if (world == null || !world.equals(chopper.getWorld())) {
			return false;
		}

		double dx = chopper.getX() - eye.getX();
		double dz = chopper.getZ() - eye.getZ();
		if (dx * dx + dz * dz > beamRadius * beamRadius) {
			return false;
		}

		double rise = chopper.getY() - eye.getY();
		if (rise <= 0) {
			return false;
		}

		// Fluids and passable blocks (grass, torches) never block the spotlight; only a solid block does.
		return world.rayTraceBlocks(eye, new Vector(0, 1, 0), rise, FluidCollisionMode.NEVER, true) == null;
	}

	/** Cop AI tick hook: launch, slot upkeep and the spotlight for one target. A null group or a disabled chopper stands down. */
	public void tick(Player target, @Nullable CopGroup group) {
		ChopperSettings cfg = settings();
		if (group == null || !cfg.enabled()) {
			standDown(target);
			return;
		}

		Chase chase = chases.computeIfAbsent(target.getUniqueId(), id -> new Chase(id, target));
		chase.target = target;
		int  level = levelOf.applyAsInt(target);
		long now   = clock.getAsLong();
		for (ChopperUnit unit : chase.slots) {
			upkeep(chase, unit, group, level, now, cfg);
		}
		beam(chase, group, level, cfg);
	}

	private static boolean live(ChopperUnit unit) {
		ChopperBody body = unit.body();
		return body != null && !unit.crashing() && body.alive();
	}

	/** The spotlight: lit while ANY live body's beam reaches the target; one chase-wide lit state, edges drive glow and radio. */
	private void beam(Chase chase, CopGroup group, int level, ChopperSettings cfg) {
		Player      target = chase.target;
		ChopperUnit flying = null;
		boolean     lit    = false;
		for (ChopperUnit unit : chase.slots) {
			if (!live(unit)) {
				continue;
			}
			if (flying == null) {
				flying = unit;
			}
			// without a type the radius is read live, as it was before the types
			double radius = unit.type().id().isEmpty() ? cfg.beamRadius() : unit.type().beamRadius();
			if (lit(target, unit.body().location(), radius)) {
				lit = true;
				chase.spotter = unit;
				break;
			}
		}

		if (lit) {
			group.getSquad().reportSighting(target.getEyeLocation());
			ActionBarManager.send(plugin, target, messages.format(WantedMessages.Key.HUD_CHOPPER_OVERHEAD, Map.of()), 25L);
			if (!chase.lit) {
				chase.lit      = true;
				chase.ownsGlow = !target.isGlowing();
				if (chase.ownsGlow) {
					target.setGlowing(true);
				}
				say(chase, chase.spotter, group, "Chopper_Spotted", level);
				log.debug("CHOPPER {} lit=true", target.getName());
			}
		} else if (chase.lit) {
			chase.lit = false;
			clearGlow(chase, target);
			log.debug("CHOPPER {} lit=false", target.getName());
			if (flying != null) {
				// never the voice of a helicopter that is down or gone
				say(chase, live(chase.spotter) ? chase.spotter : flying, group, "Chopper_Lost", level);
			}
		}
	}

	/** A dispatch line about one helicopter: {@code %callsign%} is its type's. */
	private void say(Chase chase, ChopperUnit unit, CopGroup group, String key, int level) {
		radio.dispatch(group, chase.target, key, level, group.getTierName(),
		               Map.of("callsign", unit.type().callsign()));
	}

	private void upkeep(Chase chase, ChopperUnit unit, CopGroup group, int level, long now, ChopperSettings cfg) {
		boolean     wanted = wanted(unit.slot(), level, cfg);
		ChopperBody body   = unit.body();
		if (body != null) {
			if (!wanted) {
				removeBody(chase, unit, body);
			} else if (unit.crashing()) {
				if (body.grounded() || now - unit.crashStartedAt() >= cfg.crashSeconds() * 1000L) {
					body.remove();
					unit.free();
				}
			} else if (!body.alive()) {
				state(chase, unit, "lost", body);
				unit.free();
			}
			return;
		}

		if (wanted && unit.canLaunch(now)) {
			launch(chase, unit, group, level, now, cfg);
		}
	}

	private void removeBody(Chase chase, ChopperUnit unit, ChopperBody body) {
		body.remove();
		state(chase, unit, "gone", body);
		unit.free();
	}

	private void state(Chase chase, ChopperUnit unit, String state, ChopperBody body) {
		log.debug("CHOPPER {} slot={} state={} at={}", chase.target.getName(), unit.slot(), state, xyz(body.location()));
	}

	private void launch(Chase chase, ChopperUnit unit, CopGroup group, int level, long now, ChopperSettings cfg) {
		Player   target = chase.target;
		Location base   = target.getLocation();
		World    world  = base.getWorld();
		if (world == null) {
			return;
		}

		ChopperSettings.Type type = cfg.type(unit.slot());
		Location lastKnown = group.getSquad().lastKnownLocation();
		double   baseY     = (lastKnown != null && lastKnown.getWorld() == world ? lastKnown : base).getY();
		Vector   facing    = base.getDirection().setY(0);
		if (facing.lengthSquared() < 1e-6) {
			facing = new Vector(0, 0, 1);
		}
		facing.normalize();
		Location centre = new Location(world, base.getX() - facing.getX() * cfg.spawnDistance(), baseY + type.above(),
		                               base.getZ() - facing.getZ() * cfg.spawnDistance());

		// Resolved on every call: the squad may be replaced after the launch.
		Supplier<@Nullable Location> anchor = () -> {
			CopGroup current = copManager.groupOf(target.getUniqueId());
			Location last    = current == null ? null : current.getSquad().lastKnownLocation();
			return last != null && last.getWorld() == world ? last : null;
		};
		Optional<ChopperBody> made = launcher.launch(type, centre, anchor);
		if (made.isEmpty()) {
			log.debug("CHOPPER {} slot={} launch deferred", target.getName(), unit.slot());
			return;
		}

		ChopperBody body = made.get();
		unit.launch(body, type, now);
		state(chase, unit, "up", body);
		List<Integer> parts = body.partModelData();
		log.debug("CHOPPER {} slot={} parts={} cmd={}", target.getName(), unit.slot(), parts.size(),
		          parts.stream().map(String::valueOf).collect(Collectors.joining(",")));
		if (!type.id().isEmpty()) {
			log.debug("CHOPPER {} slot={} type={} callsign={} health={}", target.getName(), unit.slot(), type.id(),
			          type.callsign(), unit.health());
		}
		// Not in the launch tick: the wanted announcement and the other helicopter are said in it. One step a slot.
		radio.dispatchLater(group, null, target, "Chopper_Up", Map.of("callsign", type.callsign()), unit.slot(),
		                    () -> unit.body() == body && live(unit));
	}

	private static void clearGlow(Chase chase, @Nullable Player player) {
		if (chase.ownsGlow && player != null) {
			player.setGlowing(false);
		}
		chase.ownsGlow = false;
	}

	private void dismantle(Chase chase, @Nullable Player online) {
		clearGlow(chase, online);
		for (ChopperUnit unit : chase.slots) {
			ChopperBody body = unit.body();
			if (body != null) {
				removeBody(chase, unit, body);
			}
		}
	}

	/**
	 * A bullet or pellet that ended on {@code bodyId} (a Bartizan ray target) or a pre-0.6.3 look-ray shot takes away
	 * its {@code damage}, as given: Bartizan has already put the gun's distance drop in it. Every call counts, so eight
	 * pellets of one blast in one tick are eight hits. NPC shooters, unknown and crashing bodies, and a damage not above
	 * 0 (NaN included) are ignored.
	 */
	public void onHit(Player shooter, UUID bodyId, double damage) {
		if (!(damage > 0) || NpcSupport.isNpc(shooter)) {
			return;
		}
		hitBody(shooter, bodyId, damage);
	}

	/**
	 * Damage that arrives as a {@code FlightBodyHitEvent}, one event per damaged part, from {@code source} (the raw
	 * damager: an arrow is its own source, a Bartizan blast or melee is the shooter). One source costs one body at most
	 * the largest damage it reports in a game tick: a blast on three parts counts once with its largest damage, and a
	 * later part that reports more adds only the increase. Ray-target hits of the same tick are not part of this count,
	 * so a rocket's direct hit and its blast both count, as they do on a player hit directly.
	 */
	public void onHit(Player shooter, UUID bodyId, UUID source, double damage) {
		if (!(damage > 0) || NpcSupport.isNpc(shooter)) {
			return;
		}

		double increase = damage - takenThisTick(shooter, bodyId, source, damage);
		if (increase > 0) {
			hitBody(shooter, bodyId, increase);
		}
	}

	/**
	 * The largest damage {@code source} dealt {@code bodyId} earlier in this game tick (0 for none), and records
	 * {@code damage} when it is larger. A shooter with no world cannot be placed in a tick, so every hit counts.
	 */
	private double takenThisTick(Player shooter, UUID bodyId, UUID source, double damage) {
		World world = shooter.getWorld();
		if (world == null) {
			return 0.0;
		}

		long tick = world.getGameTime();
		if (tick != lastHitTick) {
			hitsThisTick.clear();
			lastHitTick = tick;
		}
		Double before = hitsThisTick.get(List.of(source, bodyId));
		if (before == null || damage > before) {
			hitsThisTick.put(List.of(source, bodyId), damage);
		}
		return before == null ? 0.0 : before;
	}

	/** Takes {@code damage} off the live, not crashing body {@code bodyId}; an unknown body is ignored. */
	private void hitBody(Player shooter, UUID bodyId, double damage) {
		for (Chase chase : chases.values()) {
			for (ChopperUnit unit : chase.slots) {
				ChopperBody body = unit.body();
				if (body != null && !unit.crashing() && body.id().equals(bodyId)) {
					hit(chase, unit, body, shooter, damage);
					return;
				}
			}
		}
	}

	private void hit(Chase chase, ChopperUnit unit, ChopperBody body, Player shooter, double damage) {
		boolean down = unit.hit(damage, clock.getAsLong(), settings().searchTimeBought() * 1000L);
		log.debug("CHOPPER {} hit by={} hp={} damage={}", chase.target.getName(), shooter.getName(), unit.health(),
		          damage);
		if (!down) {
			return;
		}

		body.crash();
		crimeService.commit(shooter, "Chopper_Down", body.location(), true, 0);
		chaseArcs.chopperDown(chase.id);
		CopGroup group = copManager.groupOf(chase.id);
		if (group != null) {
			say(chase, unit, group, "Chopper_Down", levelOf.applyAsInt(chase.target));
		}
		state(chase, unit, "down", body);
	}

	/** The nearest live body a ray reaches, and how far along the ray. */
	public record ChopperHit(UUID bodyId, double distance) {

	}

	/** The nearest live body {@code max} blocks along the ray reaches, ignoring blocks. */
	public Optional<ChopperHit> rayHit(Location origin, Vector direction, double max) {
		ChopperHit best = null;
		for (Chase chase : chases.values()) {
			for (ChopperUnit unit : chase.slots) {
				if (!live(unit)) {
					continue;
				}
				OptionalDouble hit = unit.body().rayHit(origin, direction, max);
				if (hit.isPresent() && (best == null || hit.getAsDouble() < best.distance())) {
					best = new ChopperHit(unit.body().id(), hit.getAsDouble());
				}
			}
		}
		return Optional.ofNullable(best);
	}

	/** True while a Bartizan ray-target provider reports shots, so {@link #onShot} stands down (never counts twice). */
	public boolean rayTargetsRegistered() {
		return rayTargetsRegistered;
	}

	public void setRayTargetsRegistered(boolean registered) {
		this.rayTargetsRegistered = registered;
	}

	/**
	 * The Bartizan ray-target provider's registration, kept here so it follows this bean's lifecycle (as the car's in
	 * {@code CarModels}): registered now and after a reload, unregistered on clear and shutdown.
	 */
	public void setRayTargets(Runnable register, Runnable unregister) {
		this.registerTargets   = register;
		this.unregisterTargets = unregister;
		registerTargets();
	}

	private void registerTargets() {
		if (registerTargets != null && !rayTargetsRegistered) registerTargets.run();
	}

	private void unregisterTargets() {
		if (unregisterTargets != null && rayTargetsRegistered) unregisterTargets.run();
	}

	@Override
	public void onClear() {
		unregisterTargets();
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		registerTargets();
	}

	@Override
	public void onShutdown() {
		unregisterTargets();
	}

	/**
	 * A gun shot before Bartizan 0.6.3 (no ray targets): the nearest live body the eye ray reaches with no block in
	 * between takes {@code damage}, the weapon's base damage, once per shot (no pellets, no distance drop).
	 */
	public void onShot(Player shooter, Location eye, Vector dir, double damage) {
		World world = eye.getWorld();
		if (world == null || !(damage > 0) || NpcSupport.isNpc(shooter)) {
			return;
		}

		Optional<ChopperHit> best = rayHit(eye, dir, settings().gunRange());
		if (best.isEmpty() || world.rayTraceBlocks(eye, dir, best.get().distance(), FluidCollisionMode.NEVER, true) != null) {
			return;
		}
		onHit(shooter, best.get().bodyId(), damage);
	}

	/** Starts the 1 Hz sweep (idempotent); the task is never cancelled. */
	public void start() {
		if (task != null) {
			return;
		}
		task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::sweep, 20L, 20L);
	}

	/** The 1 Hz sweep: stands down chases whose target went offline or lost the group, crash timeouts, position lines. */
	void sweep() {
		long            now = clock.getAsLong();
		ChopperSettings cfg = settings();
		for (Chase chase : new ArrayList<>(chases.values())) {
			Player online = plugin.getServer().getPlayer(chase.id);
			if (online == null || copManager.groupOf(chase.id) == null) {
				chases.remove(chase.id);
				dismantle(chase, online);
				continue;
			}

			for (ChopperUnit unit : chase.slots) {
				ChopperBody body = unit.body();
				if (body == null) {
					continue;
				}

				if (unit.crashing() && now - unit.crashStartedAt() >= cfg.crashSeconds() * 1000L) {
					body.remove();
					unit.free();
				} else if (body.alive() && unit.posLineDue(now)) {
					log.debug("CHOPPER {} slot={} pos={} yaw={} pitch={} roll={}", chase.target.getName(), unit.slot(),
					          xyz(body.location()), String.format(Locale.ROOT, "%.1f", body.yaw()),
					          String.format(Locale.ROOT, "%.1f", body.pitch()), String.format(Locale.ROOT, "%.1f", body.roll()));
				}
			}
		}
	}

	/** Removes every body, clears every owned glow, drops all state; the sweep task keeps running. */
	public void endAll() {
		for (Chase chase : new ArrayList<>(chases.values())) {
			dismantle(chase, plugin.getServer().getPlayer(chase.id));
		}
		chases.clear();
	}

	/** Removes {@code target}'s bodies, clears the glow the chopper set and drops the chase. */
	public void standDown(Player target) {
		Chase chase = chases.remove(target.getUniqueId());
		if (chase != null) {
			dismantle(chase, target);
		}
	}

	/** Clears the owned glow (it persists in player data otherwise), then {@link #standDown(Player)}. */
	public void onQuit(Player player) {
		Chase chase = chases.get(player.getUniqueId());
		if (chase != null) {
			clearGlow(chase, player);
		}
		standDown(player);
	}

	/** Locations of the live, non-crashing bodies of {@code playerId}'s chase (the scanner map source). */
	public List<Location> locationsOf(UUID playerId) {
		Chase chase = chases.get(playerId);
		if (chase == null) {
			return List.of();
		}
		return Arrays.stream(chase.slots).filter(ChopperController::live).map(u -> u.body().location())
				.collect(Collectors.toList());
	}
}
