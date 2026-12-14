package org.luckyraven.gangland.turf.listener;

import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserLookupContract;
import org.luckyraven.gangland.gang.Gang;
import org.luckyraven.gangland.gang.contract.GangLookupContract;
import org.luckyraven.gangland.turf.capture.CaptureSettings;
import org.luckyraven.gangland.turf.config.TurfMessages;
import org.luckyraven.gangland.turf.config.TurfRules;
import org.luckyraven.gangland.turf.contract.TurfMessageContract;
import org.luckyraven.gangland.turf.data.CuboidRegion;
import org.luckyraven.gangland.turf.data.Turf;
import org.luckyraven.gangland.turf.data.TurfGeometry;
import org.luckyraven.gangland.turf.data.TurfRuntimeState;
import org.luckyraven.gangland.turf.events.TurfCaptureFailedEvent;
import org.luckyraven.gangland.turf.events.TurfCaptureProgressEvent;
import org.luckyraven.gangland.turf.events.TurfCaptureStartEvent;
import org.luckyraven.gangland.turf.events.TurfCapturedEvent;
import org.luckyraven.gangland.turf.events.TurfDefenderDownEvent;
import org.luckyraven.gangland.turf.manager.TurfManager;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Turf alerts that reach a gang wherever its members are online (any world). Four kinds:
 *
 * <ul>
 *   <li><b>Start</b> - owners get the attacker count and side ("3 Rats from the NE"); allies of the owner get the
 *   start line only. Unclaimed turfs stay silent.</li>
 *   <li><b>Half the guards down</b> - owners, once per contest, on the first defender-down event with
 *   {@code remaining * 2 <= deployed}.</li>
 *   <li><b>Last stand</b> - owners, once per contest, when progress crosses 75.</li>
 *   <li><b>Outcome</b> - always sent: held/attack failed for DEFENDED, "abandoned" to the owners and "you abandoned"
 *   to the attackers for ABANDONED, stalled for STALLED, lost/taken for a completed capture. OVER_CAP tells only the
 *   attackers why the capture stopped, with their turf cap. CANCELLED (an admin action) tells nobody.</li>
 * </ul>
 *
 * <p>Kinds one to three are throttled to one line per turf per player per kind per {@link #THROTTLE_MS} milliseconds. Per-contest
 * flags reset on a new start and on every outcome. The server-wide capture broadcast stays gated by
 * {@code Capture.Broadcast_Globally}.
 */
@ListenerHandler
@RequiredArgsConstructor
public final class TurfCaptureNotifier implements Listener {

	private static final long   THROTTLE_MS  = 10_000L;
	private static final double LAST_STAND   = 75.0;

	private final TurfMessageContract messages;
	private final GangLookupContract  gangs;
	private final UserLookupContract  users;
	private final CaptureSettings     settings;
	private final TurfMessages        text;
	private final TurfManager         turfs;
	private final TurfRules           rules;

	// ponytail: lastSent keeps one entry per player per turf touched and is never pruned; add a logout prune if it grows.
	private final Map<String, Long> lastSent           = new HashMap<>();
	private final Set<Integer>      halfAnnounced      = new HashSet<>();
	private final Set<Integer>      lastStandAnnounced = new HashSet<>();
	// ponytail: fixed 15-minute quiet window; a turf_settings.yml knob if owners ask for one.
	private static final long OUTCOME_QUIET_MS = 15 * 60_000L;
	private final Map<String, Long> lastOutcome = new HashMap<>();

	private LongSupplier clock = System::currentTimeMillis;

	void setClock(LongSupplier clock) {
		this.clock = clock;
	}

	@EventHandler
	public void onCaptureStart(TurfCaptureStartEvent event) {
		Turf turf = event.getTurf();
		int turfId = turf.getId();
		clearContest(turfId);

		Integer ownerId = turf.getOwnerGangId();
		Gang owner = ownerId == null ? null : gangs.findById(ownerId);
		if (owner == null) {
			return;
		}

		Gang challenger = event.getChallengerGang();
		// T-751: a contest that keeps restarting on the same turf by the same gang tells the owners once per quiet window
		long now = clock.getAsLong();
		Long previous = lastOutcome.put(turfId + "|" + challenger.getId() + "|START", now);
		if (previous != null && now - previous < OUTCOME_QUIET_MS) {
			return;
		}
		int count = Math.max(1, challengerCount(turfId, challenger.getId()));
		String direction = direction(turf, challenger);
		String turfName = turf.getDisplayName();
		String challengerName = GangDisplayNameResolver.resolve(challenger);
		String ownerName = GangDisplayNameResolver.resolve(owner);

		String ownerLine = direction.isEmpty() ?
		                   text.text("Alerts.Start_No_Side", "&c%turf% is under attack! &f%count% %gang%",
		                             "turf", turfName, "count", count, "gang", challengerName) :
		                   text.text("Alerts.Start", "&c%turf% is under attack! &f%count% %gang% &cfrom the %direction%",
		                             "turf", turfName, "count", count, "gang", challengerName,
		                             "direction", direction);
		String allyLine = text.text("Alerts.Start_Ally", "&e%turf% &7(%owner%) &eis under attack by %gang%",
		                            "turf", turfName, "owner", ownerName, "gang", challengerName);

		for (Player online : Bukkit.getOnlinePlayers()) {
			Integer memberOf = gangIdOf(online);
			if (memberOf == null) {
				continue;
			}
			if (memberOf == owner.getId()) {
				sendThrottled(online, turfId, "start", ownerLine);
			} else if (isAllyOf(memberOf, owner)) {
				sendThrottled(online, turfId, "start", allyLine);
			}
		}
	}

	@EventHandler
	public void onDefenderDown(TurfDefenderDownEvent event) {
		int turfId = event.turfId();
		Turf turf = turfs.get(turfId);
		if (turf == null || turf.getOwnerGangId() == null) {
			return;
		}
		if (event.remaining() * 2 > event.deployed()) {
			return;
		}
		if (!halfAnnounced.add(turfId)) {
			return;
		}
		String line = text.text("Alerts.Half_Guards", "&eHalf the guards at %turf% are down",
		                        "turf", turf.getDisplayName());
		sendToGang(turf.getOwnerGangId(), turf, line, "half");
	}

	@EventHandler
	public void onCaptureProgress(TurfCaptureProgressEvent event) {
		Turf turf = event.getTurf();
		if (event.getProgress() < LAST_STAND) {
			return;
		}
		Integer ownerId = turf.getOwnerGangId();
		if (ownerId == null) {
			return;
		}
		if (!lastStandAnnounced.add(turf.getId())) {
			return;
		}
		String line = text.text("Alerts.Last_Stand", "&cLast stand at %turf% &7- %progress%%",
		                        "turf", turf.getDisplayName(), "progress", (int) event.getProgress());
		sendToGang(ownerId, turf, line, "laststand");
	}

	@EventHandler
	public void onCaptured(TurfCapturedEvent event) {
		Turf turf = event.getTurf();
		clearContest(turf.getId());
		String turfName = turf.getDisplayName();

		if (event.getOldOwner() != null) {
			String lost = text.text("Alerts.Lost", "&c%turf% lost to %gang%",
			                        "turf", turfName, "gang", GangDisplayNameResolver.resolve(event.getNewOwner()));
			sendToGang(event.getOldOwner().getId(), turf, lost, null);
		}
		String taken = text.text("Alerts.Taken", "&aYou took %turf%", "turf", turfName);
		sendToGang(event.getNewOwner().getId(), turf, taken, null);

		if (!settings.isBroadcastCaptureGlobally()) {
			return;
		}
		String oldName = event.getOldOwner() == null ?
		                 "Unclaimed" :
		                 GangDisplayNameResolver.resolve(event.getOldOwner());
		messages.broadcast("TURF_CAPTURED_BROADCAST",
		                   "turf", turfName,
		                   "gang", GangDisplayNameResolver.resolve(event.getNewOwner()),
		                   "old_gang", oldName);
	}

	@EventHandler
	public void onCaptureFailed(TurfCaptureFailedEvent event) {
		Turf turf = event.getTurf();
		clearContest(turf.getId());
		TurfCaptureFailedEvent.Reason reason = event.getReason();
		if (reason == TurfCaptureFailedEvent.Reason.CANCELLED) {
			return;
		}
		Integer attackerId = event.getChallengerGangId();
		if (reason == TurfCaptureFailedEvent.Reason.ABANDONED) {
			lastOutcome.remove(turf.getId() + "|" + attackerId + "|START");
		}
		if (repeatedOutcome(turf.getId(), attackerId, reason)) {
			return;
		}

		Integer ownerId = turf.getOwnerGangId();
		String turfName = turf.getDisplayName();

		if (reason == TurfCaptureFailedEvent.Reason.STALLED) {
			String stalled = text.text("Alerts.Stalled", "&7%turf%: the attack stalled", "turf", turfName);
			if (ownerId != null) {
				sendToGang(ownerId, turf, stalled, null);
			}
			if (attackerId != null) {
				sendToGang(attackerId, turf, stalled, null);
			}
			return;
		}

		if (reason == TurfCaptureFailedEvent.Reason.OVER_CAP) {
			if (attackerId != null) {
				String capped = text.text("Alerts.Over_Cap", "&c%turf%: capture stopped, your gang reached its turf cap (%cap%).",
				                          "turf", turfName, "cap", capOf(attackerId));
				sendToGang(attackerId, turf, capped, null);
			}
			return;
		}

		if (reason == TurfCaptureFailedEvent.Reason.ABANDONED) {
			if (ownerId != null) {
				String abandoned = text.text("Alerts.Abandoned_Owner", "&a%gang% abandoned the attack on %turf%",
				                             "gang", gangName(attackerId), "turf", turfName);
				sendToGang(ownerId, turf, abandoned, null);
			}
			if (attackerId != null) {
				String you = text.text("Alerts.Abandoned_Attacker", "&7You abandoned the attack on %turf%: nobody stayed inside",
				                       "turf", turfName);
				sendToGang(attackerId, turf, you, null);
			}
			return;
		}

		// DEFENDED
		if (ownerId != null) {
			String held = text.text("Alerts.Held", "&a%turf% held &7against %gang%",
			                        "turf", turfName, "gang", gangName(attackerId));
			sendToGang(ownerId, turf, held, null);
		}
		if (attackerId != null) {
			String failed = text.text("Alerts.Attack_Failed", "&7Your attack on %turf% failed", "turf", turfName);
			sendToGang(attackerId, turf, failed, null);
		}
	}

	/**
	 * T-271: true when this outcome for this turf and attacker was already told and keeps repeating (sliding window).
	 * Only DEFENDED shares a bucket (HELD); ABANDONED and OVER_CAP are their own buckets, so a DEFENDED does not swallow them.
	 */
	private boolean repeatedOutcome(int turfId, Integer attackerId, TurfCaptureFailedEvent.Reason reason) {
		String bucket = reason == TurfCaptureFailedEvent.Reason.DEFENDED ? "HELD" : reason.name();
		long   now    = clock.getAsLong();
		Long   last   = lastOutcome.put(turfId + "|" + attackerId + "|" + bucket, now);
		return last != null && now - last < OUTCOME_QUIET_MS;
	}

	private void clearContest(int turfId) {
		halfAnnounced.remove(turfId);
		lastStandAnnounced.remove(turfId);
	}

	private int challengerCount(int turfId, int challengerId) {
		TurfRuntimeState state = turfs.getRuntimeState(turfId);
		return state.getChallengersInside().getOrDefault(challengerId, 0);
	}

	private String gangName(Integer gangId) {
		return GangDisplayNameResolver.resolve(gangId == null ? null : gangs.findById(gangId));
	}

	/** The turf cap the gang's level allows; a gang that is not found counts as level 0. */
	private int capOf(int gangId) {
		Gang gang = gangs.findById(gangId);
		return rules.cap(gang == null || gang.getLevel() == null ? 0 : gang.getLevel().getLevelValue());
	}

	/**
	 * Compass word from the turf centre to the centroid of the challenger's online members standing inside the turf;
	 * empty when none is found.
	 */
	private String direction(Turf turf, Gang challenger) {
		CuboidRegion region = turf.getRegion();
		int centreX = (region.getMinX() + region.getMaxX()) / 2;
		int centreZ = (region.getMinZ() + region.getMaxZ()) / 2;

		long sumX = 0;
		long sumZ = 0;
		int found = 0;
		for (Player online : Bukkit.getOnlinePlayers()) {
			Integer memberOf = gangIdOf(online);
			if (memberOf == null || memberOf != challenger.getId()) {
				continue;
			}
			Location location = online.getLocation();
			if (!region.contains(location)) {
				continue;
			}
			sumX += location.getBlockX();
			sumZ += location.getBlockZ();
			found++;
		}
		if (found == 0) {
			return "";
		}
		return TurfGeometry.bearing(centreX, centreZ, (int) (sumX / found), (int) (sumZ / found));
	}

	private boolean isAllyOf(int gangId, Gang owner) {
		Gang gang = gangs.findById(gangId);
		return gang != null && gang.isAlly(owner);
	}

	/** Sends the line to every online member of gangId, anywhere. */
	private void sendToGang(int gangId, Turf turf, String line, String throttleKind) {
		for (Player online : Bukkit.getOnlinePlayers()) {
			Integer memberOf = gangIdOf(online);
			if (memberOf == null || memberOf != gangId) {
				continue;
			}
			if (throttleKind != null) {
				sendThrottled(online, turf.getId(), throttleKind, line);
			} else {
				online.sendMessage(line);
			}
		}
	}

	/**
	 * One line per player per turf per kind per window. The kind is part of the key: half-guards and last-stand are
	 * once per contest, so a start line sent seconds earlier must not swallow them (T-285).
	 */
	private void sendThrottled(Player player, int turfId, String kind, String line) {
		String key = player.getUniqueId() + ":" + turfId + ":" + kind;
		long now = clock.getAsLong();
		Long last = lastSent.get(key);
		if (last != null && now - last < THROTTLE_MS) {
			return;
		}
		lastSent.put(key, now);
		player.sendMessage(line);
	}

	/** The gang the player belongs to, or null when gangless or unknown. */
	private Integer gangIdOf(Player player) {
		User<Player> user = users.findByPlayer(player);
		if (user == null || !user.hasGang()) {
			return null;
		}
		return user.getGangId();
	}
}
