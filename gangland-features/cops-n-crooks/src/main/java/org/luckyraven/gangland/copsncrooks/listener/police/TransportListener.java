package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;

/**
 * Feeds the transport's two outside events (0.22.0 lane transport): a leg cop's death (the wipe check) and the
 * prisoner quitting (the leg ends, the shipped quit handling decides what happens to him).
 *
 * @since 0.22.0
 */
public class TransportListener implements Listener {

	private final TransportService transport;

	public TransportListener(TransportService transport) {
		this.transport = transport;
	}

	public void onCopDeath(CopDeathEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
