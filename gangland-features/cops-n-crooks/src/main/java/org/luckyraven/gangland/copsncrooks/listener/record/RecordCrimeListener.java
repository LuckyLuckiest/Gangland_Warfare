package org.luckyraven.gangland.copsncrooks.listener.record;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * Writes every uncancelled {@link CrimeCommittedEvent} to the criminal record (0.22.0, P-REC-1, P-REC-2).
 *
 * @since 0.22.0
 */
@CustomLog
@ListenerHandler
public class RecordCrimeListener implements Listener {

	private final CriminalRecord        record;
	private final RecordSettings.Source settings;
	private final ChaseConfigLoader     config;
	private final PlaceNames            places;

	public RecordCrimeListener(CriminalRecord record, RecordSettings.Source settings, ChaseConfigLoader config,
	                           PlaceNames places) {
		this.record   = record;
		this.settings = settings;
		this.config   = config;
		this.places   = places;
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCrime(CrimeCommittedEvent event) {
		if (event.isCancelled() || !settings.get().enabled()) {
			return;
		}

		String crimeId = event.getCrimeId();
		int    heat    = config.get().heat().weightOf(crimeId);
		if (heat <= 0) {
			return;
		}

		String district = places.withTag(event.getLocation(), PlaceRegion.TAG_DISTRICT)
				.map(PlaceRegion::name)
				.filter(name -> !name.isBlank())
				.orElse(null);

		Player player = event.getPlayer();
		record.write(player.getUniqueId(), crimeId, heat, district);
		log.debug("RECORD write {} crime={} heat={} district={}", player.getName(), crimeId, heat, district);
	}

}
