package org.luckyraven.gangland.copsncrooks.hunter.license;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The bounty contracts of licensed hunters (0.22.0, P-LIC-2, P-LIC-6): one active contract per hunter, a target
 * eligible when the escrow others posted on him reaches {@code Bounty.Takedown_Minimum}, a per-target cooldown and a
 * {@code Contract_Minutes} expiry. Memory only. Main thread only.
 *
 * @since 0.22.0
 */
@CustomLog
public final class Contracts {

	/** One active contract; times are epoch milliseconds. */
	public record Contract(UUID hunter, UUID target, long takenAt, long expiresAt) {
	}

	/** One line of the contract list: an eligible target and the escrow others posted on him. */
	public record Entry(UUID target, String name, BigDecimal posted) {
	}

	/** What {@link #take} did. */
	public enum Take {
		TAKEN,
		NOT_LICENSED,
		DISABLED,
		ALREADY_HAVE_ONE,
		NOT_ELIGIBLE,
		ON_COOLDOWN
	}

	/**
	 * Why a contract ended; the {@code reason=} of the log line. {@code CAPTURED}: the hunter caught the target alive
	 * (P-LIC-4); the payout does not need the contract, it is keyed on the delivery event.
	 */
	public enum End {
		CAPTURED,
		ARRESTED,
		KILLED,
		QUIT,
		EXPIRED
	}

	public Contracts(Supplier<HunterSettings.License> settings, LicenseService licenses,
	                 UserManager<Player> users, GangMembership gangs, Supplier<BigDecimal> takedownMinimum,
	                 Supplier<Collection<? extends Player>> online, LongSupplier clock) {
	}

	/** Online players other than {@code hunter}, not gang mates or allies, whose others' escrow reaches the minimum. */
	public List<Entry> eligibleTargets(Player hunter) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Takes a contract on {@code target}; refuses unlicensed, disabled, a second one, an ineligible or cooling target. */
	public Take take(Player hunter, UUID target) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The hunter's active contract, or null. */
	@Nullable
	public Contract active(UUID hunter) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The active contract on {@code target} (whoever holds it), or null. */
	@Nullable
	public Contract onTarget(UUID target) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Every active contract. */
	public Collection<Contract> all() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Ends the hunter's contract; false when he had none. */
	public boolean end(UUID hunter, End reason) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Ends the active contract on {@code target}; the ended contract, or null when there was none. */
	@Nullable
	public Contract endOnTarget(UUID target, End reason) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Ends every contract that ran out, or whose hunter or target went offline. */
	public void expire() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Calls {@code listener} with every contract that ends, after it left the books. */
	public void addEndListener(BiConsumer<Contract, End> listener) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
