package org.luckyraven.gangland.copsncrooks.detainment.transport;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The escorted walk from a cuff to the station jail (0.22.0 lane transport, P-TRANS-1..6): a driver cop and
 * {@code Escort_Size} escorts lead the prisoner, on a leash, to the nearest station that has a jail. Asked first by
 * {@code TransitService.schedule}; anything that cannot work answers a fallback reason and the shipped timer runs.
 * A leg whose spawn spot is beyond the leash opens a pickup phase: the lead walks to the prisoner with no leash teleport
 * until they meet or 30 s pass (0.23.1 P-TRN-1). Legs are memory only. The sync tick runs every 10 ticks on the main thread.
 *
 * @since 0.22.0
 */
@CustomLog
public class TransportService implements BeanLifecycle {

	private static final double ARRIVAL_RADIUS    = 3.0;
	private static final long   PICKUP_MAX_MS     = 30_000L;
	private static final long   TICK_PERIOD_TICKS = 10L;

	/** Fallback reasons, as logged ({@code TRANSPORT fallback <p> reason=<r>}). */
	public static final String FALLBACK_DISABLED       = "disabled";
	public static final String FALLBACK_CITIZENS       = "citizens";
	public static final String FALLBACK_NO_STATION     = "no_station";
	public static final String FALLBACK_HUNTER_CAPTURE = "hunter_capture";
	public static final String FALLBACK_NO_SPAWN_SPOT  = "no_spawn_spot";
	public static final String FALLBACK_SPAWN_FAILED   = "spawn_failed";
	public static final String FALLBACK_ALREADY        = "already";

	/** How a leg ended. Only {@link #ARRIVE} and {@link #TIMEOUT} commit, only {@link #RESCUED} releases. */
	public enum End {
		ARRIVE, TIMEOUT, RESCUED, RESCUE_CLICK, QUIT, CANCEL, RELOAD, SHUTDOWN
	}

	/** The answer to {@link #start}: the leg that began, or why the shipped timer must run instead. */
	public record Outcome(@Nullable TransportLeg leg, @Nullable String fallbackReason) {

		public static Outcome started(TransportLeg leg) {
			return new Outcome(leg, null);
		}

		public static Outcome fallback(String reason) {
			return new Outcome(null, reason);
		}

		public boolean isStarted() {
			return leg != null;
		}
	}

	/**
	 * What the service hands a prisoner to when a leg ends: {@code commit} on arrival and timeout (intake, once),
	 * {@code release} on a rescue, {@code handBack} on a reload (the shipped timer takes the prisoner over).
	 */
	public record Exits(Consumer<Player> commit, BiConsumer<Player, ReleaseReason> release,
	                    Consumer<Player> handBack) {
	}

	private final JavaPlugin                     plugin;
	private final Supplier<TransportSettings>    settings;
	private final StationRegistry                stations;
	private final CopSpawnManager                spawner;
	private final NpcMarkManager                 markManager;
	private final DetainmentRegistry             detainmentRegistry;
	private final DetainmentService              detainmentService;
	private final TransportAlerts                alerts;
	private final TransportMessages              messages;
	private final Function<UUID, Player>         onlinePlayers;
	private final BooleanSupplier                citizensAvailable;
	private final LongSupplier                   clock;
	private final Exits                          exits;
	private final Map<UUID, TransportLeg>        legs = new LinkedHashMap<>();
	private       BukkitTask                     task;
	private       Function<UUID, CopGroup>       groupLookup = id -> null;

	public TransportService(JavaPlugin plugin, Supplier<TransportSettings> settings, StationRegistry stations,
	                        CopSpawnManager spawner, NpcMarkManager markManager,
	                        DetainmentRegistry detainmentRegistry, DetainmentService detainmentService,
	                        TransportAlerts alerts, TransportMessages messages, Function<UUID, Player> onlinePlayers,
	                        BooleanSupplier citizensAvailable, LongSupplier clock, Exits exits) {
		this.plugin              = plugin;
		this.settings            = settings;
		this.stations            = stations;
		this.spawner             = spawner;
		this.markManager         = markManager;
		this.detainmentRegistry  = detainmentRegistry;
		this.detainmentService   = detainmentService;
		this.alerts              = alerts;
		this.messages            = messages;
		this.onlinePlayers       = onlinePlayers;
		this.citizensAvailable   = citizensAvailable;
		this.clock               = clock;
		this.exits               = exits;
	}

