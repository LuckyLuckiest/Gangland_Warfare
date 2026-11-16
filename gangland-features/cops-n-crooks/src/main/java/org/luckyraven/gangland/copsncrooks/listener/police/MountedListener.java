package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.23.0 mounted: a cop's death is the only thing that frees his horse for a player to steal (a despawned or sent-home
 * rider leaves no horse). {@code CopDeathEvent} is not a Citizens type, so no Citizens gate.
 */
@ListenerHandler
public class MountedListener implements Listener {

	private final MountedUnits units;

	public MountedListener(MountedUnits units) {
		this.units = units;
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onCopDeath(CopDeathEvent event) {
		if (event.getNpc() instanceof CopNpc cop) {
			units.onRiderDeath(cop);
		}
	}
}
