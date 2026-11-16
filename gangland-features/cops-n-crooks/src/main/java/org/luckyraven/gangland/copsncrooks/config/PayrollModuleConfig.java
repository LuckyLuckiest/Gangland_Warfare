package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.npc.police.dispatch.Dispatcher;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.EvasionClock;
import org.luckyraven.gangland.copsncrooks.wanted.payroll.PayrollBuffs;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserLookupContract;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.turf.powerups.ActiveBuffManager;
import org.luckyraven.gangland.turf.powerups.PowerupRegistry;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;

/**
 * Owner lane payroll (SPEC-0.22.0): produces {@link PayrollBuffs} and setter-injects its two scales into the
 * {@link Dispatcher} and the {@link EvasionClock}, so neither of their own bean methods is edited. The parameters are
 * the ordering edges.
 */
@Configuration(phase = Phase.CONFIG)
public class PayrollModuleConfig {

	@Bean
	public PayrollBuffs payrollBuffs(PlaceNames places, UserLookupContract users, GangMembership membership,
	                                 ActiveBuffManager activeBuffs, PowerupRegistry registry, Dispatcher dispatcher,
	                                 EvasionClock clock) {
		PayrollBuffs buffs = new PayrollBuffs(places, player -> {
			User<Player> user = users.findByPlayer(player);
			return user == null || !user.hasGang() ? -1 : user.getGangId();
		}, membership::gangsAllied, activeBuffs::effectiveMultiplier, registry::payrollLimits);

		dispatcher.setEtaScale(player -> {
			Location at = player.getLocation();
			return at == null ? 1.0 : buffs.dispatchScale(player, at);
		});
		clock.setRadiusScale(player -> {
			Location at = player.getLocation();
			return at == null ? 1.0 : buffs.searchScale(player, at);
		});
		return buffs;
	}
}
