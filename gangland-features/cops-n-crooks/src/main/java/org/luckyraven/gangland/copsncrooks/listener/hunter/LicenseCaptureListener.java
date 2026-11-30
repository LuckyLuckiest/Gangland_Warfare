package org.luckyraven.gangland.copsncrooks.listener.hunter;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.wanted.report.CopCrimeReports;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.util.ActionBarManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * 0.22.0 P-LIC-4: a licensed hunter holds right-click on his downed contract target for {@code Capture_Hold_Seconds}
 * (the RescueService hold pattern) and captures him: the target is stood up through the core downed respawn, then
 * handcuffed with origin {@code DEAD_OR_ALIVE}, the captor recorded on his detainment row and his transit scheduled, so
 * intake charges a normal charge sheet. The capture ends the hunter's contract ({@code End.CAPTURED}) as its last step.
 *
 * @since 0.22.0
 */
@CustomLog
@ListenerHandler
public class LicenseCaptureListener implements Listener {

	/** Longest pause between two clicks that still counts as one continuous hold. */
	static final long GAP_MS = 1000L;

	/** Stands a downed player back up where he fell; the core's respawn button is the only door a module has. */
	public interface Revival {

		/** True when {@code target} is on his feet afterwards. */
		boolean revive(Player target);
	}

	private record Hold(UUID targetId, long startedAt, long lastClickAt) {
	}

	private static final Revival LIVE = LicenseCaptureListener::reviveThroughCore;

	private final JavaPlugin                plugin;
	private final Contracts                 contracts;
	private final HunterSettings.Loader     settings;
	private final DetainmentService         detainment;
	private final DetainmentRegistry        registry;
	private final TransitService            transit;
	private final CopCrimeReports           reports;
	private final HunterMessages            messages;
	private final CaptureWindows            windows;
	private final Map<UUID, Hold>           holds = new HashMap<>();
	private       LongSupplier              clock = System::currentTimeMillis;
	private       Revival                   revival = LIVE;

	public LicenseCaptureListener(JavaPlugin plugin, Contracts contracts, HunterSettings.Loader settings,
	                              DetainmentService detainment, DetainmentRegistry registry, TransitService transit,
	                              CopCrimeReports reports, HunterMessages messages, CaptureWindows windows) {
		this.plugin     = plugin;
		this.contracts  = contracts;
		this.settings   = settings;
		this.detainment = detainment;
		this.registry   = registry;
		this.transit    = transit;
		this.reports    = reports;
		this.messages   = messages;
		this.windows    = windows;
	}

	/** Test seam: the clock of the hold. */
	void setClock(LongSupplier clock) {
		this.clock = clock;
	}

	/** Test seam: how a downed target is stood up. */
	void setRevival(Revival revival) {
		this.revival = revival;
	}

	/** judge-fix r1 M5: a hunter who quits drops his hold, so coming back inside the gap does not resume it. */
	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		holds.remove(event.getPlayer().getUniqueId());
	}

	@EventHandler
	public void onInteract(PlayerInteractEntityEvent event) {
		if (event.getHand() != EquipmentSlot.HAND) {
			return;
		}
		Player hunter   = event.getPlayer();
		UUID   hunterId = hunter.getUniqueId();
		if (!(event.getRightClicked() instanceof Player target) || !settings.get().license().enabled()) {
			holds.remove(hunterId);
			return;
		}
		UUID targetId = target.getUniqueId();

		Contracts.Contract contract = contracts.active(hunterId);
		if (contract == null || !targetId.equals(contract.target()) || !DownedPlayerRegistry.isDowned(targetId)
		    || detainment.isRestrained(hunter) || detainment.isRestrained(target)) {
			holds.remove(hunterId);
			return;
		}

		long now  = clock.getAsLong();
		Hold hold = holds.get(hunterId);
		if (hold == null || !hold.targetId().equals(targetId) || now - hold.lastClickAt() > GAP_MS) {
			hold = new Hold(targetId, now, now);
		} else {
			hold = new Hold(targetId, hold.startedAt(), now);
		}
		holds.put(hunterId, hold);

		long holdMs  = settings.get().license().captureHoldSeconds() * 1000L;
		long elapsed = now - hold.startedAt();
		if (elapsed >= holdMs) {
			capture(hunter, target);
			return;
		}
		int seconds = (int) Math.ceil((holdMs - elapsed) / 1000.0);
		ActionBarManager.send(plugin, hunter, messages.format(HunterMessages.Key.CAPTURE_PROGRESS, Map.of(
				"player", target.getName(), "seconds", String.valueOf(seconds))), 40L);
	}

	private void capture(Player hunter, Player target) {
		UUID hunterId = hunter.getUniqueId();
		UUID targetId = target.getUniqueId();
		holds.remove(hunterId);

		Map<String, String> who = Map.of("player", target.getName());

		// C-72: inside an open capture window the window stands him up (the core respawn may be off); otherwise the
		// old flow, the core revival.
		boolean standing = windows.isOpen(targetId) ? windows.close(targetId, CaptureWindows.Exit.CAPTURED)
		                                            : revival.revive(target);
		if (!standing) {
			hunter.sendMessage(messages.format(HunterMessages.Key.CAPTURE_FAILED, who));
			return;
		}

		detainment.handcuff(target, ArrestOrigin.DEAD_OR_ALIVE);
		registry.setCaptor(targetId, hunterId);
		transit.schedule(target);
		contracts.end(hunterId, Contracts.End.CAPTURED); // P-LIC-6: the capture ends the contract, never the payout
		reports.drop(target, "captured");
		hunter.sendMessage(messages.format(HunterMessages.Key.CAPTURE_DONE, who));
		log.debug("CONTRACT capture {} -> {}", hunter.getName(), target.getName());
	}

	/** The core's respawn button, pressed for him; 'glw' literal because the impl's short prefix is not in the api. */
	private static boolean reviveThroughCore(Player target) {
		Location at = target.getLocation().clone();
		target.performCommand("glw respawn");
		if (DownedPlayerRegistry.isDowned(target.getUniqueId())) {
			return false;
		}
		World world = at.getWorld();
		if (world != null) {
			target.teleport(at);
		}
		return true;
	}
}
