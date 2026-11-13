package org.luckyraven.gangland.copsncrooks.listener.hunter;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.core.bounty.Bounty;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;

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

	private final Contracts               contracts;
	private final HunterSettings.Loader   settings;
	private final GangMembership          gangs;
	private final UserManager<Player>     users;
	private final HunterMessages          messages;

	public LicensePayoutListener(Contracts contracts, HunterSettings.Loader settings, GangMembership gangs,
	                             @Qualifier("online") UserManager<Player> users, HunterMessages messages) {
		this.contracts = contracts;
		this.settings  = settings;
		this.gangs     = gangs;
		this.users     = users;
		this.messages  = messages;
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onArrested(ArrestedEvent event) {
		Player arrested = event.getPlayer();
		UUID   captorId = event.getCaptor();

		if (event.getOrigin() == ArrestOrigin.DEAD_OR_ALIVE && captorId != null) {
			pay(event, arrested, captorId);
		}

		// a stray contract of another hunter on the delivered target
		contracts.endOnTarget(arrested.getUniqueId(), Contracts.End.ARRESTED);
	}

	private void pay(ArrestedEvent event, Player arrested, UUID captorId) {
		if (gangs.alliedOrSame(captorId, arrested.getUniqueId())) {
			return;
		}

		Player captor = Bukkit.getPlayer(captorId);
		if (captor == null) {
			return;
		}

		User<Player> captorUser = users.getUser(captor);
		User<Player> targetUser = users.getUser(arrested);
		if (captorUser == null || targetUser == null) {
			return;
		}

		HunterSettings.License license = settings.get().license();
		Bounty                 bounty  = targetUser.getBounty();
		BigDecimal             posted  = bounty.getPostedAmountExcluding(Bounty.posterId(captor));
		BigDecimal share = BigDecimal.valueOf(Math.min(license.fineShare() * event.getFinePaid(),
		                                               license.fineShareCap())).setScale(2, RoundingMode.DOWN);

		if (posted.signum() > 0) {
			bounty.claimPosted();
		}

		BigDecimal total = posted.add(share);
		if (total.signum() > 0) {
			captorUser.getEconomy().depositAmount(total);
		}

		String symbol = Settings.getMoneySymbol() == null ? "$" : Settings.getMoneySymbol();
		captor.sendMessage(messages.format(HunterMessages.Key.CAPTURE_PAYOUT, Map.of("money_symbol", symbol,
		                                                                              "posted", Settings.formatAmount(posted),
		                                                                              "share", Settings.formatAmount(share),
		                                                                              "amount", Settings.formatAmount(total),
		                                                                              "player", arrested.getName())));
		log.debug("CONTRACT payout {} posted={} share={}", captor.getName(), posted.toPlainString(), share.toPlainString());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(PlayerDeathEvent event) {
		contracts.endOnTarget(event.getEntity().getUniqueId(), Contracts.End.KILLED);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent event) {
		UUID id = event.getPlayer().getUniqueId();

		contracts.endOnTarget(id, Contracts.End.QUIT);
		if (contracts.active(id) != null) {
			contracts.end(id, Contracts.End.QUIT);
		}
	}
}
