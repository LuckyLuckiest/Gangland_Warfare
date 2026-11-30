package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import lombok.CustomLog;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.civilians.npc.combat.DownedTargetFilter;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * K9 handler/dog pair controller, ticked per target and swept once a second.
 *
 * <p>k9-bind must-knows:
 * <ul>
 *   <li>K9Listener must see the dog's EntityDeathEvent before Citizens despawns the NPC
 *   (unitOfDog/isDog/seenDeath read npc.getEntity()).</li>
 *   <li>A-K9-11: the default dogOf lambda's synthetic method has net.citizensnpcs NPC in its descriptor;
 *   verify a Citizens-less boot if anything reflects K9Controller.</li>
 * </ul>
 */
@CustomLog
public class K9Controller {

	private static final double HEEL_RADIUS     = 3.0;
	private static final double CATCH_UP_RADIUS = 48.0;
	private static final long   TRACK_AFTER_MS  = 5_000L;
	private static final int    TRACK_SAMPLES   = 3;
	private static final double TRACK_ARRIVE    = 2.0;
	private static final double TRACK_SKIP      = 3.0;
	private static final double STILL_EPSILON   = 0.3;
	private static final int    STILL_TICKS     = 2;
	private static final int    STUCK_FIRES_TELEPORT = 2;

	private final JavaPlugin                         plugin;
	private final Supplier<CopConfigProvider>        provider;
	private final CopSpawnManager                    spawns;
	private final CopManager                         copManager;
	private final CopRadio                           radio;
	private final NpcMarkManager                     marks;
	private final DownedTargetFilter                 downed;
	private final ToIntFunction<Player>              levelOf;
	private final LongSupplier                       clock;
	private final Function<Location, Optional<NPC>>  dogNpcs;
	private final BiFunction<NPC, Location, K9Dog>   dogOf;
	private final Map<UUID, K9Unit>                  units    = new HashMap<>();
	private final Map<UUID, ScentTrail>              trails   = new HashMap<>();
	private final Map<UUID, CopGroup>                dogChase = new HashMap<>();
	private       boolean                            disabled;
	private       boolean                            started;
	private final Map<UUID, Long>                    retryAt  = new HashMap<>();

	K9Controller(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CopRadio radio, NpcMarkManager marks, DownedTargetFilter downed, ToIntFunction<Player> levelOf,
	             LongSupplier clock, Function<Location, Optional<NPC>> dogNpcs, BiFunction<NPC, Location, K9Dog> dogOf) {
		this.plugin     = plugin;
		this.provider   = provider;
		this.copManager = copManager;
		this.radio      = radio;
		this.spawns     = spawns;
		this.marks      = marks;
		this.downed     = downed;
		this.levelOf    = levelOf;
		this.clock      = clock;
		this.dogNpcs    = dogNpcs;
		this.dogOf      = dogOf;
	}

	K9Controller(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CopRadio radio, NpcMarkManager marks, DownedTargetFilter downed, ToIntFunction<Player> levelOf,
	             LongSupplier clock, Function<Location, Optional<NPC>> dogNpcs) {
		this(plugin, provider, copManager, spawns, radio, marks, downed, levelOf, clock, dogNpcs,
		     new DogFactory(plugin, provider, marks));
	}

	public K9Controller(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                    CopSpawnManager spawns, CopRadio radio, NpcMarkManager marks, DownedTargetFilter downed,
	                    ToIntFunction<Player> levelOf, LongSupplier clock) {
		this(plugin, provider, copManager, spawns, radio, marks, downed, levelOf, clock,
		     at -> NpcSupport.create(EntityType.WOLF, "K9"));
	}

	/** C-77: true while {@code cop} is the handler of a live dog unit; a handler is never mounted. */
	public boolean isHandler(CopNpc cop) {
		for (K9Unit unit : units.values()) {
			if (unit.handler() == cop) return true;
		}
		return false;
	}

	private K9Settings settings() {
		return provider.get().getK9Settings();
	}

