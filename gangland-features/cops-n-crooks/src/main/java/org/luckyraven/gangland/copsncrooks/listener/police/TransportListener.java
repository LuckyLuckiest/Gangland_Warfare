package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * Feeds the transport's two outside events (0.22.0 lane transport): a leg cop's death (the wipe check) and the
 * prisoner quitting (the leg ends, the shipped quit handling decides what happens to him).
 *
 * @since 0.22.0
 */
@ListenerHandler
public class TransportListener implements Listener {

	private final TransportService transport;

	public TransportListener(TransportService transport) {
		this.transport = transport;
	}

	/**
	 * MONITOR so every other listener has seen the death first; silent deaths count too, the cop is gone either way.
	 */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onCopDeath(CopDeathEvent event) {
		if (event.getNpc() instanceof CopNpc cop) {
			transport.onCopDeath(cop);
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		transport.end(event.getPlayer().getUniqueId(), TransportService.End.QUIT);
	}
}
