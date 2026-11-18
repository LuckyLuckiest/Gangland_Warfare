package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;

/**
 * A K9 pair: the group, its handler, the dog, the errand state and the check-in clock. Pure state on an injected ms
 * clock (every method takes {@code now}); no scheduler, world or entity calls. DESIGN-k9-carrier 2.2/2.3. @since 0.23.0
 */
public final class K9Unit {

	public enum State {
		HEEL, ATTACK, TRACK, RETURN
	}

	public enum Check {
		NONE, RECALL, WORRIED
	}

	public static final long SEND_COOLDOWN_MS = 5_000L;

	private final CopGroup group;
	private       CopNpc   handler;
	private final K9Dog    dog;
	private       State    state = State.HEEL;
	private       boolean  worried;
	private       boolean  dogDown;
	private       Location lastAnswerSpot;
	private       Location sentSpot;
	private       long     trackCursor;
	private       long     sentAt;
	private       long     lastAnswerAt;
	private       long     nextCheckAt;
	private       long     readyAt;
	private       long     returnStartedAt;
	private       Location lastDogAt;
	private       double   lastMoved;
	private       int      stillTicks;
	private       long     stuckLogAt = Long.MIN_VALUE / 2;
	private       int      stuckFires;

	public K9Unit(CopGroup group, CopNpc handler, K9Dog dog, long now) {
		this.group   = group;
		this.handler = handler;
		this.dog     = dog;
	}

	public CopGroup group() {
		return group;
	}

	public CopNpc handler() {
		return handler;
	}

	public K9Dog dog() {
		return dog;
	}

	public State state() {
		return state;
	}

	public boolean worried() {
		return worried;
	}

	public boolean dogDown() {
		return dogDown;
	}

	/** Where the dog last answered, or the spot it was sent toward when it never did. */
	public Location lastAnswerSpot() {
		return lastAnswerSpot;
	}

	/** The spot the dog was sent toward; only {@link #send} sets it, an answer never moves it. */
	public Location sentSpot() {
		return sentSpot;
	}

	/** The scent time the dog walks toward next. */
	public long trackCursor() {
		return trackCursor;
	}

	public long sentAt() {
		return sentAt;
	}

	public long lastAnswerAt() {
		return lastAnswerAt;
	}

	public long nextCheckAt() {
		return nextCheckAt;
	}

	/** HEEL, not dogDown, and the send cooldown is over. */
	public boolean canSend(long now) {
		return state == State.HEEL && !dogDown && now >= readyAt;
	}

	/** ATTACK or TRACK only: sentAt = lastAnswerAt = now, lastAnswerSpot = goal, first check one interval on. */
	public void send(State task, Location goal, long now, int checkIntervalSeconds) {
		if (task != State.ATTACK && task != State.TRACK) throw new IllegalArgumentException("task " + task);
		state          = task;
		sentAt         = now;
		lastAnswerAt   = now;
		lastAnswerSpot = goal;
		sentSpot       = goal;
		nextCheckAt    = now + checkIntervalSeconds * 1000L;
		resetStill();
	}

	public void answer(Location where, long now) {
		lastAnswerAt   = now;
		lastAnswerSpot = where;
	}

	public void advanceTrack(long sampleTime) {
		trackCursor = sampleTime;
	}

	/** RETURN, {@link #returnStartedAt()} = now. */
	public void recall(long now) {
		state           = State.RETURN;
		returnStartedAt = now;
		resetStill();
	}

	public long returnStartedAt() {
		return returnStartedAt;
	}

	/** HEEL, worried cleared, the send cooldown starts. */
	public void back(long now) {
		state   = State.HEEL;
		worried = false;
		readyAt = now + SEND_COOLDOWN_MS;
		resetStill();
		stuckFires = 0;
	}

	/** T-1077: records where the dog stands this tick; {@link #lastMoved()} is the distance since the previous call. */
	public void observe(Location dogAt) {
		boolean same = lastDogAt != null && lastDogAt.getWorld() == dogAt.getWorld();
		lastMoved = same ? lastDogAt.distance(dogAt) : Double.MAX_VALUE;
		lastDogAt = dogAt.clone();
	}

	public double lastMoved() {
		return lastMoved;
	}

	/**
	 * T-1077: counts a tick in which the dog did not move while its goal is far (any other tick zeroes the count).
	 *
	 * @return true, with the count zeroed, once the dog has stood still {@code limit} ticks in a row
	 */
	public boolean stuck(boolean goalFar, double moveEpsilon, int limit) {
		if (!goalFar || lastMoved >= moveEpsilon) {
			stillTicks = 0;
			stuckFires = 0;
			return false;
		}
		if (++stillTicks < limit) return false;
		stillTicks = 0;
		stuckFires++;
		return true;
	}

	/** T-1077: unsticks fired in a row without the dog moving or the goal coming close; recall and send keep it. */
	public int stuckFires() {
		return stuckFires;
	}

	public void resetStuckFires() {
		stuckFires = 0;
	}

	/** Zeroes the still-tick count and the unstick fires, for a tick that does not chase a far goal. */
	public void resetStuck() {
		stillTicks = 0;
		stuckFires = 0;
	}

	/** Whether the stuck debug line may print at {@code now} (at most once per 5 s); records the print. */
	public boolean stuckLogDue(long now) {
		if (now - stuckLogAt < 5_000L) return false;
		stuckLogAt = now;
		return true;
	}

	private void resetStill() {
		stillTicks = 0;
	}

	public void dogDownUnseen() {
		dogDown = true;
	}

	/** The new handler takes over; the errand and its clock carry over untouched. */
	public void handOver(CopNpc newHandler) {
		handler = newHandler;
	}

	/** Whether {@code now} has reached the next check moment (never while HEEL). */
	public boolean checkDue(long now) {
		return state != State.HEEL && now >= nextCheckAt;
	}

	/**
	 * The hearing answer of a due check (the controller calls it before {@link #check}): a live dog ({@code dogAt}
	 * not null) within {@code Answer_Radius} of {@code handlerAt} answers, unless it has been in RETURN for
	 * {@code Return_Seconds} or longer.
	 *
	 * @return whether it was heard
	 */
	public boolean hear(Location dogAt, Location handlerAt, long now, K9Settings s) {
		if (dogAt == null || dogAt.getWorld() != handlerAt.getWorld()) return false;
		if (state == State.RETURN && now - returnStartedAt >= s.returnSeconds() * 1000L) return false;
		if (dogAt.distance(handlerAt) > s.answerRadius()) return false;
		answer(dogAt, now);
		return true;
	}

	/** NONE while HEEL or not due; WORRIED once per errand; RECALL only in ATTACK/TRACK. Advances nextCheckAt. */
	public Check check(long now, K9Settings s) {
		if (!checkDue(now)) return Check.NONE;
		long interval = s.checkIntervalSeconds() * 1000L;
		nextCheckAt += interval * ((now - nextCheckAt) / interval + 1);
		if (now - lastAnswerAt >= s.overdueSeconds() * 1000L && !worried) {
			worried = true;
			return Check.WORRIED;
		}
		if ((state == State.ATTACK || state == State.TRACK) && now - sentAt >= s.returnSeconds() * 1000L) {
			return Check.RECALL;
		}
		return Check.NONE;
	}
}
