package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterCompass;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.core.downed.PlayerUndownedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 C-99 / T-1157: keeps the contract compass honest across death, respawn and restart. A death never drops the
 * tagged compass, a respawn hands a hunter with a live contract a fresh one, and a join takes stray tagged compasses
 * from a hunter with no contract (a stop or reload ends contracts without the end listener firing). A downed hunter
 * (a lethal hit becomes the downed state, not a death) loses the compass at MONITOR, even when the damage was
 * cancelled, and gets it back from {@link PlayerUndownedEvent} while his contract is still live.
 *
 * @since 0.22.0
 */
@ListenerHandler
public class LicenseCompassListener implements Listener {

	private final JavaPlugin   plugin;
	private final Contracts    contracts;
	private final HunterCompass compass;
	private final CaptureWindows windows;

	public LicenseCompassListener(JavaPlugin plugin, Contracts contracts, HunterCompass compass, CaptureWindows windows) {
		this.plugin    = plugin;
		this.contracts = contracts;
		this.compass   = compass;
		this.windows   = windows;
	}

	@EventHandler
	public void onDeath(PlayerDeathEvent event) {
		event.getDrops().removeIf(compass::isContractCompass);
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent event) {
		Player player = event.getPlayer();
		if (contracts.active(player.getUniqueId()) == null) {
			return;
		}
		giveLater(player);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDamage(EntityDamageEvent event) {
		if (!(event.getEntity() instanceof Player)) {
			return;
		}
		Player player = (Player) event.getEntity();
		if (DownedPlayerRegistry.isDowned(player.getUniqueId()) && !windows.isOpen(player.getUniqueId())) {
			compass.remove(player);
		}
	}

	@EventHandler
	public void onUndowned(PlayerUndownedEvent event) {
		Player player = event.getPlayer();
		if (contracts.active(player.getUniqueId()) == null) {
			return;
		}
		giveLater(player);
	}

	private void giveLater(Player player) {
		plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
			if (player.isOnline() && contracts.active(player.getUniqueId()) != null
				&& !DownedPlayerRegistry.isDowned(player.getUniqueId())) {
				compass.give(player);
			}
		}, 1L);
	}

	@EventHandler
	public void onJoin(PlayerJoinEvent event) {
		Player player = event.getPlayer();
		if (contracts.active(player.getUniqueId()) == null) {
			compass.remove(player);
		}
	}
}
