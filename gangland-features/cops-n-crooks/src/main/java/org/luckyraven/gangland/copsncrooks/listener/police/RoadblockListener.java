package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockSettings;
import org.luckyraven.gangland.core.events.wanted.WantedEndEvent;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 lane roadblocks: a suspect's car move lays a barrier or spike strip ahead of him and fires
 * {@code CarSpikedEvent} when it crosses one; the end of his chase sends the barrier's staff home.
 *
 * @since 0.22.0
 */
@ListenerHandler
public class RoadblockListener implements Listener {

	public RoadblockListener(RoadblockService service, RoadblockSettings.Loader settings) {
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onCarMove(CarMoveEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onWantedEnd(WantedEndEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
