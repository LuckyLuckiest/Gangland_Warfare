package org.luckyraven.gangland.copsncrooks.hunter.license;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.core.bounty.Bounty;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

	private final Supplier<HunterSettings.License>           settings;
	private final LicenseService                             licenses;
	private final UserManager<Player>                        users;
	private final GangMembership                             gangs;
	private final Supplier<BigDecimal>                       takedownMinimum;
	private final Supplier<Collection<? extends Player>>     online;
	private final LongSupplier                               clock;
	private final Map<UUID, Contract>                        byHunter  = new LinkedHashMap<>();
	private final Map<UUID, Long>                            lastTaken = new HashMap<>();
	private final List<BiConsumer<Contract, End>>            listeners = new ArrayList<>();

	public Contracts(Supplier<HunterSettings.License> settings, LicenseService licenses,
	                 UserManager<Player> users, GangMembership gangs, Supplier<BigDecimal> takedownMinimum,
	                 Supplier<Collection<? extends Player>> online, LongSupplier clock) {
		this.settings        = settings;
		this.licenses        = licenses;
		this.users           = users;
		this.gangs           = gangs;
		this.takedownMinimum = takedownMinimum;
		this.online          = online;
		this.clock           = clock;
	}

	/** The escrow others than {@code hunter} posted on {@code target}, or null when he is no valid target. */
	@Nullable
	private BigDecimal postedByOthers(Player hunter, Player target) {
		if (!target.isOnline() || target.getUniqueId().equals(hunter.getUniqueId())) {
			return null;
		}
		if (gangs.alliedOrSame(hunter.getUniqueId(), target.getUniqueId())) {
			return null;
		}
		User<Player> user = users.getUser(target);
		if (user == null) {
			return null;
		}
		BigDecimal posted = user.getBounty().getPostedAmountExcluding(Bounty.posterId(hunter));
		return posted.compareTo(takedownMinimum.get()) >= 0 ? posted : null;
	}

	/** Online players other than {@code hunter}, not gang mates or allies, whose others' escrow reaches the minimum. */
	public List<Entry> eligibleTargets(Player hunter) {
		List<Entry> entries = new ArrayList<>();
		long now = clock.getAsLong();
		int cooldownSeconds = settings.get().contractCooldownSeconds();
		for (Player target : online.get()) {
			if (isHeldOrCooling(target.getUniqueId(), now, cooldownSeconds)) {
				continue;
			}
			BigDecimal posted = postedByOthers(hunter, target);
			if (posted != null) {
				entries.add(new Entry(target.getUniqueId(), target.getName(), posted));
			}
		}
		entries.sort(Comparator.comparing(Entry::posted).reversed());
		return entries;
	}

	/** Takes a contract on {@code target}; refuses unlicensed, disabled, a second one, an ineligible or cooling target. */
	public Take take(Player hunter, UUID target) {
		HunterSettings.License config = settings.get();
		if (!config.enabled()) {
			return Take.DISABLED;
		}
		if (!licenses.isLicensed(hunter.getUniqueId())) {
			return Take.NOT_LICENSED;
		}
		if (byHunter.containsKey(hunter.getUniqueId())) {
			return Take.ALREADY_HAVE_ONE;
		}
		Player player = online.get().stream().filter(p -> p.getUniqueId().equals(target)).findFirst().orElse(null);
		if (player == null || postedByOthers(hunter, player) == null) {
			return Take.NOT_ELIGIBLE;
		}
		long now = clock.getAsLong();
		if (isHeldOrCooling(target, now, config.contractCooldownSeconds())) {
			return Take.ON_COOLDOWN;
		}
		byHunter.put(hunter.getUniqueId(), new Contract(hunter.getUniqueId(), target, now,
		                                                now + config.contractMinutes() * 60_000L));
		lastTaken.put(target, now);
		log.info("Hunter contract taken hunter={} target={}", hunter.getUniqueId(), target);
		log.debug("CONTRACT take {} -> {}", hunter.getName(), player.getName());
		return Take.TAKEN;
	}

	/** True while {@code target} is under an active contract or still inside its cooldown after the last take. */
	private boolean isHeldOrCooling(UUID target, long now, int cooldownSeconds) {
		Long last = lastTaken.get(target);
		return onTarget(target) != null || (last != null && now - last < cooldownSeconds * 1000L);
	}

	/** The hunter's active contract, or null. */
	@Nullable
	public Contract active(UUID hunter) {
		return byHunter.get(hunter);
	}

	/** The active contract on {@code target} (whoever holds it), or null. */
	@Nullable
	public Contract onTarget(UUID target) {
		return byHunter.values().stream().filter(c -> c.target().equals(target)).findFirst().orElse(null);
	}

	/** Every active contract. */
	public Collection<Contract> all() {
		return List.copyOf(byHunter.values());
	}

	/** Ends the hunter's contract; false when he had none. */
	public boolean end(UUID hunter, End reason) {
		Contract contract = byHunter.remove(hunter);
		if (contract == null) {
			return false;
		}
		fire(contract, reason);
		return true;
	}

	/** Ends the active contract on {@code target}; the ended contract, or null when there was none. */
	@Nullable
	public Contract endOnTarget(UUID target, End reason) {
		Contract contract = onTarget(target);
		if (contract != null) {
			end(contract.hunter(), reason);
		}
		return contract;
	}

	/** Ends every contract that ran out, or whose hunter or target went offline. */
	public void expire() {
		long now = clock.getAsLong();
		for (Contract contract : all()) {
			if (now >= contract.expiresAt()) {
				end(contract.hunter(), End.EXPIRED);
			} else if (!isOnline(contract.hunter()) || !isOnline(contract.target())) {
				end(contract.hunter(), End.QUIT);
			}
		}
	}

	private boolean isOnline(UUID id) {
		return online.get().stream().anyMatch(p -> p.getUniqueId().equals(id) && p.isOnline());
	}

	/** Calls {@code listener} with every contract that ends, after it left the books. */
	public void addEndListener(BiConsumer<Contract, End> listener) {
		listeners.add(listener);
	}

	private void fire(Contract contract, End reason) {
		log.info("Hunter contract ended hunter={} target={} reason={}", contract.hunter(), contract.target(), reason);
		for (BiConsumer<Contract, End> listener : listeners) {
			try {
				listener.accept(contract, reason);
			} catch (RuntimeException exception) {
				log.warn("A contract end listener failed: {}", exception.getMessage());
			}
		}
	}
}
