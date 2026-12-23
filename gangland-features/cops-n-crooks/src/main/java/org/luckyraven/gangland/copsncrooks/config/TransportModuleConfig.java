package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.rescue.RescueService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportAlerts;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportLeg;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportMessages;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.UUID;

/** 0.22.0 lane transport (SPEC-0.22.0 section 15): the escorted-walk beans and the hooks that wire them. */
@Configuration(phase = Phase.CONFIG)
public class TransportModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public TransportModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	@Bean
	public TransportMessages transportMessages(FileManager fileManager) {
		return new TransportMessages(fileManager);
	}

	/** Reads {@code Transport.*} live on every call, so a settings reload takes effect without a restart. */
	@Bean
	public TransportAlerts transportAlerts(FileManager fileManager, GangMembership gangs,
	                                       TransportMessages messages) {
		return new TransportAlerts(() -> TransportSettings.load(fileManager), gangs, () -> Bukkit.getOnlinePlayers(),
		                           Bukkit::getPlayer, messages, System::currentTimeMillis);
	}

	/**
	 * The transit bean is built before this service exists, so {@link #installTransport} hands the service back to it;
	 * the exits go the other way round (commit, release, hand-back). The hold-click rescue is wired here, not in
	 * {@code installTransport}, so the rescue bean is a graph edge rather than a container lookup.
	 */
	@Bean
	public TransportService transportService(FileManager fileManager, StationRegistry stations,
	                                         CopSpawnManager spawner, NpcMarkManager markManager,
	                                         DetainmentRegistry detainmentRegistry, DetainmentService detainmentService,
	                                         TransportAlerts alerts, TransportMessages messages,
	                                         TransitService transit, ReleasePipeline releasePipeline,
	                                         RescueService rescue) {
		TransportService service = new TransportService(plugin, () -> TransportSettings.load(fileManager), stations,
		                                                spawner, markManager, detainmentRegistry, detainmentService,
		                                                alerts, messages, Bukkit::getPlayer,
		                                                Settings::isCitizensAvailable, System::currentTimeMillis,
		                                                new TransportService.Exits(transit::commitNow,
		                                                                           releasePipeline::release,
		                                                                           transit::resumeOnJoin));
		rescue.setTransportEnd(id -> service.end(id, TransportService.End.RESCUE_CLICK));
		return service;
	}

	/**
	 * Hands the transport service to the transit service, registers the leg cops with the cop manager, and gives the
	 * transport the squad lookup for the cease-fire and the attacker release hook (same as the patrol wiring). 0.23.2:
	 * also gives the bribe service the transport lead, so a handcuff bribe can name the cop leading the prisoner.
	 */
	@PostConstruct
	public void installTransport() {
		TransportService transport  = container.getInstance(TransportService.class);
		CopManager       copManager = container.getInstance(CopManager.class);
		BribeService     bribes     = container.getInstance(BribeService.class);

		container.getInstance(TransitService.class).setTransport(transport);
		copManager.addCopResolver(transport::legCopOf);
		transport.setGroupLookup(copManager::groupOf);
		copManager.addCopAttackerReleaseHook(transport::releaseAttacker);
		if (bribes != null) {
			bribes.setTransportLead(prisonerId -> leadId(transport, prisonerId));
		}
	}

	/** The NPC id of the cop leading {@code prisonerId}'s leg, or {@code null} with no leg or no live lead. */
	private static UUID leadId(TransportService transport, UUID prisonerId) {
		TransportLeg leg  = transport.legOf(prisonerId);
		CopNpc       lead = leg == null ? null : leg.lead();
		return lead == null ? null : lead.getNpc().getUniqueId();
	}
}
