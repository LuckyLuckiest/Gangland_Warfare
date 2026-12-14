package org.luckyraven.gangland.copsncrooks.listener.jail;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** At intake: select the Paperwork in the hotbar and say what it can do and what it costs. */
@ListenerHandler
public class PaperworkHintListener implements Listener {

	private final JavaPlugin           plugin;
	private final DetainmentService    detainment;
	private final PaperworkItemFactory paperwork;
	private final PaperworkView        view;
	private final BailService          bail;
	private final BribeService         bribe;
	private final JailMessages         messages;
	/** Players who were dead when arrested; they get the hint at their respawn. */
	private final Set<UUID>            pending = ConcurrentHashMap.newKeySet();

	public PaperworkHintListener(JavaPlugin plugin, DetainmentService detainment, PaperworkItemFactory paperwork,
	                             PaperworkView view, BailService bail, BribeService bribe, JailMessages messages) {
		this.plugin     = plugin;
		this.detainment = detainment;
		this.paperwork  = paperwork;
		this.view       = view;
		this.bail       = bail;
		this.bribe      = bribe;
		this.messages   = messages;
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onArrested(ArrestedEvent event) {
		Player player = event.getPlayer();
		if (player.isDead()) {
			pending.add(player.getUniqueId());
			return;
		}
		hint(player);
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent event) {
		Player player = event.getPlayer();
		if (!pending.remove(player.getUniqueId())) return;

		Bukkit.getScheduler().runTask(plugin, () -> {
			if (detainment.isJailed(player)) hint(player);
		});
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		pending.remove(event.getPlayer().getUniqueId());
	}

	private void hint(Player player) {
		for (int slot = 0; slot < 9; slot++) {
			ItemStack item = player.getInventory().getItem(slot);
			if (item == null || !paperwork.isPaperwork(item)) continue;

			player.getInventory().setHeldItemSlot(slot);
			JailMessages.Key key = view.hasCommissaryButton() ? JailMessages.Key.PAPERWORK_HINT :
			                       JailMessages.Key.PAPERWORK_HINT_NO_COMMISSARY;
			player.sendMessage(messages.format(key, Map.of("money_symbol", Settings.getMoneySymbol(), "bail",
			                                                PaperworkView.formatMoney(bail.computeCost(player)),
			                                                "bribe", PaperworkView.formatMoney(
					bribe.computeJailBribeCost(player)))));
			return;
		}
	}
}