	public void tick(Player target, @Nullable CopGroup group) {
		UUID id = target.getUniqueId();
		if (group == null) {
			K9Unit u = units.get(id);
			if (u != null) closeUnit(id, u);
			return;
		}
		K9Settings s = settings();
		if (!s.enabled()) return;
		K9Unit unit = units.get(id);
		if (unit != null) {
			unit.dog().tick();
			unit.dog().refreshBody();
			if (!repairHandler(id, unit)) return;
			runState(target, unit, s, clock.getAsLong());
			return;
		}
		if (disabled) return;
		long now = clock.getAsLong();
		if (dogChase.get(id) == group || now < retryAt.getOrDefault(id, 0L)) return;
		if (levelOf.applyAsInt(target) < s.minLevel() || target.isInsideVehicle()) return;
		CopNpc handler = null;
		for (CopNpc cop : group.getCops()) {
			if (!cop.isValid()) continue;
			if (cop.isMounted()) continue;
			if (cop.getCurrentState() != CopState.PURSUING && cop.getCurrentState() != CopState.COMBAT) continue;
			if (cop.getRole() != null && (cop.getRole().medic() || cop.getRole().commander())) continue;
			if (spawns.watched(cop.getEntity().getLocation())) continue;
			handler = cop;
			break;
		}
		if (handler == null) return;
		Location at = handler.getEntity().getLocation();
		Optional<NPC> made = dogNpcs.apply(at);
		if (made.isEmpty()) {
			log.warn("K9: no wolf body, K9 is off for this run");
			disabled = true;
			return;
		}
		NPC npc = made.get();
		npc.spawn(at);
		if (!npc.isSpawned()) {
			npc.destroy();
			retryAt.put(id, now + 5_000L);
			return;
		}
		K9Dog dog = dogOf.apply(npc, at);
		dog.setTargetFilter(downed);
		dog.refreshBody();
		units.put(id, new K9Unit(group, handler, dog, now));
		dogChase.put(id, group);
		retryAt.remove(id);
		logState(target, units.get(id), at);
	}

	/** Exactly one state handler per tick: a transition inside a handler never runs the next handler. */
	private void runState(Player target, K9Unit unit, K9Settings s, long now) {
		LivingEntity dogBody     = unit.dog().getEntity();
		LivingEntity handlerBody = unit.handler().getEntity();
		if (dogBody == null || handlerBody == null) return;
		Location dogAt     = dogBody.getLocation();
		Location handlerAt = handlerBody.getLocation();
		unit.observe(dogAt);
		switch (unit.state()) {
			case HEEL -> heelTick(target, unit, s, now, dogAt, handlerAt);
			case ATTACK -> attackTick(target, unit, s, now, dogAt);
			case RETURN -> returnTick(target, unit, now, dogAt, handlerAt);
			case TRACK -> trackTick(target, unit, s, now, dogAt, handlerAt);
		}
	}

	private void heelTick(Player target, K9Unit unit, K9Settings s, long now, Location dogAt, Location handlerAt) {
		K9Dog  dog = unit.dog();
		double d   = distance(dogAt, handlerAt);
		if (d > HEEL_RADIUS) {
			boolean fired = unstick(unit, now, dogAt, handlerAt, true);
			dog.navigateTo(handlerAt);
			if (fired) teleportIfStuck(unit, now, dogAt, handlerAt);
		} else {
			dog.pauseNavigation();
			unit.resetStuck();
		}
		if (catchUp(unit, d, dogAt, handlerAt) || !unit.canSend(now)) return;
		Location targetAt = target.getLocation();
		if (!sameWorld(targetAt, handlerAt)) return;
		if (attackAllowed(target, unit.group(), s)
		    && distance(targetAt, handlerAt) <= s.attackRange()
		    && (unit.handler().hasLineOfSight(target) || dog.hasLineOfSight(target))) {
			unit.send(K9Unit.State.ATTACK, targetAt, now, s.checkIntervalSeconds());
			dog.setAngry(true);
			radio.sayAs(unit.group(), unit.handler(), "K9_Attack", Map.of());
			logState(target, unit, dogAt);
			return;
		}
		if (huntOver(target, unit)) return;
		sendTrack(target, unit, s, now, dogAt);
	}

