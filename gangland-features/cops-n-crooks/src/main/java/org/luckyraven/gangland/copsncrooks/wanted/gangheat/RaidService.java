package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.keystone.bean.BeanLifecycle;

import java.util.List;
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

	public RaidService(Supplier<GangHeatSettings> settings, LongSupplier clock, GangHeatMeter meter, Hooks hooks) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Starts a raid on {@code turf} when its heat is at {@code Raid_At} and none runs there. */
	public void onHeat(TurfPlace turf) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The 1 s tick: activates, raises, lapses or ends every raid. */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A player was jailed: every ACTIVE raid of his gang is lost. */
	public void onArrested(UUID player) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public Optional<State> stateOf(int turfId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Schedules the 1 s raid tick and the 60 s cooling tick. */
	public void start(JavaPlugin plugin) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onShutdown() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
