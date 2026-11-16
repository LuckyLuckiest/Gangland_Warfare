package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.keystone.bean.BeanLifecycle;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Police raids on a hot turf (0.22.0, P-HEAT-3..6). A raid is PENDING (nobody of the gang on the turf yet) or ACTIVE
 * (members inside are raised to {@code Raid.Stars} and the normal chase machinery sends cops). It ends LOST (a member was
 * jailed: the turf's income pauses), SURVIVED (the duration passed) or LAPSED (nobody came in time); every end resets the
 * turf's heat. Memory only.
 *
 * @since 0.22.0
 */
@CustomLog
public final class RaidService implements BeanLifecycle {

	public enum State {
		PENDING,
		ACTIVE
	}

	public enum Result {
		LOST,
		SURVIVED,
		LAPSED
	}

	/** The world the service acts on, so the logic stays free of Bukkit. */
	public interface Hooks {

		/** The gang's members that are online. */
		List<UUID> onlineMembers(int gangId);

		/** Whether {@code player} stands inside the turf. */
		boolean inside(UUID player, int turfId);

		int wantedLevel(UUID player);

		/** Sets the player's wanted level to {@code stars} with cause RAID. */
		void raiseWanted(UUID player, int stars);

		/** The gang id of {@code player}, -1 for none. */
		int gangOf(UUID player);

		/** Tells every online member of the gang. */
		void announce(int gangId, GangHeatMessages.Key key, TurfPlace turf);

		/** The turf pays no income until {@code untilMillis}. */
		void pauseIncome(int turfId, long untilMillis);
	}

	private static final long MILLIS_PER_MINUTE = 60_000L;

	private final Supplier<GangHeatSettings> settings;
	private final LongSupplier               clock;
	private final GangHeatMeter              meter;
	private final Hooks                      hooks;
	private final Map<Integer, Raid>         raids = new HashMap<>();
	private       BukkitTask                 raidTask;
	private       BukkitTask                 coolTask;

	public RaidService(Supplier<GangHeatSettings> settings, LongSupplier clock, GangHeatMeter meter, Hooks hooks) {
		this.settings = settings;
		this.clock    = clock;
		this.meter    = meter;
		this.hooks    = hooks;
	}

	/** Starts a raid on {@code turf} when its heat is at {@code Raid_At} and none runs there. */
	public void onHeat(TurfPlace turf) {
		GangHeatSettings current = settings.get();
		if (!current.enabled() || raids.containsKey(turf.turfId())) {
			return;
		}
		if (meter.heatOf(turf.turfId()) < current.raidAt()) {
			return;
		}

		Raid raid = new Raid(turf, clock.getAsLong());
		raids.put(turf.turfId(), raid);
		log.info("Police raid on turf {} is pending", turf.name());
		if (hasMemberInside(raid)) {
			activate(raid);
		}
	}

	/** The 1 s tick: activates, raises, lapses or ends every raid. */
	public void tick() {
		long now = clock.getAsLong();
		GangHeatSettings current = settings.get();

		for (Raid raid : List.copyOf(raids.values())) {
			if (raid.state == State.PENDING) {
				if (hasMemberInside(raid)) {
					activate(raid);
				} else if (now - raid.since >= current.pendingMinutes() * MILLIS_PER_MINUTE) {
					end(raid, Result.LAPSED);
				}
			} else if (now - raid.since >= current.raidDurationSeconds() * 1000L) {
				end(raid, Result.SURVIVED);
			} else {
				raiseMembers(raid);
			}
		}
	}

	private boolean hasMemberInside(Raid raid) {
		return hooks.onlineMembers(raid.turf.ownerGangId()).stream().anyMatch(id -> hooks.inside(id, raid.turf.turfId()));
	}

	/** PENDING to ACTIVE: the duration clock starts now, the gang is told and the members inside are raised. */
	private void activate(Raid raid) {
		raid.state = State.ACTIVE;
		raid.since = clock.getAsLong();
		hooks.announce(raid.turf.ownerGangId(), GangHeatMessages.Key.RAID_START, raid.turf);
		long inside = hooks.onlineMembers(raid.turf.ownerGangId()).stream()
				.filter(id -> hooks.inside(id, raid.turf.turfId()))
				.count();
		log.debug("RAID start {} members={}", raid.turf.name(), inside);
		raiseMembers(raid);
	}

	/** Raises every online member inside the turf to {@code Raid.Stars}; a member already higher is left alone. */
	private void raiseMembers(Raid raid) {
		int stars = settings.get().raidStars();
		for (UUID member : hooks.onlineMembers(raid.turf.ownerGangId())) {
			if (hooks.inside(member, raid.turf.turfId()) && hooks.wantedLevel(member) < stars) {
				hooks.raiseWanted(member, stars);
			}
		}
	}

	/** Ends {@code raid}: the turf's heat resets, the gang is told, a LOST raid pauses the income. */
	private void end(Raid raid, Result result) {
		raids.remove(raid.turf.turfId());
		meter.reset(raid.turf.turfId());

		GangHeatMessages.Key key = switch (result) {
			case LOST -> GangHeatMessages.Key.RAID_LOST;
			case SURVIVED -> GangHeatMessages.Key.RAID_SURVIVED;
			case LAPSED -> GangHeatMessages.Key.RAID_LAPSED;
		};
		if (result == Result.LOST) {
			hooks.pauseIncome(raid.turf.turfId(), clock.getAsLong() + settings.get().incomeLossMinutes() * MILLIS_PER_MINUTE);
		}
		hooks.announce(raid.turf.ownerGangId(), key, raid.turf);
		log.debug("RAID end {} result={}", raid.turf.name(), result);
	}

	/** One running raid; {@code since} is the start while PENDING and the activation once ACTIVE. */
	private static final class Raid {

		final TurfPlace turf;
		State           state = State.PENDING;
		long            since;

		Raid(TurfPlace turf, long since) {
			this.turf  = turf;
			this.since = since;
		}
	}

	/** A player was jailed: every ACTIVE raid of his gang is lost. */
	public void onArrested(UUID player) {
		int gangId = hooks.gangOf(player);
		if (gangId < 0) {
			return;
		}

		for (Raid raid : List.copyOf(raids.values())) {
			if (raid.state == State.ACTIVE && raid.turf.ownerGangId() == gangId) {
				end(raid, Result.LOST);
			}
		}
	}

	public Optional<State> stateOf(int turfId) {
		return Optional.ofNullable(raids.get(turfId)).map(raid -> raid.state);
	}

	/** Schedules the 1 s raid tick and the 60 s cooling tick. */
	public void start(JavaPlugin plugin) {
		raidTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
		coolTask = Bukkit.getScheduler().runTaskTimer(plugin, meter::tick, 1200L, 1200L);
	}

	@Override
	public void onShutdown() {
		if (raidTask != null) {
			raidTask.cancel();
			raidTask = null;
		}
		if (coolTask != null) {
			coolTask.cancel();
			coolTask = null;
		}
		raids.clear();
		meter.clear();
	}
}
