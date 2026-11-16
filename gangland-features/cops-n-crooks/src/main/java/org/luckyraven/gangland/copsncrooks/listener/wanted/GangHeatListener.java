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
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.util.Optional;

/**
 * Gang heat (0.22.0, P-HEAT-1, P-HEAT-5): a crime by a member of the owner gang inside the gang's own turf heats it up; a
 * jailed member loses a running raid.
 *
 * @since 0.22.0
 */
@ListenerHandler
public class GangHeatListener implements Listener {

	private final GangHeatMeter          meter;
	private final RaidService            raids;
	private final TurfOwnerLookup        lookup;
	private final GangMembership         gangs;
	private final ChaseConfigLoader      config;
	private final GangHeatSettings.Source settings;

	public GangHeatListener(GangHeatMeter meter, RaidService raids, TurfOwnerLookup lookup, GangMembership gangs,
	                        ChaseConfigLoader config, GangHeatSettings.Source settings) {
		this.meter = meter;
		this.raids = raids;
		this.lookup = lookup;
		this.gangs = gangs;
		this.config = config;
		this.settings = settings;
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onCrime(CrimeCommittedEvent event) {
		if (!settings.get().enabled()) return;

		int weight = config.get().heat().weightOf(event.getCrimeId());
		if (weight <= 0) return;

		Optional<TurfPlace> turf = lookup.at(event.getLocation());
		if (turf.isEmpty()) return;
		if (gangs.gangIdOf(event.getPlayer().getUniqueId()) != turf.get().ownerGangId()) return;

		meter.add(turf.get(), weight);
		raids.onHeat(turf.get());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onArrested(ArrestedEvent event) {
		raids.onArrested(event.getPlayer().getUniqueId());
	}
}