	/** Maps a target to its cop squad, so a cease-fire squad stands its escort down. Null restores the default. */
	public void setGroupLookup(@Nullable Function<UUID, CopGroup> lookup) {
		this.groupLookup = lookup == null ? id -> null : lookup;
	}

	/** The attacker is out of the fight: a leg cop fighting them goes back to TRANSPORTING. Other fights are kept. */
	public void releaseAttacker(UUID attackerId) {
		for (TransportLeg leg : legs.values()) {
			for (CopNpc cop : leg.liveCops()) {
				if (attackerId.equals(cop.getTargetPlayerId())) {
					cop.setTargetPlayerId(null);
					cop.setCombatForced(false);
					cop.transitionTo(CopState.TRANSPORTING);
				}
			}
		}
	}

	/** Starts a leg for a freshly cuffed {@code prisoner}, or says why not. Main thread. */
	public Outcome start(Player prisoner) {
		UUID id = prisoner.getUniqueId();
		if (legs.containsKey(id)) {
			return fallback(prisoner, FALLBACK_ALREADY);
		}

		TransportSettings current = settings.get();
		if (!current.enabled()) {
			return fallback(prisoner, FALLBACK_DISABLED);
		}
		if (!citizensAvailable.getAsBoolean()) {
			return fallback(prisoner, FALLBACK_CITIZENS);
		}

		DetainedPlayer row = detainmentRegistry.getDetainedPlayers().get(id);
		if (row != null && row.originOrDefault() == ArrestOrigin.DEAD_OR_ALIVE) {
			return fallback(prisoner, FALLBACK_HUNTER_CAPTURE);
		}

		Station station = pickStation(prisoner.getLocation(), current.maxDistance());
		if (station == null) {
			return fallback(prisoner, FALLBACK_NO_STATION);
		}

		Location spot = spawner.unwatchedNear(prisoner.getLocation());
		if (spot == null) {
			return fallback(prisoner, FALLBACK_NO_SPAWN_SPOT);
		}

		int          tier  = Math.max(1, spawner.getTierForWantedLevel(DetainedPlayer.wantedAtArrestOf(row)));
		List<CopNpc> cops  = new ArrayList<>();
		int          count = 1 + Math.max(0, current.escortSize());
		TransportLeg leg;
		try {
			for (int i = 0; i < count; i++) {
				CopNpc cop = spawner.spawnAtLocation(spot, tier, false);
				if (cop == null) {
					cops.forEach(this::destroy);
					return fallback(prisoner, FALLBACK_SPAWN_FAILED);
				}
				cops.add(cop);
			}

			for (CopNpc cop : cops) {
				cop.transitionTo(CopState.TRANSPORTING); // never setGroup: D-22-68
			}
			CopNpc driver = cops.get(0);
			driver.setGuardedPlayerId(id);

			leg = new TransportLeg(id, driver, new ArrayList<>(cops.subList(1, cops.size())), station,
			                       clock.getAsLong());
			legs.put(id, leg);
		} catch (RuntimeException e) {
			cops.forEach(this::destroy);
			legs.remove(id);
			throw e;
		}

		// across worlds there is no distance to measure: the spawn spot is beyond the leash by definition
		Location prisonerAt = prisoner.getLocation();
		if (!Objects.equals(spot.getWorld(), prisonerAt.getWorld())
		    || spot.distance(prisonerAt) > current.leashDistance()) {
			leg.beginPickup();
		}

		alerts.announce(leg);
		prisoner.sendMessage(messages.format(TransportMessages.Key.PRISONER_TITLE,
		                                     Map.of("station", String.valueOf(station.getName()))));
		log.debug("TRANSPORT start {} station={} escort={}", prisoner.getName(), station.getId(), count - 1);
		return Outcome.started(leg);
	}

	private Outcome fallback(Player prisoner, String reason) {
		log.debug("TRANSPORT fallback {} reason={}", prisoner.getName(), reason);
		return Outcome.fallback(reason);
	}

