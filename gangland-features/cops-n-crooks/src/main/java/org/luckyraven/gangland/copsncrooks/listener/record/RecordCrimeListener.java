package org.luckyraven.gangland.copsncrooks.listener.record;

import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;

/**
 * Writes every uncancelled {@link CrimeCommittedEvent} to the criminal record (0.22.0, P-REC-1, P-REC-2). TDD
 * skeleton: not yet annotated.
 *
 * @since 0.22.0
 */
public class RecordCrimeListener implements Listener {

	private final CriminalRecord          record;
	private final RecordSettings.Source   settings;
	private final ChaseConfigLoader       config;
	private final PlaceNames              places;

	public RecordCrimeListener(CriminalRecord record, RecordSettings.Source settings, ChaseConfigLoader config,
	                           PlaceNames places) {
		this.record   = record;
		this.settings = settings;
		this.config   = config;
		this.places   = places;
	}

	public void onCrime(CrimeCommittedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