	/** Sends the dog after the scent when the squad has not seen the target for 5 s and the trail has 3 samples. */
	private void sendTrack(Player target, K9Unit unit, K9Settings s, long now, Location dogAt) {
		NpcSquad   squad = unit.group().getSquad();
		ScentTrail trail = trails.get(target.getUniqueId());
		if (squad == null || trail == null) return;
		long age = squad.millisSinceSighting();
		if (age < TRACK_AFTER_MS) return;
		long cursor = age == Long.MAX_VALUE ? 0L : Math.max(0L, now - age);
		ScentTrail.Scent first = trail.after(cursor);
		int count = 0;
		for (ScentTrail.Scent c = first; c != null && count < TRACK_SAMPLES; c = trail.after(c.time())) count++;
		if (count < TRACK_SAMPLES) return;
		unit.send(K9Unit.State.TRACK, first.at(), now, s.checkIntervalSeconds());
		unit.advanceTrack(cursor);
		radio.sayAs(unit.group(), unit.handler(), "K9_Track", Map.of());
		logState(target, unit, dogAt);
	}

	private void attackTick(Player target, K9Unit unit, K9Settings s, long now, Location dogAt) {
		K9Dog dog = unit.dog();
		unit.resetStuck();
		if (huntOver(target, unit)) {
			recall(target, unit, now, dogAt);
			return;
		}
		Location targetAt = target.getLocation();
		if (!sameWorld(dogAt, targetAt)) return;
		if (dog.canSee(target, s.attackRange())) {
			dog.pursue(target, null, s.attackRange());
		} else {
			// T-1061: no sight of his own, so walk to where the squad last saw him, else to where he was sent; never to
			// where he is now (that would be the sight he does not have)
			NpcSquad squad = unit.group().getSquad();
			Location lastKnown = squad == null ? null : squad.lastKnownLocation();
			Location sent = unit.sentSpot();
			if (lastKnown != null && sameWorld(lastKnown, dogAt)) {
				dog.navigateTo(lastKnown);
			} else if (sent != null && sameWorld(sent, dogAt)) {
				dog.navigateTo(sent);
			}
		}
		if (dogAt.distance(targetAt) <= dog.biteReach() && dog.canAttack()) {
			dog.attackEntity(target);
			unit.answer(dogAt, now);
			log.debug("K9 {} bite", target.getName());
		}
	}

	private void trackTick(Player target, K9Unit unit, K9Settings s, long now, Location dogAt, Location handlerAt) {
		if (huntOver(target, unit)) {
			recall(target, unit, now, dogAt);
			return;
		}
		K9Dog    dog      = unit.dog();
		Location targetAt = target.getLocation();
		if (sameWorld(dogAt, targetAt) && dogAt.distance(targetAt) <= s.barkRadius()) {
			found(target, unit, s, now, dogAt, handlerAt, targetAt);
			return;
		}
		ScentTrail trail = trails.get(target.getUniqueId());
		ScentTrail.Scent next = trail == null ? null : trail.after(unit.trackCursor());
		if (next != null && distance(dogAt, next.at()) <= TRACK_ARRIVE) {
			for (ScentTrail.Scent c = next; c != null && distance(dogAt, c.at()) <= TRACK_SKIP; c = trail.after(c.time())) {
				unit.advanceTrack(c.time());
			}
			next = trail.after(unit.trackCursor());
		}
		if (next == null) {
			recall(target, unit, now, dogAt);
			return;
		}
		Location goal = next.at();
		// T-1065/T-1072: a trail head inside a sealed room is unreachable; aim Bark_Radius-2 from him on the dog's side
		if (sameWorld(goal, targetAt) && goal.distance(targetAt) <= s.barkRadius()
		    && sameWorld(dogAt, targetAt) && dogAt.distance(targetAt) > s.barkRadius()) {
			Vector away = dogAt.toVector().subtract(targetAt.toVector());
			away.setY(0);
			if (away.lengthSquared() > 1e-6) {
				goal = targetAt.clone().add(away.normalize().multiply(Math.max(1.0, s.barkRadius() - 2.0)));
				goal.setY(dogAt.getY());
			}
		}
		boolean fired = unstick(unit, now, dogAt, goal, distance(dogAt, goal) > TRACK_ARRIVE);
		dog.navigateTo(goal);
		// the fire count survives the recall, so the RETURN path teleports 2 ticks later; never from TRACK itself
		if (fired && unit.stuckFires() >= STUCK_FIRES_TELEPORT) {
			if (unit.stuckLogDue(now)) {
				log.debug("K9 {} stuck-teleport recall from TRACK fires={}", dog.getNpc().getId(), unit.stuckFires());
			}
			recall(target, unit, now, dogAt);
		}
	}