	/** The nearest station with a jail in {@code from}'s world within {@code max} blocks (horizontal, inclusive). */
	private @Nullable Station pickStation(Location from, double max) {
		Station best  = null;
		double  bestD = Double.MAX_VALUE;
		for (Station station : stations.all()) {
			Location at = station.getLocation();
			if (station.getJailId() == null || at == null || !Objects.equals(at.getWorld(), from.getWorld())) {
				continue;
			}
			double dx = at.getX() - from.getX();
			double dz = at.getZ() - from.getZ();
			double d  = Math.sqrt(dx * dx + dz * dz);
			if (d <= max && d < bestD) {
				bestD = d;
				best  = station;
			}
		}
		return best;
	}

	private void destroy(CopNpc cop) {
		cop.destroy(entity -> markManager.removeMark(entity));
	}

	/** Ends the prisoner's leg, if any (idempotent): despawns its cops and runs the exit {@code reason} calls for. */
	public void end(UUID prisonerId, End reason) {
		end(prisonerId, reason, null);
	}

	/** As {@link #end(UUID, End)}, but leaves {@code skipDestroy}'s body for the caller to remove (the wiping death). */
	private void end(UUID prisonerId, End reason, @Nullable CopNpc skipDestroy) {
		TransportLeg leg = legs.remove(prisonerId);
		if (leg == null) {
			return;
		}

		for (CopNpc cop : leg.cops()) {
			if (cop != skipDestroy) {
				destroy(cop);
			}
		}

		Player prisoner = onlinePlayers.apply(prisonerId);
		if (prisoner == null) {
			return;
		}

		switch (reason) {
			case ARRIVE -> {
				prisoner.sendMessage(messages.format(TransportMessages.Key.ARRIVED, stationName(leg)));
				log.debug("TRANSPORT arrive {}", prisoner.getName());
				exits.commit().accept(prisoner);
			}
			case TIMEOUT -> exits.commit().accept(prisoner);
			case RESCUED -> {
				prisoner.sendMessage(messages.format(TransportMessages.Key.RESCUED, stationName(leg)));
				log.debug("TRANSPORT rescued {}", prisoner.getName());
				exits.release().accept(prisoner, ReleaseReason.RESCUED);
			}
			case RESCUE_CLICK -> log.debug("TRANSPORT rescued {}", prisoner.getName());
			case RELOAD -> exits.handBack().accept(prisoner);
			default -> {
			}
		}
		if (reason != End.ARRIVE && reason != End.RESCUED && reason != End.RESCUE_CLICK) {
			log.debug("TRANSPORT end {} reason={}", prisoner.getName(), reason);
		}
	}

	public boolean hasLeg(UUID prisonerId) {
		return legs.containsKey(prisonerId);
	}

	public @Nullable TransportLeg legOf(UUID prisonerId) {
		return legs.get(prisonerId);
	}

	/** The leg cop whose body is {@code entity}: the {@code CopManager.addCopResolver} function. */
	public @Nullable CopNpc legCopOf(@Nullable Entity entity) {
		for (TransportLeg leg : legs.values()) {
			CopNpc cop = leg.copOf(entity);
			if (cop != null) {
				return cop;
			}
		}
		return null;
	}

	/** A leg cop died (fed by {@code CopDeathEvent}): counts toward the wipe check at once. */
	public void onCopDeath(CopNpc cop) {
		for (TransportLeg leg : new ArrayList<>(legs.values())) {
			if (leg.cops().contains(cop)) {
				leg.markDead(cop);
				if (leg.wiped()) {
					end(leg.getPrisonerId(), End.RESCUED, cop);
					Bukkit.getScheduler().runTaskLater(plugin, () -> destroy(cop), 1L);
				}
				return;
			}
		}
	}

