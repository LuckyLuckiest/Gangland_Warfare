package org.luckyraven.gangland.copsncrooks.detainment.rescue;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.settings.RescueSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.MockedStatic;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** 0.22.0 transport M15: a hold-click rescue of a TRANSPORTING driver ends the leg as a rescue, before the release runs. */
@DisplayName("RescueService - ending a transport leg")
@SuppressWarnings("unchecked")
class RescueServiceTransportEndTest {

	private final UUID         rescuerId  = UUID.randomUUID();
	private final UUID         prisonerId = UUID.randomUUID();
	private final List<String> order      = new ArrayList<>();
	private final long[]       now        = {0L};

	private MockedStatic<ActionBarManager> bar;
	private RescueService                  service;
	private Entity                         copEntity;

	@BeforeEach
	void setUp() {
		CopManager        copManager = mock(CopManager.class);
		DetainmentService detainment = mock(DetainmentService.class);
		ReleasePipeline   pipeline   = mock(ReleasePipeline.class);
		GangMembership    gangs      = mock(GangMembership.class);
		WantedMessages    messages   = mock(WantedMessages.class);
		Player            rescuer    = mock(Player.class);
		Player            prisoner   = mock(Player.class);
		CopNpc            cop        = mock(CopNpc.class);
		copEntity = mock(Entity.class);
		when(rescuer.getUniqueId()).thenReturn(rescuerId);
		when(prisoner.getUniqueId()).thenReturn(prisonerId);
		when(prisoner.getName()).thenReturn("Alex");
		when(copManager.findCopByEntity(copEntity)).thenReturn(cop);
		when(cop.isValid()).thenReturn(true);
		when(cop.getCurrentState()).thenReturn(CopState.TRANSPORTING);
		when(cop.getGuardedPlayerId()).thenReturn(prisonerId);
		when(detainment.isHandcuffed(prisoner)).thenReturn(true);
		when(gangs.alliedOrSame(rescuerId, prisonerId)).thenReturn(true);
		when(messages.format(any(), any())).thenReturn("msg");
		doAnswer(inv -> order.add("release")).when(pipeline).release(prisoner, ReleaseReason.RESCUED);
		bar = mockStatic(ActionBarManager.class);

		service = new RescueService(() -> new RescueSettings(true, 1, 0), copManager, detainment,
		                            mock(CuffLockRegistry.class), pipeline, gangs, mock(WantedStars.class),
		                            mock(UserManager.class), messages, mock(JavaPlugin.class),
		                            id -> id.equals(prisonerId) ? prisoner : null, () -> now[0]);
		this.rescuer = rescuer;
	}

	private Player rescuer;

	@AfterEach
	void tearDown() {
		bar.close();
	}

	@Test
	@DisplayName("the transport end hook runs for the prisoner BEFORE the release pipeline")
	void transportEnded_beforeRelease() throws Exception {
		Consumer<UUID> hook = id -> order.add("end:" + id);
		Method         setter;
		try {
			setter = RescueService.class.getMethod("setTransportEnd", Consumer.class);
		} catch (NoSuchMethodException e) {
			throw new AssertionError("RescueService.setTransportEnd(Consumer<UUID>) is missing");
		}
		setter.invoke(service, hook);

		service.onClick(rescuer, copEntity);
		now[0] = 1_000L;
		service.onClick(rescuer, copEntity);

		assertEquals(List.of("end:" + prisonerId, "release"), order);
	}
}
