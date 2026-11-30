package org.luckyraven.gangland.copsncrooks.listener.police;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockSettings;
import org.luckyraven.gangland.core.events.wanted.WantedEndEvent;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 lane roadblocks: a suspect's car move lays a barrier or spike strip ahead of him and fires
 * {@code CarSpikedEvent} when it crosses one; the end of his chase sends the barrier's staff home.
 *
 * @since 0.22.0
 */
@ListenerHandler
@CustomLog
public class RoadblockListener implements Listener {

	private final RoadblockService         service;
	private final RoadblockSettings.Loader settings;

	public RoadblockListener(RoadblockService service, RoadblockSettings.Loader settings) {
		this.service  = service;
		this.settings = settings;
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onCarMove(CarMoveEvent event) {
		RoadblockSettings s = settings.get();
		if (!s.enabled()) {
			return;
		}

		Player driver  = event.getDriver();
		Entity vehicle = event.getVehicle();

		// Spike check first: a strip laid by this same move must not be hit by it.
		if (service.spikeHit(vehicle, event.getFrom(), event.getTo())) {
			log.debug("SPIKE hit " + driver.getName());
			RoadblockSettings.Spike spike = s.spike();
			Bukkit.getPluginManager().callEvent(new CarSpikedEvent(driver, vehicle, event.getTo(),
			                                                       spike.speedMultiplier(), spike.durabilityCost()));
		}

		service.decide(driver, event.getFrom(), event.getTo(), event.getBlocksPerSecond());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onWantedEnd(WantedEndEvent event) {
		Player player = event.getPlayer();
		if (player == null) {
			return;
		}

		service.endChase(player.getUniqueId());
	}
}
