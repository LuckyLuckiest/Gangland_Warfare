package org.luckyraven.gangland.copsncrooks.listener.jail;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/** At intake: select the Paperwork in the hotbar and say what it can do and what it costs. */
@ListenerHandler
public class PaperworkHintListener implements Listener {

	public PaperworkHintListener(JavaPlugin plugin, DetainmentService detainment, PaperworkItemFactory paperwork,
	                             PaperworkView view, BailService bail, BribeService bribe, JailMessages messages) {
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onArrested(ArrestedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
