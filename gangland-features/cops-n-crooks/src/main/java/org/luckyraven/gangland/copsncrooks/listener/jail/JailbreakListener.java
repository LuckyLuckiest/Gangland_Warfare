package org.luckyraven.gangland.copsncrooks.listener.jail;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.breakfree.Lockpicks;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.crime.Crimes;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.Map;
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
		Player player = event.getPlayer();
		if (service.cancel(player.getUniqueId())) {
			log.debug("JAILBREAK cancel {}", player.getName());
		}
	}

	/** Not ignoreCancelled: the restraint listener cancels the click, and the hold must still count. */
	@EventHandler(priority = EventPriority.HIGH)
	public void onInteract(PlayerInteractEvent event) {
		Player player = event.getPlayer();
		if (!settings.get().jailbreakActive()) {
			return;
		}
		if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
			return;
		}
		Block block = event.getClickedBlock();
		if (block == null) {
			return;
		}
		if (!detainment.isJailed(player)) {
			return;
		}
		if (!service.isWall(player, block)) {
			return;
		}
		if (!Lockpicks.has(player)) {
			return;
		}

		// The lockpick is a tripwire hook: deny the item use so the click cannot place it, on every outcome.
		event.setUseItemInHand(Event.Result.DENY);
		// One right click fires the main-hand and the off-hand event; only the main hand counts the hold.
		if (event.getHand() == EquipmentSlot.OFF_HAND) {
			return;
		}

		Location where = player.getLocation();
		JailbreakService.Result result = service.interact(player.getUniqueId(), block.getLocation(), where);
		String name = player.getName();
		switch (result.outcome()) {
			case STARTED -> {
				log.debug("JAILBREAK start {}", name);
				progress(player, result.secondsLeft());
			}
			case HOLDING -> progress(player, result.secondsLeft());
			case CANCELLED -> {
				actionBar.accept(player, messages.format(JailMessages.Key.JAILBREAK_CANCELLED, Map.of()));
				log.debug("JAILBREAK cancel {}", name);
			}
			case DONE -> {
				if (!Lockpicks.consumeOne(player)) {
					return;
				}
				pipeline.release(player, ReleaseReason.ESCAPED);
				crimes.commit(player, Crimes.JAILBREAK, where);
				player.sendMessage(messages.format(JailMessages.Key.JAILBREAK_DONE, Map.of()));
				log.debug("JAILBREAK done {}", name);
			}
		}
	}

	private void progress(Player player, int secondsLeft) {
		actionBar.accept(player, messages.format(JailMessages.Key.JAILBREAK_PROGRESS,
		                                         Map.of("seconds", String.valueOf(secondsLeft))));
	}
}