	/** T-1077: a dog that stood still 2 ticks while its goal is far has its route dropped so navigateTo plans afresh. */
	private boolean unstick(K9Unit unit, long now, Location dogAt, Location goal, boolean goalFar) {
		if (!unit.stuck(goalFar, STILL_EPSILON, STILL_TICKS)) return false;
		K9Dog dog = unit.dog();
		dog.stopNavigation();
		if (unit.stuckLogDue(now)) {
			log.debug("K9 {} stuck state={} moved={} fires={} navStuck={} hopeless={} unreachableMs={} goal={},{},{}",
			          dog.getNpc().getId(), unit.state().name().toLowerCase(Locale.ROOT), unit.lastMoved(),
			          unit.stuckFires(), dog.isNavigationStuck(), dog.isNavigationHopeless(), dog.millisUnreachable(),
			          goal.getBlockX(), goal.getBlockY(), goal.getBlockZ());
		}
		return true;
	}

	/** T-1077: after the 2nd unstick in a row, an unwatched dog is put back beside its handler. */
	private void teleportIfStuck(K9Unit unit, long now, Location dogAt, Location handlerAt) {
		if (unit.stuckFires() < STUCK_FIRES_TELEPORT || spawns.watched(dogAt) || spawns.watched(handlerAt)) return;
		LivingEntity body = unit.dog().getEntity();
		if (body == null) return;
		if (unit.stuckLogDue(now)) {
			log.debug("K9 {} stuck-teleport to handler state={} fires={}", unit.dog().getNpc().getId(),
			          unit.state().name().toLowerCase(Locale.ROOT), unit.stuckFires());
		}
		body.teleport(handlerAt);
		unit.resetStuckFires();
	}

	/** The dog is on him: bark, a silent squad sighting, the handler's report, then attack or come back. */
	private void found(Player target, K9Unit unit, K9Settings s, long now, Location dogAt, Location handlerAt,
	                   Location targetAt) {
		K9Dog    dog   = unit.dog();
		NpcSquad squad = unit.group().getSquad();
		dog.bark();
		if (squad != null) squad.reportSighting(targetAt);
		Location ref = sameWorld(handlerAt, targetAt) ? handlerAt : dogAt;
		radio.sayAs(unit.group(), unit.handler(), "K9_Found",
		            Map.of("distance", String.valueOf(Math.round(distance(ref, targetAt))), "direction",
		                   String.valueOf(radio.compassWord(ref, targetAt))));
		if (attackAllowed(target, unit.group(), s)) {
			unit.send(K9Unit.State.ATTACK, targetAt, now, s.checkIntervalSeconds());
			dog.setAngry(true);
		} else {
			unit.recall(now);
		}
		unit.answer(dogAt, now);
		logState(target, unit, dogAt);
	}

	private boolean huntOver(Player target, K9Unit unit) {
		return !target.isOnline() || target.isInsideVehicle() || levelOf.applyAsInt(target) <= 0 || cuffing(unit.group())
		       || !downed.isAttackable(target) || unit.group().isCeaseFire() || unit.group().isStandoff(radio.now());
	}

