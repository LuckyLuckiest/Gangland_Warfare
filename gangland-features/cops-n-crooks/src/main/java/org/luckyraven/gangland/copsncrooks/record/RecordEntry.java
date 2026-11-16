package org.luckyraven.gangland.copsncrooks.record;

import java.util.UUID;

/**
 * One crime on a player's criminal record ({@code criminal_record} row).
 *
 * @param id       row id, unique over the table, assigned by {@link CriminalRecord}.
 * @param uuid     the player.
 * @param crimeId  the crime id, as in {@code Crimes}.
 * @param heat     the crime's base weight from the heat table when it was written.
 * @param district the district name, or the {@code Record.No_District} name.
 * @param at       epoch milliseconds the crime was written.
 * @param status   {@link RecordStatus}.
 * @since 0.22.0
 */
public record RecordEntry(long id, UUID uuid, String crimeId, int heat, String district, long at,
                          RecordStatus status) {

	/** A copy with another status. */
	public RecordEntry withStatus(RecordStatus newStatus) {
		return new RecordEntry(id, uuid, crimeId, heat, district, at, newStatus);
	}
}
