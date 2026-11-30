package org.luckyraven.gangland.copsncrooks.world;

import java.util.Collection;

/**
 * 0.22.0 lane tempblocks (C-62, C-63): what {@link TempBlockService} needs from persistence. Every write is
 * synchronous and is ONE transaction per call, so a breaker placing 400 blocks costs one write, not 400.
 * A failing write throws {@link IllegalStateException}.
 */
public interface TempBlockStore {

	/** Every stored row. */
	Collection<TempBlockRow> loadAll();

	/** Upserts all rows in one synchronous transaction; nothing is written when it fails. */
	void saveSet(Collection<TempBlockRow> rows);

	/** Deletes all rows (by row id) in one synchronous pass; guards a queued async autosave (T-1004). */
	void deleteRows(Collection<TempBlockRow> rows);
}
