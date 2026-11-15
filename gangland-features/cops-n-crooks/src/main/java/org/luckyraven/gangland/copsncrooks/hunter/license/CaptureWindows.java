package org.luckyraven.gangland.copsncrooks.hunter.license;

import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * 0.22.0 C-72 (OWNER ruling): the capture window. When a licensed hunter's lethal hit on his own contract target would
 * not leave the target capturable through the core downed state, the hit does not kill: the target is held downed in
 * the {@code DownedPlayerRegistry} for {@code License.Capture_Window_Seconds}, frozen and untouchable. A capture inside
 * the window stands him up; every other way out is the postponed death, credited to the hunter, exactly once.
 * <p>
 * SKELETON (pre-gate red tests): the pre-gate chunk C72-A implements it.
 *
 * @since 0.22.0
 */
public final class CaptureWindows {

	/** How a window ended. {@code CAPTURED} stands the target up, every other exit is the postponed death. */
	public enum Exit {
		CAPTURED,
		TIMEOUT,
		TARGET_QUIT,
		HUNTER_QUIT,
		HUNTER_DIED,
		HUNTER_RESTRAINED,
		CONTRACT_ENDED,
		RELOAD,
		SHUTDOWN
	}

	/** The Bukkit side effects, a seam so the rules run without a server. */
	public interface Stage {

		/** Puts the target down where he stands (the registry entry is the window's own). */
		void freeze(Player target);

		/** Stands the target back up on his feet where he fell; works with the core respawn off. */
		void standUp(Player target);

		/** The postponed death, credited to {@code hunter}; the target is already out of the downed registry. */
		void kill(Player target, UUID hunter);

		/** True while the player is online. */
		boolean online(UUID player);

		/** True while the player is handcuffed or otherwise restrained. */
		boolean restrained(UUID player);
	}

	public CaptureWindows(Contracts contracts, IntSupplier windowSeconds, LongSupplier clock,
	                      BooleanSupplier coreCapturable, Stage stage, HunterMessages messages) {
		throw new UnsupportedOperationException("C-72 capture window: not implemented");
	}

	/** Opens the window; false when it may not open (not his contract target, core capturable, already open). */
	public boolean open(Player hunter, Player target) {
		throw new UnsupportedOperationException("C-72 capture window: not implemented");
	}

	/** True while {@code target} is inside an open window. */
	public boolean isOpen(UUID target) {
		throw new UnsupportedOperationException("C-72 capture window: not implemented");
	}

	/** Closes the window on {@code target}; false when none was open. Every exit but CAPTURED is the postponed death. */
	public boolean close(UUID target, Exit reason) {
		throw new UnsupportedOperationException("C-72 capture window: not implemented");
	}

	/** Closes the window of {@code hunter}'s contract, if any. */
	public boolean closeByHunter(UUID hunter, Exit reason) {
		throw new UnsupportedOperationException("C-72 capture window: not implemented");
	}

	/** Once a second: ends the windows that ran out, or whose target or hunter went away or was restrained. */
	public void expire() {
		throw new UnsupportedOperationException("C-72 capture window: not implemented");
	}

	/** Ends every open window (reload, shutdown). */
	public void closeAll(Exit reason) {
		throw new UnsupportedOperationException("C-72 capture window: not implemented");
	}
}
