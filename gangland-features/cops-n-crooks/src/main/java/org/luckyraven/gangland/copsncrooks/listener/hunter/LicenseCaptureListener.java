package org.luckyraven.gangland.copsncrooks.listener.hunter;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.wanted.report.CopCrimeReports;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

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

	public LicenseCaptureListener(JavaPlugin plugin, Contracts contracts, HunterSettings.Loader settings,
	                              DetainmentService detainment, DetainmentRegistry registry, TransitService transit,
	                              CopCrimeReports reports, HunterMessages messages) {
	}

	/** Test seam: the clock of the hold. */
	void setClock(LongSupplier clock) {
	}

	/** Test seam: how a downed target is stood up. */
	void setRevival(Revival revival) {
	}

	@EventHandler
	public void onInteract(PlayerInteractEntityEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
