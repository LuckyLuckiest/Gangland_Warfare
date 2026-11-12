package org.luckyraven.gangland.copsncrooks.record;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Every player's criminal record: crimes written with their district, district bounties that cool per real day, serve
 * and pay-off. No Bukkit, no static. TDD skeleton: every method is a stub.
 *
 * @since 0.22.0
 */
public final class CriminalRecord {

	private final @Nullable IRepository<RecordEntry> repository;
	private final RecordSettings.Source              settings;
	private final LongSupplier                       clock;

	/**
	 * @param repository the saved rows, or null for an in-memory record (tests).
	 * @param settings   live {@code Record} settings.
	 * @param clock      epoch milliseconds.
	 */
	public CriminalRecord(@Nullable IRepository<RecordEntry> repository, RecordSettings.Source settings,
	                      LongSupplier clock) {
		this.repository = repository;
		this.settings   = settings;
		this.clock      = clock;
	}

	/** One sheet row: a district's crimes in order of first appearance, their total heat and the cooled bounty. */
	public record District(String name, Map<String, Integer> crimes, int heat, long bounty) {
	}

	/** Replaces the in-memory rows with the repository's; the next id is the highest stored + 1. No repository = no-op. */
	public void load() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Writes an OPEN entry now and saves it; a null or blank district is {@code Record.No_District}. */
	public RecordEntry write(UUID uuid, String crimeId, int heat, @Nullable String district) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Marks every OPEN entry of the player SERVED in one save batch; returns how many. */
	public int serve(UUID uuid) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Marks the player's OPEN entries of that district (case-insensitive) PAID in one save batch; returns how many. */
	public int pay(UUID uuid, String district) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Sum over OPEN entries of the district of {@code floor(heat x Bounty_Per_Heat x (1 - Cool)^fullDays)}; below 1 = 0. */
	public long districtBounty(UUID uuid, String district, long now) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@link #districtBounty(UUID, String, long)} at the record's clock. */
	public long districtBounty(UUID uuid, String district) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Every entry of the player, any status, oldest first; empty when none. */
	public List<RecordEntry> sheet(UUID uuid) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** One row per district of the player's sheet, biggest bounty first (ties by name). */
	public List<District> districts(UUID uuid) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Names of the districts with a bounty above 0 now, biggest first. */
	public List<String> openDistricts(UUID uuid) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Every entry of every player: the repository data supplier. */
	public Collection<RecordEntry> all() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
