package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 (D-22-61): feeds {@link LastReported} from every crime that survived the witness gate (uncancelled
 * {@link CrimeCommittedEvent}); the hunters' posse is tipped with that spot.
 *
 * @since 0.22.0
 */
@ListenerHandler
public class LastReportedListener implements Listener {

	private final LastReported lastReported;

	public LastReportedListener(LastReported lastReported) {
		this.lastReported = lastReported;
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCrime(CrimeCommittedEvent event) {
		if (event.isCancelled()) {
			return;
		}

		lastReported.report(event.getPlayer().getUniqueId(), event.getLocation());
	}
}
