package org.luckyraven.gangland.copsncrooks.hunter.license;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * 0.22.0 C-72 (OWNER ruling): the capture window. When a licensed hunter's lethal hit on his own contract target would
 * not leave the target capturable through the core downed state, the hit does not kill: the target is held downed in
 * the {@code DownedPlayerRegistry} for {@code License.Capture_Window_Seconds}, frozen and untouchable. A capture inside
 * the window stands him up; every other way out is the postponed death, credited to the hunter, exactly once, except a
 * server stop ({@code SHUTDOWN}), which kills him uncredited (known limit, T-1018).
 * <p>
 * @since 0.22.0
 */
@CustomLog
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

		/**
		 * The postponed death, credited to {@code hunter}; the target is already out of the downed registry. {@code reason}
		 * is how the window ended, so a target who quit dies without the damage hit. A {@code SHUTDOWN} death is
		 * uncredited (known limit, T-1018).
		 */
		void kill(Player target, UUID hunter, Exit reason);

		/** True while the player is online. */
		boolean online(UUID player);

		/** True while the player is handcuffed or otherwise restrained. */
		boolean restrained(UUID player);
	}

	/** One open window, keyed by the target's id. */
	private record Window(Player hunter, Player target, Contracts.Contract contract, long endsAt) {
	}

	private final Contracts       contracts;
	private final IntSupplier     windowSeconds;
	private final LongSupplier    clock;
	private final BooleanSupplier coreCapturable;
	private final Stage           stage;
	private final HunterMessages  messages;

	private final Map<UUID, Window>       open  = new HashMap<>();
	private final Set<Contracts.Contract> spent = new HashSet<>();

	public CaptureWindows(Contracts contracts, IntSupplier windowSeconds, LongSupplier clock,
	                      BooleanSupplier coreCapturable, Stage stage, HunterMessages messages) {
		this.contracts = contracts;
		this.windowSeconds = windowSeconds;
		this.clock = clock;
		this.coreCapturable = coreCapturable;
		this.stage = stage;
		this.messages = messages;

		contracts.addEndListener((contract, reason) -> close(contract.target(), Exit.CONTRACT_ENDED));
	}

	/** Opens the window; false when it may not open (not his contract target, core capturable, already open). */
	public boolean open(Player hunter, Player target) {
		UUID targetId = target.getUniqueId();
		Contracts.Contract contract = contracts.active(hunter.getUniqueId());
		if (contract == null || !contract.target().equals(targetId) || coreCapturable.getAsBoolean()
		    || open.containsKey(targetId) || spent.contains(contract)) {
			return false;
		}

		int seconds = windowSeconds.getAsInt();
		spent.add(contract);
		open.put(targetId, new Window(hunter, target, contract, clock.getAsLong() + seconds * 1000L));
		DownedPlayerRegistry.add(targetId);
		stage.freeze(target);
		tell(HunterMessages.Key.WINDOW_OPENED_HUNTER, hunter, target, seconds);
		tell(HunterMessages.Key.WINDOW_OPENED_TARGET, target, hunter, seconds);
		log.debug("CONTRACT window open {} -> {} seconds={}", hunter.getName(), target.getName(), seconds);
		return true;
	}

	/** True while {@code target} is inside an open window. */
	public boolean isOpen(UUID target) {
		return open.containsKey(target);
	}

	/** Closes the window on {@code target}; false when none was open. Every exit but CAPTURED is the postponed death. */
	public boolean close(UUID target, Exit reason) {
		Window window = open.remove(target);
		if (window == null) {
			return false;
		}

		DownedPlayerRegistry.remove(target);
		if (reason == Exit.CAPTURED) {
			stage.standUp(window.target());
		} else {
			stage.kill(window.target(), window.contract().hunter(), reason);
		}
		tell(HunterMessages.Key.WINDOW_ENDED_HUNTER, window.hunter(), window.target(), 0);
		tell(HunterMessages.Key.WINDOW_ENDED_TARGET, window.target(), window.hunter(), 0);
		log.debug("CONTRACT window end {} -> {} reason={}", window.hunter().getName(), window.target().getName(), reason);
		return true;
	}

	/** Closes the window of {@code hunter}'s contract, if any. */
	public boolean closeByHunter(UUID hunter, Exit reason) {
		for (Map.Entry<UUID, Window> entry : new ArrayList<>(open.entrySet())) {
			if (entry.getValue().contract().hunter().equals(hunter)) {
				return close(entry.getKey(), reason);
			}
		}
		return false;
	}

	/** Once a second: ends the windows that ran out, or whose target or hunter went away or was restrained. */
	public void expire() {
		long now = clock.getAsLong();
		for (Map.Entry<UUID, Window> entry : new ArrayList<>(open.entrySet())) {
			UUID targetId = entry.getKey();
			UUID hunterId = entry.getValue().contract().hunter();
			if (!stage.online(targetId)) {
				close(targetId, Exit.TARGET_QUIT);
			} else if (!stage.online(hunterId)) {
				close(targetId, Exit.HUNTER_QUIT);
			} else if (stage.restrained(hunterId)) {
				close(targetId, Exit.HUNTER_RESTRAINED);
			} else if (now >= entry.getValue().endsAt()) {
				close(targetId, Exit.TIMEOUT);
			}
		}
	}

	/** Ends every open window (reload, shutdown). */
	public void closeAll(Exit reason) {
		for (UUID targetId : new ArrayList<>(open.keySet())) {
			close(targetId, reason);
		}
	}

	private void tell(HunterMessages.Key key, Player to, Player other, int seconds) {
		to.sendMessage(messages.format(key, Map.of("player", String.valueOf(other.getName()), "seconds",
		                                             String.valueOf(seconds))));
	}
}
