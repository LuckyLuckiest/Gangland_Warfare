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

	public K9Unit(CopGroup group, CopNpc handler, K9Dog dog, long now) {
		// TDD stub: no state yet
	}

	public CopGroup group() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public CopNpc handler() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public K9Dog dog() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public State state() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public boolean worried() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public boolean dogDown() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Where the dog last answered, or the spot it was sent toward when it never did. */
	public Location lastAnswerSpot() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The scent time the dog walks toward next. */
	public long trackCursor() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long sentAt() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long lastAnswerAt() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long nextCheckAt() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** HEEL, not dogDown, and the send cooldown is over. */
	public boolean canSend(long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** ATTACK or TRACK only: sentAt = lastAnswerAt = now, lastAnswerSpot = goal, first check one interval on. */
	public void send(State task, Location goal, long now, int checkIntervalSeconds) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void answer(Location where, long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void advanceTrack(long sampleTime) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** RETURN, {@link #returnStartedAt()} = now. */
	public void recall(long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public long returnStartedAt() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** HEEL, worried cleared, the send cooldown starts. */
	public void back(long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void dogDownUnseen() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The new handler takes over; the errand and its clock carry over untouched. */
	public void handOver(CopNpc newHandler) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Whether {@code now} has reached the next check moment (never while HEEL). */
	public boolean checkDue(long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * The hearing answer of a due check (the controller calls it before {@link #check}): a live dog ({@code dogAt}
	 * not null) within {@code Answer_Radius} of {@code handlerAt} answers, unless it has been in RETURN for
	 * {@code Return_Seconds} or longer.
	 *
	 * @return whether it was heard
	 */
	public boolean hear(Location dogAt, Location handlerAt, long now, K9Settings settings) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** NONE while HEEL or not due; WORRIED once per errand; RECALL only in ATTACK/TRACK. Advances nextCheckAt. */
	public Check check(long now, K9Settings settings) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
