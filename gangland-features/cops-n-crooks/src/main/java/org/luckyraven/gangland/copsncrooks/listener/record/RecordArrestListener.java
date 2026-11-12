package org.luckyraven.gangland.copsncrooks.listener.record;

import lombok.CustomLog;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * Jail intake serves every OPEN crime of the arrested player (0.22.0, P-REC-4).
 *
 * @since 0.22.0
 */
@CustomLog
@ListenerHandler
public class RecordArrestListener implements Listener {

	private final CriminalRecord record;

	public RecordArrestListener(CriminalRecord record) {
		this.record = record;
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onArrested(ArrestedEvent event) {
		int served = record.serve(event.getPlayer().getUniqueId());
		if (served > 0) {
			log.debug("RECORD served {} n={}", event.getPlayer().getName(), served);
		}
	}

}
