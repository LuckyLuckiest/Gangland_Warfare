package org.luckyraven.gangland.copsncrooks.listener.wanted;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMeter;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatSettings;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.RaidService;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * Gang heat (0.22.0, P-HEAT-1, P-HEAT-5): a crime by a member of the owner gang inside the gang's own turf heats it up; a
 * jailed member loses a running raid.
 *
 * @since 0.22.0
 */
@ListenerHandler
public class GangHeatListener implements Listener {

	public GangHeatListener(GangHeatMeter meter, RaidService raids, TurfOwnerLookup lookup, GangMembership gangs,
	                        ChaseConfigLoader config, GangHeatSettings.Source settings) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCrime(CrimeCommittedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onArrested(ArrestedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