	private void returnTick(Player target, K9Unit unit, long now, Location dogAt, Location handlerAt) {
		K9Dog dog = unit.dog();
		dog.setAngry(false);
		double d = distance(dogAt, handlerAt);
		if (d <= HEEL_RADIUS) {
			unit.answer(dogAt, now);
			boolean wasWorried = unit.worried();
			unit.back(now);
			if (wasWorried) radio.sayAs(unit.group(), unit.handler(), "K9_Back", Map.of());
			logState(target, unit, dogAt);
			return;
		}
		boolean fired = unstick(unit, now, dogAt, handlerAt, true);
		dog.navigateTo(handlerAt);
		if (!catchUp(unit, d, dogAt, handlerAt) && fired) teleportIfStuck(unit, now, dogAt, handlerAt);
	}

	/** Teleports a dog more than {@link #CATCH_UP_RADIUS} away when neither body is watched. */
	private boolean catchUp(K9Unit unit, double d, Location dogAt, Location handlerAt) {
		if (d <= CATCH_UP_RADIUS || spawns.watched(dogAt) || spawns.watched(handlerAt)) return false;
		LivingEntity body = unit.dog().getEntity();
		if (body == null) return false;
		body.teleport(handlerAt);
		return true;
	}

	private void recall(Player target, K9Unit unit, long now, Location dogAt) {
		unit.recall(now);
		radio.sayAs(unit.group(), unit.handler(), "K9_Recall", Map.of());
		logState(target, unit, dogAt);
	}

	private boolean attackAllowed(Player target, CopGroup group, K9Settings s) {
		return levelOf.applyAsInt(target) >= s.minLevel() && !copManager.isSearching(target.getUniqueId())
		       && !group.isCeaseFire() && !group.isStandoff(radio.now()) && !cuffing(group) && downed.isAttackable(target);
	}

	private static boolean cuffing(CopGroup group) {
		for (CopNpc cop : group.getCops()) {
			if (cop.isValid() && (cop.getCurrentState() == CopState.CUFFING || cop.getCurrentState() == CopState.GUARDING)) return true;
		}
		return false;
	}

	private static boolean sameWorld(Location a, Location b) {
		return a.getWorld() != null && a.getWorld() == b.getWorld();
	}

	/** Distance in blocks, infinite across worlds (Location.distance throws there). */
	private static double distance(Location a, Location b) {
		return sameWorld(a, b) ? a.distance(b) : Double.MAX_VALUE;
	}

	private void logState(Player target, K9Unit unit, Location at) {
		log.debug("K9 {} state={} handler={} dog={} at={},{},{}", target.getName(),
		          unit.state().name().toLowerCase(Locale.ROOT), unit.handler().getNpc().getId(),
		          unit.dog().getNpc().getId(), at.getBlockX(), at.getBlockY(), at.getBlockZ());
	}

	public void second() {
		long       now = clock.getAsLong();
		K9Settings s   = settings();
		if (!s.enabled()) {
			for (Map.Entry<UUID, K9Unit> e : new HashMap<>(units).entrySet()) closeUnit(e.getKey(), e.getValue());
			trails.clear();
			return;
		}
		retryAt.values().removeIf(t -> t <= now);
		dogChase.entrySet().removeIf(e -> copManager.groupOf(e.getKey()) != e.getValue());
		trails.keySet().removeIf(id -> copManager.groupOf(id) == null);
		for (Player p : plugin.getServer().getOnlinePlayers()) {
			if (copManager.groupOf(p.getUniqueId()) == null) {
				trails.remove(p.getUniqueId());
				continue;
			}
			ScentTrail trail = trails.computeIfAbsent(p.getUniqueId(), k -> new ScentTrail(s.scentSeconds()));
			trail.capacity(s.scentSeconds());
			trail.sample(p.getLocation(), p.isInWater(), now);
		}
		for (Map.Entry<UUID, K9Unit> e : new HashMap<>(units).entrySet()) secondOf(e.getKey(), e.getValue(), s, now);
	}

