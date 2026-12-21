package org.luckyraven.gangland.listener.player;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.sound.ResourcePackTracker;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.util.GanglandChatUtil;

import java.util.Set;

@ListenerHandler
public class LoadResourcePackListener implements Listener {

	private static final Set<String> NEWER_FAILURES = Set.of("FAILED_RELOAD", "INVALID_URL", "DISCARDED");

	private final ResourcePackTracker resourcePackTracker;
	private final ModelService        models;

	public LoadResourcePackListener(ResourcePackTracker resourcePackTracker, ModelService models) {
		this.resourcePackTracker = resourcePackTracker;
		this.models              = models;
	}

	@EventHandler
	public void onResourcePackStatus(PlayerResourcePackStatusEvent event) {
		if (!Settings.isResourcePackEnabled()) return;

		Player player = event.getPlayer();

		// Statuses added after 1.16.5 (1.20.3+), compared by name: a failed or dropped pack shows the built look again.
		if (NEWER_FAILURES.contains(event.getStatus().name())) {
			models.setPackLoaded(player, false);
			return;
		}

		switch (event.getStatus()) {
			case ACCEPTED -> {
				String message = GanglandChatUtil.prefixMessage("&eDownloading custom resource pack...");

				player.sendMessage(message);
			}
			case SUCCESSFULLY_LOADED -> {
				String message = GanglandChatUtil.prefixMessage("&aResource pack has been downloaded successfully.");

				player.sendMessage(message);
				resourcePackTracker.markLoaded(player);
				models.setPackLoaded(player, true);
			}
			case FAILED_DOWNLOAD -> {
				String message = GanglandChatUtil.errorMessage("Could not download the resource pack.");

				player.sendMessage(message);
				// The pack can be sent again (/glw download): a failed second download must not keep the pack look.
				models.setPackLoaded(player, false);
			}
			case DECLINED -> {
				models.setPackLoaded(player, false);
				if (Settings.isResourcePackKick()) {
					String message = GanglandChatUtil.color("&cYou have to accept the resource pack request!");

					player.kickPlayer(message);
				} else {
					String message = GanglandChatUtil.color(
							"&7If you changed your mind &aclick &7to check how to download the resource pack.");

					TextComponent click = new TextComponent(message);
					click.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/glw option click resource"));

					String messageSpigot = GanglandChatUtil.color(
							"&cYou will miss some custom features if you did not download the resource pack!");

					player.sendMessage(messageSpigot);
					player.spigot().sendMessage(click);
				}
			}
		}
	}

	@EventHandler
	public void onPlayerJoin(PlayerJoinEvent event) {
		Player player = event.getPlayer();

		if (!Settings.isResourcePackEnabled()) return;

		player.setResourcePack(Settings.getResourcePackUrl());
	}

	@EventHandler
	public void onPlayerQuit(PlayerQuitEvent event) {
		resourcePackTracker.markUnloaded(event.getPlayer());
	}

}
