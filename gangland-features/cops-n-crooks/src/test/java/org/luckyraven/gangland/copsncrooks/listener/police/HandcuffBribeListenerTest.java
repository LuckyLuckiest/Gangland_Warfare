package org.luckyraven.gangland.copsncrooks.listener.police;

import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.HandcuffBribeView;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.23.2 admin cuff (C4): the listener asks {@link BribeService#mayBribe}, the one copy of the rule. */
@DisplayName("HandcuffBribeListener - one bribe rule")
class HandcuffBribeListenerTest {

	private final UUID playerId = UUID.randomUUID();
	private final UUID copId    = UUID.randomUUID();

	private NPCRightClickEvent  event;
	private Player              player;
	private DetainmentService   detainment;
	private BribeService        bribes;
	private HandcuffBribeView   view;
	private CopNpc              cop;
	private HandcuffBribeListener listener;

	@BeforeEach
	void setUp() {
		event      = mock(NPCRightClickEvent.class);
		player     = mock(Player.class);
		detainment = mock(DetainmentService.class);
		bribes     = mock(BribeService.class);
		view       = mock(HandcuffBribeView.class);
		cop        = mock(CopNpc.class);
		CopManager copManager = mock(CopManager.class);
		NPC        npc        = mock(NPC.class);
		Entity     entity     = mock(Entity.class);

		when(player.getUniqueId()).thenReturn(playerId);
		when(npc.getUniqueId()).thenReturn(copId);
		when(npc.getEntity()).thenReturn(entity);
		when(cop.getNpc()).thenReturn(npc);
		when(copManager.findCopByEntity(entity)).thenReturn(cop);
		when(event.getClicker()).thenReturn(player);
		when(event.getNPC()).thenReturn(npc);
		when(detainment.isHandcuffed(player)).thenReturn(true);

		// An empty lock registry: after an admin cuff no cop holds the lock.
		listener = new HandcuffBribeListener(detainment, copManager, new CuffLockRegistry(), view, bribes);
	}

	@Test
	@DisplayName("no lock owner but the service says this cop may be bribed: the bribe view opens")
	void mayBribe_opensTheView() {
		when(bribes.mayBribe(playerId, cop)).thenReturn(true);

		listener.onNpcRightClick(event);

		verify(view).open(player, cop);
	}

	@Test
	@DisplayName("the service says no: the view stays closed")
	void mayNotBribe_noView() {
		when(bribes.mayBribe(playerId, cop)).thenReturn(false);

		listener.onNpcRightClick(event);

		verify(view, never()).open(any(), any());
	}

	@Test
	@DisplayName("a player who is not handcuffed never reaches the rule or the view")
	void notHandcuffed_ignored() {
		when(detainment.isHandcuffed(player)).thenReturn(false);
		when(bribes.mayBribe(playerId, cop)).thenReturn(true);

		listener.onNpcRightClick(event);

		verify(view, never()).open(any(), any());
	}

	@Test
	@DisplayName("it stays gated on Citizens (its handler parameter is a Citizens class)")
	void staysCitizensGated() {
		ListenerHandler annotation = HandcuffBribeListener.class.getAnnotation(ListenerHandler.class);

		assertNotNull(annotation);
		assertEquals("isCitizensAvailable", annotation.condition());
	}
}
