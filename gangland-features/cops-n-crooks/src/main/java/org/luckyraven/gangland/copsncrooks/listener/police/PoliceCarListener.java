package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.cars.PoliceCarUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.23.1 police cars: feeds {@link PoliceCarUnits} the three events it needs (a cop's death, a suspect's car move, a
 * quit). No Citizens-typed handler, so no Citizens gate.
 */
@ListenerHandler
public class PoliceCarListener implements Listener {

	private final PoliceCarUnits units;

	public PoliceCarListener(PoliceCarUnits units) {
		this.units = units;
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onCopDeath(CopDeathEvent event) {
		if (event.getNpc() instanceof CopNpc cop) {
			units.onDriverDeath(cop);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onCarMove(CarMoveEvent event) {
		units.onCarMove(event.getDriver(), event.getTo());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent event) {
		units.forget(event.getPlayer().getUniqueId());
	}
}
