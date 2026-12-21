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
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/**
 * Police chopper logic (0.23.0, P-CH-1..P-CH-10): launches up to two bodies per chase through an injected launcher,
 * lights a suspect standing under open sky, counts player hits to a crash, and removes everything on every exit path.
 * The body is reached only through {@link ChopperBody}. Main thread only (the cop AI tick and the controller's own
 * 1 Hz sweep); every time comes from the {@link LongSupplier}.
 *
 * @since 0.23.0
 */
@CustomLog
public class ChopperController {

	private static final class Chase {

		final UUID          id;
		Player              target;
		final ChopperUnit[] slots = {new ChopperUnit(1), new ChopperUnit(2)};
		boolean             lit;
		boolean             ownsGlow;

		Chase(UUID id, Player target) {
			this.id     = id;
			this.target = target;
		}
	}

	private final JavaPlugin                                                                  plugin;
	private final Supplier<CopConfigProvider>                                                 provider;
	private final CopManager                                                                  copManager;
	private final CopRadio                                                                    radio;
	private final ChaseArcs                                                                   chaseArcs;
	private final CrimeService                                                                crimeService;
	private final WantedMessages                                                              messages;
	private final ToIntFunction<Player>                                                       levelOf;
	private final LongSupplier                                                                clock;
	private final BiFunction<Location, Supplier<@Nullable Location>, Optional<ChopperBody>> launcher;

	private final Map<UUID, Chase> chases = new HashMap<>();
	private @Nullable BukkitTask   task;
	private volatile boolean      rayTargetsRegistered;

	// ponytail: per-tick dedupe set, cleared on the first hit of each game tick; no cross-tick state kept
	private long                  lastHitTick  = Long.MIN_VALUE;
	private final Set<List<UUID>> hitsThisTick = new HashSet<>();

