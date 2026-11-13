package org.luckyraven.gangland.copsncrooks.listener.jail;

import lombok.CustomLog;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.quarry.QuarryService;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * A jailed player breaking a quarry block inside his own jail's quarry: the break is cancelled (the block stays, no
 * drop) and the block is credited against his sentence. Any other break is left to {@code DetainmentListener}, which
 * keeps it blocked.
 *
 * @since 0.22.0
 */
@CustomLog
@ListenerHandler
public class QuarryListener implements Listener {

	private final DetainmentService        detainment;
	private final JailRegistry             jails;
	private final JailVolumes              volumes;
	private final QuarryService            quarry;
	private final Supplier<JailSettings>   settings;
	private final JailMessages             messages;
	private final BiConsumer<Player, String> actionBar;

	public QuarryListener(JavaPlugin plugin, DetainmentService detainment, JailRegistry jails, JailVolumes volumes,
	                      QuarryService quarry, JailConfigLoader config, JailMessages messages) {
		this(detainment, jails, volumes, quarry, config::get, messages,
		     (player, text) -> ActionBarManager.send(plugin, player, text, 25L));
	}

	/** Test seam: {@code actionBar} receives the finished action bar text. */
	QuarryListener(DetainmentService detainment, JailRegistry jails, JailVolumes volumes, QuarryService quarry,
	               Supplier<JailSettings> settings, JailMessages messages, BiConsumer<Player, String> actionBar) {
		this.detainment = detainment;
		this.jails      = jails;
		this.volumes    = volumes;
		this.quarry     = quarry;
		this.settings   = settings;
		this.messages   = messages;
		this.actionBar  = actionBar;
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		Player player = event.getPlayer();
		// A jailed inmate keeps his ledger so a relog cannot reset his Max_Share.
		if (!detainment.isJailed(player)) {
			quarry.forget(player.getUniqueId());
		}
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onBreak(BlockBreakEvent event) {
		JailSettings current = settings.get();
		if (!current.quarryActive()) {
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

		Block block = event.getBlock();
		if (!volumes.contains(jailId, JailVolumes.Part.QUARRY, block.getLocation())) {
			return;
		}
		if (!current.quarry().materials().contains(block.getType().name())) {
			return;
		}

		event.setCancelled(true);

		QuarryService.Credit credit = quarry.credit(player.getUniqueId());
		if (credit.seconds() > 0) {
			String text = messages.format(JailMessages.Key.QUARRY_CREDIT,
			                              Map.of("seconds", String.valueOf(credit.seconds()),
			                                     "remaining", String.valueOf(credit.remainingSeconds())));
			actionBar.accept(player, text);
			log.debug("QUARRY credit {} -{}s left={}s", player.getName(), credit.seconds(),
			          credit.remainingSeconds());
		}
	}
}