	/** The 10-tick sync tick: prune, wipe, pickup, arrival, timeout, leash, walk, alerts. */
	public void tick() {
		TransportSettings current = settings.get();
		for (TransportLeg leg : new ArrayList<>(legs.values())) {
			UUID   id       = leg.getPrisonerId();
			Player prisoner = onlinePlayers.apply(id);
			if (prisoner == null || !detainmentService.isHandcuffed(prisoner)) {
				end(id, End.CANCEL);
				continue;
			}
			if (leg.wiped()) {
				end(id, End.RESCUED);
				continue;
			}

			CopNpc   lead   = leg.lead();
			Location leadAt = lead == null || lead.getEntity() == null ? null : lead.getEntity().getLocation();

			if (leadAt != null && !leg.isPickingUp() && arrived(leadAt, leg.getStation().getLocation())) {
				end(id, End.ARRIVE);
				continue;
			}
			if (clock.getAsLong() - leg.getStartedAt() >= current.maxSeconds() * 1000L) {
				end(id, End.TIMEOUT);
				continue;
			}
			if (leadAt == null) {
				continue;
			}

			Location prisonerAt = prisoner.getLocation();
			boolean  sameWorld  = Objects.equals(prisonerAt.getWorld(), leadAt.getWorld());
			if (leg.isPickingUp()) {
				long after = clock.getAsLong() - leg.getStartedAt();
				if (sameWorld && prisonerAt.distance(leadAt) <= current.leashDistance()) {
					leg.endPickup();
					log.debug("TRANSPORT pickup {} result=reached after={}", prisoner.getName(), after);
				} else if (after >= PICKUP_MAX_MS) {
					leg.endPickup();
					log.debug("TRANSPORT pickup {} result=timeout after={}", prisoner.getName(), after);
				}
			}

			// across worlds there is no distance to measure: the prisoner is beyond the leash by definition
			if (!leg.isPickingUp() && (!sameWorld || prisonerAt.distance(leadAt) > current.leashDistance())) {
				Location to = leadAt.clone();
				to.setYaw(prisonerAt.getYaw());
				to.setPitch(prisonerAt.getPitch());
				prisoner.teleport(to);
			}

			for (CopNpc cop : leg.liveCops()) {
				if (cop.getCurrentState() == CopState.COMBAT) {
					UUID   targetId = cop.getTargetPlayerId();
					Player target   = targetId == null ? null : onlinePlayers.apply(targetId);
					if (target != null && target.isOnline() && !target.isDead() && !ceaseFire(targetId)) {
						cop.tick(target);
						continue;
					}
					cop.setTargetPlayerId(null);
				}
				cop.setCombatForced(false);
				cop.transitionTo(CopState.TRANSPORTING);
				cop.navigateTo(cop == lead ? (leg.isPickingUp() ? prisonerAt : leg.getStation().getLocation()) : leadAt);
				cop.tick(null);
			}
			alerts.tick(leg);
		}
	}

	/**
	 * A target whose squad is standing down (cease-fire) or holding a standoff (C-66 Q4) is not a live fight for
	 * the escort.
	 */
	private boolean ceaseFire(UUID targetId) {
		CopGroup group = groupLookup.apply(targetId);
		return group != null && (group.isCeaseFire() || group.isStandoff(clock.getAsLong()));
	}

	/** Inclusive 3 blocks, horizontal, same world: the same measure {@link #pickStation} uses. */
	private static boolean arrived(Location from, @Nullable Location station) {
		if (station == null || !Objects.equals(from.getWorld(), station.getWorld())) {
			return false;
		}
		double dx = station.getX() - from.getX();
		double dz = station.getZ() - from.getZ();
		return dx * dx + dz * dz <= ARRIVAL_RADIUS * ARRIVAL_RADIUS;
	}

	private static Map<String, String> stationName(TransportLeg leg) {
		return Map.of("station", String.valueOf(leg.getStation().getName()));
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		if (task != null) {
			return;
		}
		task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_PERIOD_TICKS, TICK_PERIOD_TICKS);
	}

	@Override
	public void onClear() {
		cancelTask();
		endAll(End.RELOAD);
	}

	@Override
	public void onShutdown() {
		cancelTask();
		endAll(End.SHUTDOWN);
	}

	private void cancelTask() {
		if (task != null) {
			task.cancel();
			task = null;
		}
	}

	private void endAll(End reason) {
		for (UUID id : new ArrayList<>(legs.keySet())) {
			end(id, reason);
		}
	}
}
