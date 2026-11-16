package org.luckyraven.gangland.copsncrooks.record;

/**
 * Where a {@link RecordEntry} stands: {@code OPEN} counts toward a district bounty; {@code SERVED} (jail intake) and
 * {@code PAID} (station pay-off) stay on the sheet and are worth 0.
 *
 * @since 0.22.0
 */
public enum RecordStatus {
	OPEN,
	SERVED,
	PAID
}
