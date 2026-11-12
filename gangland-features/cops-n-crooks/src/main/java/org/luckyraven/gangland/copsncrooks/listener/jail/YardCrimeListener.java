package org.luckyraven.gangland.copsncrooks.listener.jail;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.util.function.Supplier;

/**
 * A crime by a jailed player inside the yard of his own jail is cancelled: no heat, no stars, no sentence change.
 *
 * @since 0.22.0
 */
@CustomLog
@ListenerHandler
public class YardCrimeListener implements Listener {

	private final DetainmentService      detainment;
	private final JailRegistry           jails;
	private final JailVolumes            volumes;
	private final Supplier<JailSettings> settings;

	public YardCrimeListener(DetainmentService detainment, JailRegistry jails, JailVolumes volumes,
	                         JailConfigLoader config) {
		this(detainment, jails, volumes, config::get);
	}

	/** Test seam. */
	YardCrimeListener(DetainmentService detainment, JailRegistry jails, JailVolumes volumes,
	                  Supplier<JailSettings> settings) {
		this.detainment = detainment;
		this.jails      = jails;
		this.volumes    = volumes;
		this.settings   = settings;
	}

	@EventHandler(priority = EventPriority.LOWEST)
	public void onCrime(CrimeCommittedEvent event) {
		if (!settings.get().yardActive()) {
			return;
		}
		Player player = event.getPlayer();
		if (!detainment.isJailed(player)) {
			return;
		}
		Integer jailId = jails.getJailIdForPlayer(player.getUniqueId());
		if (jailId == null) {
			return;
		}
		if (volumes.contains(jailId, JailVolumes.Part.YARD, event.getLocation())) {
			event.setCancelled(true);
			log.debug("YARD crime-dropped {} crime={}", player.getName(), event.getCrimeId());
		}
	}
}
