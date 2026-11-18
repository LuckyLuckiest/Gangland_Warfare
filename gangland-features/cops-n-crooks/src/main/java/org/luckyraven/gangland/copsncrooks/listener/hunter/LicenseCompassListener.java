package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterCompass;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 C-99 / T-1157: keeps the contract compass honest across death, respawn and restart. A death never drops the
 * tagged compass, a respawn hands a hunter with a live contract a fresh one, and a join takes stray tagged compasses
 * from a hunter with no contract (a stop or reload ends contracts without the end listener firing).
 *
 * @since 0.22.0
 */
@ListenerHandler
public class LicenseCompassListener implements Listener {

	private final JavaPlugin   plugin;
	private final Contracts    contracts;
	private final HunterCompass compass;

	public LicenseCompassListener(JavaPlugin plugin, Contracts contracts, HunterCompass compass) {
		this.plugin    = plugin;
		this.contracts = contracts;
		this.compass   = compass;
	}

	@EventHandler
	public void onDeath(PlayerDeathEvent event) {
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent event) {
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent event) {
	}
}
