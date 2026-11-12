package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.bartizan.api.event.WeaponShootEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperController;
import org.luckyraven.keystone.flight.FlightBodyHitEvent;

/**
 * Turns a vanilla hit on the chopper ({@link FlightBodyHitEvent}), a Bartizan gun shot and a quit into
 * {@link ChopperController} calls (0.23.0 chopper-bind, DESIGN-flight 15).
 *
 * @since 0.23.0
 */
public class ChopperListener implements Listener {

	private final ChopperController controller;

	public ChopperListener(ChopperController controller) {
		this.controller = controller;
	}

	@EventHandler
	public void onHit(FlightBodyHitEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler
	public void onShot(WeaponShootEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
