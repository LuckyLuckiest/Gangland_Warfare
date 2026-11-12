package org.luckyraven.gangland.copsncrooks.record;

import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * Every player's criminal record: crimes written with their district, district bounties that cool per real day, serve
 * and pay-off. No Bukkit, no static.
 *
 * @since 0.22.0
 */
public final class CriminalRecord {

	private final @Nullable IRepository<RecordEntry> repository;
	private final RecordSettings.Source              settings;
	private final LongSupplier                       clock;
	// ponytail: mutators are synchronized on this record (one lock for all players); per-player locks if contention shows.
	private final Map<UUID, List<RecordEntry>>       rows   = new ConcurrentHashMap<>();
	private final AtomicLong                         nextId = new AtomicLong(1);
	private static final long                        DAY_MILLIS = 86_400_000L;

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
	public synchronized void load() {
		if (repository == null) {
			return;
		}
		rows.clear();
		long highest = 0;
		for (RecordEntry entry : repository.loadAll()) {
			rows.computeIfAbsent(entry.uuid(), id -> new ArrayList<>()).add(entry);
			highest = Math.max(highest, entry.id());
		}
		nextId.set(Math.max(1, highest + 1));
	}

	/** Writes an OPEN entry now and saves it; a null or blank district is {@code Record.No_District}. */
	public synchronized RecordEntry write(UUID uuid, String crimeId, int heat, @Nullable String district) {
		String name  = district == null || district.isBlank() ? settings.get().noDistrict() : district;
		RecordEntry entry = new RecordEntry(nextId.getAndIncrement(), uuid, crimeId, heat, name, clock.getAsLong(),
		                                    RecordStatus.OPEN);
		rows.computeIfAbsent(uuid, id -> new ArrayList<>()).add(entry);
		if (repository != null) {
			repository.save(entry);
		}
		return entry;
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
	public synchronized long districtBounty(UUID uuid, String district, long now) {
		RecordSettings current = settings.get();
		double         keep    = 1 - current.coolSharePerDay();
		long           sum     = 0;
		for (RecordEntry entry : sheet(uuid)) {
			if (entry.status() != RecordStatus.OPEN || !entry.district().equalsIgnoreCase(district)) {
				continue;
			}
			long   days  = Math.max(0, (now - entry.at()) / DAY_MILLIS);
			long   value = (long) Math.floor(entry.heat() * current.bountyPerHeat() * Math.pow(keep, days));
			if (value >= 1) {
				sum += value;
			}
		}
		return sum;
	}

	/** {@link #districtBounty(UUID, String, long)} at the record's clock. */
	public long districtBounty(UUID uuid, String district) {
		return districtBounty(uuid, district, clock.getAsLong());
	}

	/** Every entry of the player, any status, oldest first; empty when none. */
	public synchronized List<RecordEntry> sheet(UUID uuid) {
		List<RecordEntry> entries = new ArrayList<>(rows.getOrDefault(uuid, List.of()));
		entries.sort(Comparator.comparingLong(RecordEntry::id));
		return entries;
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
	public synchronized Collection<RecordEntry> all() {
		List<RecordEntry> every = new ArrayList<>();
		rows.values().forEach(every::addAll);
		return every;
	}
}