	/** One unit's share of the 1 Hz body: orphan sweep, vanished dog, handler repair, due check, heel line. */
	private void secondOf(UUID id, K9Unit unit, K9Settings s, long now) {
		Player target = plugin.getServer().getPlayer(id);
		if (target == null || copManager.groupOf(id) != unit.group()) {
			closeUnit(id, unit);
			return;
		}
		if (!unit.dogDown() && !unit.dog().isValid()) {
			if (unit.state() == K9Unit.State.HEEL || unit.worried()) {
				closeUnit(id, unit);
				return;
			}
			unit.dogDownUnseen();
			unit.dog().destroy(marks::removeMark);
		}
		if (!repairHandler(id, unit)) return;
		LivingEntity handlerBody = unit.handler().getEntity();
		if (handlerBody == null) return;
		Location     handlerAt = handlerBody.getLocation();
		LivingEntity dogBody   = unit.dogDown() ? null : unit.dog().getEntity();
		Location     dogAt     = dogBody == null ? null : dogBody.getLocation();
		if (unit.checkDue(now) && !dueCheck(id, target, unit, s, now, dogAt, handlerAt)) return;
		if (unit.state() == K9Unit.State.HEEL && dogAt != null) {
			log.debug("K9 {} heel dist={}", target.getName(), String.format(Locale.ROOT, "%.1f", distance(dogAt, handlerAt)));
		}
	}

	/** Hearing answer, then the check; returns false when the pair was closed. */
	private boolean dueCheck(UUID id, Player target, K9Unit unit, K9Settings s, long now, @Nullable Location dogAt,
	                         Location handlerAt) {
		unit.hear(dogAt, handlerAt, now, s);
		K9Unit.Check result = unit.check(now, s);
		log.debug("K9 {} check out={} silent={} result={}", target.getName(), now - unit.sentAt(),
		          now - unit.lastAnswerAt(), result);
		Location at = dogAt == null ? handlerAt : dogAt;
		if (result == K9Unit.Check.RECALL) {
			recall(target, unit, now, at);
		} else if (result == K9Unit.Check.WORRIED) {
			radio.sayAs(unit.group(), unit.handler(), "K9_Overdue", Map.of());
			Location spot = unit.lastAnswerSpot();
			CopManager.FanOut mode = copManager.fanOutToAttack(unit.group(), spot);
			log.debug("K9 {} fanout spot={} mode={}", target.getName(),
			          spot == null ? "-" : spot.getBlockX() + "," + spot.getBlockY() + "," + spot.getBlockZ(),
			          mode.name().toLowerCase(Locale.ROOT));
			if (unit.dogDown()) {
				closeUnit(id, unit);
				return false;
			}
			unit.recall(now);
			logState(target, unit, at);
		}
		return true;
	}

	public void start() {
		if (started) return;
		started = true;
		plugin.getServer().getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
	}

	public void endAll() {
		for (Map.Entry<UUID, K9Unit> e : new HashMap<>(units).entrySet()) closeUnit(e.getKey(), e.getValue());
		trails.clear();
		dogChase.clear();
		retryAt.clear();
	}

	public @Nullable K9Unit unitOfDog(Entity entity) {
		for (K9Unit u : units.values()) {
			if (u.dog().getEntity() == entity) return u;
		}
		return null;
	}

	public boolean isDog(Entity entity) {
		return unitOfDog(entity) != null;
	}

	public boolean isActive(UUID targetId) {
		return units.containsKey(targetId);
	}

	@Nullable K9Unit unitFor(UUID targetId) {
		return units.get(targetId);
	}

	int scentSize(UUID targetId) {
		ScentTrail t = trails.get(targetId);
		return t == null ? 0 : t.size();
	}

	public void onDogHit(K9Unit unit, Player attacker) {
		copManager.onCopAttackedAlert(unit.handler(), attacker);
	}

