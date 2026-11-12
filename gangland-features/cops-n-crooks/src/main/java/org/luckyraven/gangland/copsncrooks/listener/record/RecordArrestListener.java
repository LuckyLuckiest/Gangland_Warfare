package org.luckyraven.gangland.copsncrooks.listener.record;

import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;

/**
 * Jail intake serves every OPEN crime of the arrested player (0.22.0, P-REC-4). TDD skeleton: not yet annotated.
 *
 * @since 0.22.0
 */
public class RecordArrestListener implements Listener {

	private final CriminalRecord record;

	public RecordArrestListener(CriminalRecord record) {
		this.record = record;
	}

	public void onArrested(ArrestedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
