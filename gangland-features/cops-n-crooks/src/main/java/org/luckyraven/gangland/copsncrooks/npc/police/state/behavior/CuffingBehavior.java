package org.luckyraven.gangland.copsncrooks.npc.police.state.behavior;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.events.police.CuffedEvent;
import org.luckyraven.gangland.copsncrooks.events.police.DuringCuffingEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopBehavior;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Cop attempts to cuff the target player.
 * <p>
 * Only one cop per group may hold the cuff lock for a given target at a time. The lock is acquired at the start of the
 * wind-up and held through the entire {@link DuringCuffingEvent} sequence. When {@link CopNpc#attemptCuff} succeeds the
 * cop transitions to {@link CopState#RETURNING}; if the target moved out of range before the attempt, the lock is
 * released and the cop returns to {@link CopState#PURSUING}, allowing the next closest cop in the group to acquire the
 * lock.
 */
public class CuffingBehavior implements CopBehavior {

	/** A vehicle that moved no further than this since the previous AI tick stands. */
	private static final double STANDING_BLOCKS = 1.0;

	/** How many AI ticks a cop has to reach a suspect who landed out of his reach when he was taken out. */
	private static final int WALK_UP_TICKS = 4;

	private final double            cuffRadius;
	private final int               maxAttempts;
	private final long              cuffingCooldown;
	private final int               aiTickRate;
	private final CuffLockRegistry  cuffLockRegistry;
	private final DetainmentService detainmentService;
	/** Whether a player is on the post-escape search; a searched player is never cuffed (0.16.1 T-187). */
	private final Predicate<UUID>   searching;

	private final @Nullable CopRadio radio;

	private long cuffingTicks;
	private UUID claimedPlayer;
	/**
	 * Cuff attempts on {@link #failTarget} that failed or that he broke out of; kept across re-entries. Only used for a
	 * cop without a group: a group counts them for all its officers ({@link CopGroup#recordCuffFailure}).
	 */
	private int  failedCuffs;
	private UUID failTarget;
	/** Where the target sat in a vehicle at the previous tick, null when he did not. */
	private Location seatedAt;
	/** He was taken out of a vehicle in this wind-up: once is enough, getting back in does not stop the cuffs. */
	private boolean  takenOut;
	/** AI ticks left to walk up to where he landed; 0 while he is in reach. */
	private int      walkUp;
	/** This wind-up was called in on the radio. */
	private boolean  calledIn;

	public CuffingBehavior(double cuffRadius, int maxAttempts, long cuffingCooldown, int aiTickRate,
	                       CuffLockRegistry cuffLockRegistry, DetainmentService detainmentService,
	                       Predicate<UUID> searching) {
		this(cuffRadius, maxAttempts, cuffingCooldown, aiTickRate, cuffLockRegistry, detainmentService, searching, null);
	}

	/** @param radio where the cop says that he takes the driver out and cuffs him (0.24.0); {@code null}: he is silent */
	public CuffingBehavior(double cuffRadius, int maxAttempts, long cuffingCooldown, int aiTickRate,
	                       CuffLockRegistry cuffLockRegistry, DetainmentService detainmentService,
	                       Predicate<UUID> searching, @Nullable CopRadio radio) {
		this.radio             = radio;
		this.cuffRadius        = cuffRadius;
		this.maxAttempts       = maxAttempts;
		this.cuffingCooldown   = cuffingCooldown;
		this.aiTickRate        = aiTickRate;
		this.cuffLockRegistry  = cuffLockRegistry;
		this.detainmentService = detainmentService;
		this.searching         = searching;

		reset();
	}

	@Override
	public void tick(CopNpc cop) {
		// Cuffing only applies to players; entity targets (hostile civilians) go straight to COMBAT
		if (cop.getTargetPlayerId() == null && cop.getTargetEntity() != null) {
			cop.transitionTo(CopState.COMBAT);
			return;
		}

		Player target = cop.getTargetPlayerId() != null ? Bukkit.getPlayer(cop.getTargetPlayerId()) : null;
		if (target == null || !target.isOnline()) {
			cop.transitionTo(CopState.RETURNING);
			return;
		}

		if (detainmentService.isRestrained(target)) {
			cop.transitionTo(CopState.RETURNING);
			return;
		}

		// The one place every cuff completes: a searched player is never cuffed, whichever squad's cop is on him. The
		// lock (if held) is released by onExit (0.16.1 T-187)
		if (searching.test(target.getUniqueId())) {
			cop.transitionTo(CopState.PURSUING);
			return;
		}

		UUID copId    = cop.getNpc().getUniqueId();
		UUID targetId = target.getUniqueId();
		if (!targetId.equals(failTarget)) {
			failTarget  = targetId;
			failedCuffs = 0;
		}

		if (claimedPlayer == null) {
			if (!cuffLockRegistry.tryAcquire(targetId, copId)) {
				cop.transitionTo(CopState.PURSUING);
				return;
			}

			claimedPlayer = targetId;
			reset();
			cop.stopNavigation();
		} else if (!cuffLockRegistry.isOwner(targetId, copId)) {
			cop.transitionTo(CopState.PURSUING);
			return;
		}

		// Only leave cuffing if the target actually escapes the cuffing zone; breaking out of a started cuff counts
		if (outOfReach(cop, target)) {
			if (walkUp == 0) {
				failCuff(cop, targetId);
				return;
			}
			walkUp--;
			if (cuffingTicks > 0) cuffingTicks--;
			cop.navigateTo(target.getLocation());
			return;
		}
		if (walkUp > 0) {
			walkUp = 0;
			cop.stopNavigation();
		}

		callIn(cop, target);
		if (cuffingTicks > 0) takeOut(cop, target);
		if (cuffingTicks > 0) {
			// Pass remaining time in game ticks so the listener's seconds display is accurate
			long remainingGameTicks = cuffingTicks * aiTickRate;
			var duringCuffingEvent = new DuringCuffingEvent(cop, target, cuffRadius, maxAttempts,
			                                                cuffingCooldown * aiTickRate, remainingGameTicks);
			Bukkit.getPluginManager().callEvent(duringCuffingEvent);
			cuffingTicks--;
			return;
		}

		// Wind-up complete - attempt the cuff
		boolean success = cop.attemptCuff(target);

		if (success) {
			CopGroup group = cop.getGroup();
			ArrestOrigin origin = (group != null && target.getUniqueId().equals(group.getTargetPlayerId())
			                       && group.isCeaseFire()) ? ArrestOrigin.SURRENDERED : ArrestOrigin.CUFFED;
			var cuffedEvent = new CuffedEvent(cop, target, cuffRadius, maxAttempts, origin);
			Bukkit.getPluginManager().callEvent(cuffedEvent);
			// Transfer cuff-lock ownership to the GUARDING state without releasing:
			// clear claimedPlayer so onExit's releaseLock() is a no-op, then stash the
			// target on the cop for GuardingBehavior to pick up.
			UUID cuffedTargetId = claimedPlayer;
			claimedPlayer = null;
			failedCuffs   = 0;
			if (cop.getGroup() != null) cop.getGroup().resetCuffFailures(cuffedTargetId);
			cop.setGuardedPlayerId(cuffedTargetId);
			cop.transitionTo(CopState.GUARDING);
			return;
		}

		// Target moved out of range or lost LOS at the last moment.
		// Release the lock and return to pursuit so the next closest cop may try.
		failCuff(cop, targetId);
	}

	private boolean outOfReach(CopNpc cop, Player target) {
		return cop.distanceTo(target) > cuffRadius || !cop.hasLineOfSight(target);
	}

	/**
	 * A target who sits in a vehicle that stands (0.24.0) is taken out of it, once per wind-up, and the wind-up goes on: it
	 * costs no tick, and one who gets back in is taken out by the cuffs. A moving driver is not pulled out: he drives out
	 * of reach, or the cuffs that go on take him out. A cop that no longer reaches him where he landed keeps the cuff lock
	 * and walks up to him.
	 */
	private void takeOut(CopNpc cop, Player target) {
		if (takenOut) return;
		if (target.getVehicle() == null) {
			seatedAt = null;
			return;
		}

		Location before = seatedAt;
		seatedAt = target.getLocation();
		if (before == null || !Objects.equals(before.getWorld(), seatedAt.getWorld())
		    || before.distanceSquared(seatedAt) > STANDING_BLOCKS * STANDING_BLOCKS) {
			return;
		}
		boolean car = detainmentService.carType(target.getVehicle()).isPresent();
		if (!detainmentService.takeOutOfVehicle(target, "cuffing")) return;

		takenOut = true;
		if (car && radio != null) radio.sayAs(CopRadio.groupFor(cop, target), cop, "Out_Of_Car", Map.of());
		if (outOfReach(cop, target)) walkUp = WALK_UP_TICKS;
	}

	/**
	 * Says once per wind-up, on its first tick with the target on foot or on the tick after he was taken out, that the
	 * cuffing starts (0.24.0). Past the squad and player gaps: {@code Out_Of_Car} was said half a second before.
	 */
	private void callIn(CopNpc cop, Player target) {
		if (calledIn || radio == null || (target.getVehicle() != null && !takenOut)) return;

		calledIn = true;
		UUID targetId = target.getUniqueId();
		radio.sayAsLater(CopRadio.groupFor(cop, target), cop, "Cuffing", Map.of(), 0, () -> targetId.equals(claimedPlayer));
	}

	/**
	 * A cuff failed or the target broke out of it: back to pursuit, or, after {@code Max_Cuff_Attempts} of them, he is
	 * resisting and the group fights (CJ-23). The escapes are counted per group, not per officer: the cuff lock passes
	 * to whichever surrounding officer takes it next.
	 */
	private void failCuff(CopNpc cop, UUID targetId) {
		CopGroup group = cop.getGroup();
		boolean  resisting;
		if (group != null) {
			resisting = group.recordCuffFailure(targetId, maxAttempts);
		} else {
			resisting = ++failedCuffs >= maxAttempts;
			if (resisting) failedCuffs = 0;
		}
		if (!resisting) {
			cop.transitionTo(CopState.PURSUING);
			return;
		}

		if (group != null) group.escalate(targetId);
		cop.setCombatForced(true);
		cop.transitionTo(CopState.COMBAT);
	}

	@Override
	public void onEnter(CopNpc cop) {
		UUID targetId = cop.getTargetPlayerId();
		if (targetId == null) {
			cop.transitionTo(CopState.PURSUING);
			return;
		}

		// Brand-new reservation: always restart from the beginning of the cuff wind-up
		claimedPlayer = null;
		reset();
		cop.stopNavigation();
	}

	@Override
	public void onExit(CopNpc cop) {
		releaseLock(cop);
		reset();
	}

	private void releaseLock(CopNpc cop) {
		UUID targetId = claimedPlayer;

		if (targetId == null) return;

		cuffLockRegistry.release(targetId, cop.getNpc().getUniqueId());
		claimedPlayer = null;
	}

	private void reset() {
		this.cuffingTicks = cuffingCooldown;
		this.seatedAt     = null;
		this.takenOut     = false;
		this.walkUp       = 0;
		this.calledIn     = false;
	}
}
