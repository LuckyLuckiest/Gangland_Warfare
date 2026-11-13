package org.luckyraven.gangland.copsncrooks.listener.jail;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * A jailed player holding right-click with a lockpick on the loose wall of his own cell block: progress on the action
 * bar, and when the hold completes the lockpick is used up, he is released where he stands
 * ({@code ReleaseReason.ESCAPED}) and the {@code Jailbreak} crime is committed there.
 *
 * @since 0.22.0
 */
@CustomLog
@ListenerHandler
public class JailbreakListener implements Listener {

	private final DetainmentService          detainment;
	private final JailbreakService           service;
	private final ReleasePipeline            pipeline;
	private final CrimeService               crimes;
	private final Supplier<JailSettings>     settings;
	private final JailMessages               messages;
	private final BiConsumer<Player, String> actionBar;

	public JailbreakListener(JavaPlugin plugin, DetainmentService detainment, JailbreakService service,
	                         ReleasePipeline pipeline, CrimeService crimes, JailConfigLoader config,
	                         JailMessages messages) {
		this(detainment, service, pipeline, crimes, config::get, messages,
		     (player, text) -> ActionBarManager.send(plugin, player, text, 25L));
	}

	/** Test seam: {@code actionBar} receives the finished action bar text. */
	JailbreakListener(DetainmentService detainment, JailbreakService service, ReleasePipeline pipeline,
	                  CrimeService crimes, Supplier<JailSettings> settings, JailMessages messages,
	                  BiConsumer<Player, String> actionBar) {
		this.detainment = detainment;
		this.service    = service;
		this.pipeline   = pipeline;
		this.crimes     = crimes;
		this.settings   = settings;
		this.messages   = messages;
		this.actionBar  = actionBar;
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("jailbreak pending");
	}

	/** Not ignoreCancelled: the restraint listener cancels the click, and the hold must still count. */
	@EventHandler(priority = EventPriority.HIGH)
	public void onInteract(PlayerInteractEvent event) {
		throw new UnsupportedOperationException("jailbreak pending");
	}
}
