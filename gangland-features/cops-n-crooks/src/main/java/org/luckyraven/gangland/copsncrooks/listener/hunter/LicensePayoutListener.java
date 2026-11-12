package org.luckyraven.gangland.copsncrooks.listener.hunter;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * 0.22.0 P-LIC-5 and P-LIC-6: pays the captor at intake and ends contracts. An alive delivery
 * ({@link ArrestedEvent} origin DEAD_OR_ALIVE with a captor) pays the captor the escrow others posted
 * ({@code claimPosted}, once) plus {@code Fine_Share} of the fine paid, at most {@code Fine_Share_Cap}; gang mates and
 * allies get nothing. The payout is keyed on the event alone (origin and captor, both persisted on the detainment
 * row): the contract ended at capture, so expiry, a restart or a quit during the transit cost the captor nothing, and
 * the payout never ends the captor's own (possibly new) contract. Every arrest ends a contract still on the target, a
 * kill (death) and either side quitting end the contract.
 *
 * @since 0.22.0
 */
@CustomLog
@ListenerHandler
public class LicensePayoutListener implements Listener {

	public LicensePayoutListener(Contracts contracts, HunterSettings.Loader settings, GangMembership gangs,
	                             @Qualifier("online") UserManager<Player> users, HunterMessages messages) {
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onArrested(ArrestedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(PlayerDeathEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
