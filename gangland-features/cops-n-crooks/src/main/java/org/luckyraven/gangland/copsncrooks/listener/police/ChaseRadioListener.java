package org.luckyraven.gangland.copsncrooks.listener.police;

import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.events.police.CuffedEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.ChaseCalls;
import org.luckyraven.gangland.events.vehicle.CarExitEvent;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.24.0: the radio lines of a chase and an arrest that start with an event ({@link ChaseCalls}): the suspect leaves
 * his car, hits a spike strip, is cuffed.
 *
 * @since 0.24.0
 */
@ListenerHandler
@RequiredArgsConstructor
public class ChaseRadioListener implements Listener {

	private final ChaseCalls        calls;
	private final DetainmentService detainment;

	/** A cop taking him out is {@code Out_Of_Car}, not a bail. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onCarExit(CarExitEvent event) {
		if (!detainment.isLeavingVehicle(event.getPlayer())) calls.bailed(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onCarSpiked(CarSpikedEvent event) {
		calls.spikes(event.getDriver());
	}

	/** After {@link CuffingListener}, which puts the cuffs on. */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onCuffed(CuffedEvent event) {
		Player target = event.getTarget();
		if (target != null && event.getCop() != null && detainment.isRestrained(target)) calls.custody(event.getCop(), target);
	}
}