	public void onDogDeath(K9Unit unit, @Nullable Player killer) {
		UUID id = idOf(unit);
		if (id == null) return;
		if (seenDeath(unit, settings().answerRadius())) {
			radio.sayAs(unit.group(), unit.handler(), "K9_Down", Map.of());
			if (killer != null) copManager.onCopAttackedAlert(unit.handler(), killer);
			closeUnit(id, unit);
		} else if (unit.worried()) {
			closeUnit(id, unit);
		} else {
			unit.dogDownUnseen();
			unit.dog().destroy(marks::removeMark);
		}
	}

	private boolean seenDeath(K9Unit unit, double radius) {
		if (unit.state() == K9Unit.State.HEEL) return true;
		LivingEntity body = unit.dog().getEntity();
		if (body == null) return false;
		for (CopNpc cop : unit.group().getCops()) {
			if (cop.isValid() && cop.canSee(body, radius)) return true;
		}
		return unit.handler().isValid() && unit.handler().canSee(body, radius);
	}

	private @Nullable UUID idOf(K9Unit unit) {
		for (Map.Entry<UUID, K9Unit> e : units.entrySet()) {
			if (e.getValue() == unit) return e.getKey();
		}
		return null;
	}

	private String nameOf(UUID id) {
		Player p = plugin.getServer().getPlayer(id);
		return p == null ? id.toString() : p.getName();
	}

	/** Drops the pair, logs the closed line and destroys the dog unless an unseen death already did. */
	private void closeUnit(UUID id, K9Unit unit) {
		units.remove(id);
		LivingEntity body = unit.dog().getEntity();
		if (body == null) body = unit.handler().getEntity();
		String at = "-";
		if (body != null) {
			Location l = body.getLocation();
			at = l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ();
		}
		log.debug("K9 {} state=closed handler={} dog={} at={}", nameOf(id), unit.handler().getNpc().getId(),
		          unit.dog().getNpc().getId(), at);
		if (!unit.dogDown()) unit.dog().destroy(marks::removeMark);
	}

	/** Hands the dog to the nearest pursuing cop when its handler is gone; closes the pair when nobody is left. */
	private boolean repairHandler(UUID id, K9Unit unit) {
		CopNpc old = unit.handler();
		if (old.isValid() && !old.isMarkedForRemoval() && unit.group().getCops().contains(old)
		    && old.getCurrentState() != CopState.RETURNING) return true;
		LivingEntity dogBody = unit.dog().getEntity();
		Location     dogAt   = dogBody == null ? null : dogBody.getLocation();
		CopNpc       best    = null;
		double       bestD   = Double.MAX_VALUE;
		for (CopNpc cop : unit.group().getCops()) {
			if (cop == old || !cop.isValid() || cop.isMarkedForRemoval() || cop.isMounted()) continue;
			if (cop.getCurrentState() != CopState.PURSUING && cop.getCurrentState() != CopState.COMBAT) continue;
			if (cop.getRole() != null && (cop.getRole().medic() || cop.getRole().commander())) continue;
			LivingEntity body = cop.getEntity();
			if (body == null) continue;
			double d = dogAt == null ? 0.0 : distance(dogAt, body.getLocation());
			if (best == null || d < bestD) {
				best  = cop;
				bestD = d;
			}
		}
		if (best == null) {
			closeUnit(id, unit);
			return false;
		}
		unit.handOver(best);
		log.debug("K9 {} handover handler={}", nameOf(id), best.getNpc().getId());
		return true;
	}

	/** Default dog factory as a record, so the reflected controller names no Citizens type in a synthetic method. */
	private record DogFactory(JavaPlugin plugin, Supplier<CopConfigProvider> provider, NpcMarkManager marks)
			implements BiFunction<NPC, Location, K9Dog> {

		@Override
		public K9Dog apply(NPC npc, Location at) {
			return new K9Dog(plugin, npc, at, provider.get(), provider.get().getK9Settings(), marks);
		}
	}
}
