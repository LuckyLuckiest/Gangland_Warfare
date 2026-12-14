package org.luckyraven.gangland.copsncrooks.config;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportLeg;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.mockito.ArgumentCaptor;

import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.23.2 admin cuff (C5): {@code installTransport} gives the bribe service its transport-lead lookup. */
@DisplayName("TransportModuleConfig - the bribe transport lead")
class TransportModuleConfigBribeLeadTest {

	private final UUID prisonerId = UUID.randomUUID();
	private final UUID leadNpcId  = UUID.randomUUID();

	private TransportService  service;
	private BribeService      bribes;
	private DependencyContainer container;

	@BeforeEach
	void setUp() {
		container = mock(DependencyContainer.class);
		service   = mock(TransportService.class);
		bribes    = mock(BribeService.class);
		when(container.getInstance(CopManager.class)).thenReturn(mock(CopManager.class));
		when(container.getInstance(TransitService.class)).thenReturn(mock(TransitService.class));
		when(container.getInstance(TransportService.class)).thenReturn(service);
		when(container.getInstance(BribeService.class)).thenReturn(bribes);
	}

	@SuppressWarnings("unchecked")
	private Function<UUID, UUID> installedLead() {
		new TransportModuleConfig(mock(JavaPlugin.class), container).installTransport();

		ArgumentCaptor<Function<UUID, UUID>> lead = ArgumentCaptor.forClass(Function.class);
		verify(bribes).setTransportLead(lead.capture());
		return lead.getValue();
	}

	@Test
	@DisplayName("the lead is the leg lead's NPC id (the id tryHandcuffBribe compares), null for a prisoner with no leg")
	void leadIsTheDriversNpcId() {
		CopNpc driver = mock(CopNpc.class);
		NPC    npc    = mock(NPC.class);
		when(npc.getUniqueId()).thenReturn(leadNpcId);
		when(driver.getNpc()).thenReturn(npc);
		TransportLeg leg = mock(TransportLeg.class);
		when(leg.lead()).thenReturn(driver);
		when(service.legOf(prisonerId)).thenReturn(leg);

		Function<UUID, UUID> lead = installedLead();

		assertEquals(leadNpcId, lead.apply(prisonerId));
		assertNull(lead.apply(UUID.randomUUID()));
	}

	@Test
	@DisplayName("a leg with no live lead (lead() null) gives a null lead id")
	void nullLeadGivesNull() {
		TransportLeg leg = mock(TransportLeg.class);
		when(leg.lead()).thenReturn(null);
		when(service.legOf(prisonerId)).thenReturn(leg);

		assertNull(installedLead().apply(prisonerId));
	}

	@Test
	@DisplayName("installTransport does not throw when no bribe service is registered")
	void noBribeService_noThrow() {
		when(container.getInstance(BribeService.class)).thenReturn(null);

		new TransportModuleConfig(mock(JavaPlugin.class), container).installTransport();
	}
}