	/**
	 * @param launcher builds a body at the centre; the supplier is its anchor (the squad's last-known location, null in
	 *                 another world); empty when the body cannot be placed (the controller retries next tick)
	 */
	public ChopperController(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                         CopRadio radio, ChaseArcs chaseArcs, CrimeService crimeService, WantedMessages messages,
	                         ToIntFunction<Player> levelOf, LongSupplier clock,
	                         BiFunction<Location, Supplier<@Nullable Location>, Optional<ChopperBody>> launcher) {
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
		Player  target  = chase.target;
		boolean anyLive = false;
		boolean lit     = false;
		for (ChopperUnit unit : chase.slots) {
			if (!live(unit)) {
				continue;
			}
			anyLive = true;
			if (lit(target, unit.body().location(), cfg.beamRadius())) {
				lit = true;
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
				radio.dispatch(group, target, "Chopper_Spotted", level, group.getTierName());
				log.debug("CHOPPER {} lit=true", target.getName());
			}
		} else if (chase.lit) {
			chase.lit = false;
			clearGlow(chase, target);
			log.debug("CHOPPER {} lit=false", target.getName());
			if (anyLive) {
				radio.dispatch(group, target, "Chopper_Lost", level, group.getTierName());
			}
		}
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

		Location lastKnown = group.getSquad().lastKnownLocation();
		double   baseY     = (lastKnown != null && lastKnown.getWorld() == world ? lastKnown : base).getY();
		Vector   facing    = base.getDirection().setY(0);
		if (facing.lengthSquared() < 1e-6) {
			facing = new Vector(0, 0, 1);
		}
		facing.normalize();
		Location centre = new Location(world, base.getX() - facing.getX() * cfg.spawnDistance(), baseY + cfg.above(),
		                               base.getZ() - facing.getZ() * cfg.spawnDistance());

		// Resolved on every call: the squad may be replaced after the launch.
		Supplier<@Nullable Location> anchor = () -> {
			CopGroup current = copManager.groupOf(target.getUniqueId());
			Location last    = current == null ? null : current.getSquad().lastKnownLocation();
			return last != null && last.getWorld() == world ? last : null;
		};
		Optional<ChopperBody> made = launcher.apply(centre, anchor);
		if (made.isEmpty()) {
			log.debug("CHOPPER {} slot={} launch deferred", target.getName(), unit.slot());
			return;
		}

		ChopperBody body = made.get();
		unit.launch(body, cfg.hitPoints(), now);
		state(chase, unit, "up", body);
		List<Integer> parts = body.partModelData();
		log.debug("CHOPPER {} slot={} parts={} cmd={}", target.getName(), unit.slot(), parts.size(),
		          parts.stream().map(String::valueOf).collect(Collectors.joining(",")));
		radio.dispatch(group, target, "Chopper_Up", level, group.getTierName());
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
	 * A player hit {@code bodyId} (vanilla damage on a part, a Bartizan ray target or a look-ray shot); NPC shooters,
	 * unknown and crashing bodies are ignored. The damage source is the shooter: one hit per shooter and body per game
	 * tick, whichever path it came by, so a rocket that ends on the ray target and then blasts a hitbox stand in the same
	 * tick is one hit, and a shotgun blast is one hit. A blast that Bartizan delays ({@code Delay_After_Impact}) lands in
	 * a later tick and counts as a second hit.
	 */
	public void onHit(Player shooter, UUID bodyId) {
		onHit(shooter, bodyId, shooter.getUniqueId());
	}

	/**
	 * As {@link #onHit(Player, UUID)} with the damage source named: one hit per source and body per game tick. A
	 * vanilla projectile is its own source, so each arrow of a multishot counts once, however many parts it touches.
	 */
	public void onHit(Player shooter, UUID bodyId, UUID source) {
		if (NpcSupport.isNpc(shooter)) {
			return;
		}

		for (Chase chase : chases.values()) {
			for (ChopperUnit unit : chase.slots) {
				ChopperBody body = unit.body();
				if (body != null && !unit.crashing() && body.id().equals(bodyId)) {
					if (firstHitThisTick(shooter, bodyId, source)) {
						hit(chase, unit, body, shooter);
					}
					return;
				}
			}
		}
	}

	/** A shooter with no world cannot be placed in a tick, so every hit counts. */
	private boolean firstHitThisTick(Player shooter, UUID bodyId, UUID source) {
		World world = shooter.getWorld();
		if (world == null) {
			return true;
		}

		long tick = world.getGameTime();
		if (tick != lastHitTick) {
			hitsThisTick.clear();
			lastHitTick = tick;
		}
		return hitsThisTick.add(List.of(source, bodyId));
	}

	private void hit(Chase chase, ChopperUnit unit, ChopperBody body, Player shooter) {
		boolean down = unit.hit(clock.getAsLong(), settings().searchTimeBought() * 1000L);
		log.debug("CHOPPER {} hit by={} hp={}", chase.target.getName(), shooter.getName(), unit.hp());
		if (!down) {
			return;
		}

		body.crash();
		crimeService.commit(shooter, "Chopper_Down", body.location(), true, 0);
		chaseArcs.chopperDown(chase.id);
		CopGroup group = copManager.groupOf(chase.id);
		if (group != null) {
			radio.dispatch(group, chase.target, "Chopper_Down", levelOf.applyAsInt(chase.target), group.getTierName());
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

	/** A gun shot: counts one hit on the nearest live body the eye ray reaches with no block in between. */
	public void onShot(Player shooter, Location eye, Vector dir) {
		World world = eye.getWorld();
		if (world == null || NpcSupport.isNpc(shooter)) {
			return;
		}

		Optional<ChopperHit> best = rayHit(eye, dir, settings().gunRange());
		if (best.isEmpty() || world.rayTraceBlocks(eye, dir, best.get().distance(), FluidCollisionMode.NEVER, true) != null) {
			return;
		}
		onHit(shooter, best.get().bodyId());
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
