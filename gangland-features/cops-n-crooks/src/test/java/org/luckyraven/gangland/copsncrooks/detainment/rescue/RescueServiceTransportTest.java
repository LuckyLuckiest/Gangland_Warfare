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
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportFixture;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane transport (P-TRANS-4): the shipped hold-click rescue must also work on the transport driver, whose state
 * is TRANSPORTING and not GUARDING. A freed driver is not pushed into PURSUING: the leg's cops are destroyed by the
 * release path, not turned on the crowd.
 */
@DisplayName("RescueService - the transport driver")
@SuppressWarnings("unchecked")
class RescueServiceTransportTest {

	private final UUID rescuerId  = UUID.randomUUID();
	private final UUID prisonerId = UUID.randomUUID();

	private final long[] now = {0L};

	private DetainmentService              detainment;
	private ReleasePipeline                pipeline;
	private CopManager                     copManager;
	private Player                         rescuer;
	private Player                         prisoner;
	private CopNpc                         driver;
	private Entity                         driverEntity;
	private RescueService                  service;
	private MockedStatic<ActionBarManager> bar;

	@BeforeEach
	void setUp() {
		copManager = mock(CopManager.class);
		detainment = mock(DetainmentService.class);
		pipeline   = mock(ReleasePipeline.class);
		GangMembership        gangs    = mock(GangMembership.class);
		UserManager<Player>   users    = mock(UserManager.class);
		WantedMessages        messages = mock(WantedMessages.class);
		User<Player>          user     = mock(User.class);
		rescuer      = mock(Player.class);
		prisoner     = mock(Player.class);
		driver       = mock(CopNpc.class);
		driverEntity = mock(Entity.class);

		when(rescuer.getUniqueId()).thenReturn(rescuerId);
		when(rescuer.getName()).thenReturn("Rex");
		when(prisoner.getUniqueId()).thenReturn(prisonerId);
		when(prisoner.getName()).thenReturn("Alex");
		when(copManager.findCopByEntity(driverEntity)).thenReturn(driver);
		when(driver.isValid()).thenReturn(true);
		when(driver.getGuardedPlayerId()).thenReturn(prisonerId);
		when(detainment.isHandcuffed(prisoner)).thenReturn(true);
		when(detainment.isRestrained(rescuer)).thenReturn(false);
		when(gangs.alliedOrSame(rescuerId, prisonerId)).thenReturn(true);
		when(users.getUser(any(Player.class))).thenReturn(user);
		when(messages.format(any(), any())).thenReturn("msg");

		bar = mockStatic(ActionBarManager.class);

		service = new RescueService(() -> new RescueSettings(true, 3, 1), copManager, detainment,
		                            mock(CuffLockRegistry.class), pipeline, gangs, mock(WantedStars.class), users,
		                            messages, mock(JavaPlugin.class), id -> id.equals(prisonerId) ? prisoner : null,
		                            () -> now[0]);
	}

	@AfterEach
	void tearDown() {
		bar.close();
	}

	/** Looks the state up first: a lookup that throws inside a when(..) argument would leave a stubbing unfinished. */
	private void driverIsTransporting() {
		CopState transporting = TransportFixture.transporting();
		when(driver.getCurrentState()).thenReturn(transporting);
	}

	private void holdEvery200(long fromMs, long toMs) {
		for (long t = fromMs; t <= toMs; t += 200) {
			now[0] = t;
			service.onClick(rescuer, driverEntity);
		}
	}

	@Test
	@DisplayName("holding 3 s on the TRANSPORTING driver frees the prisoner as RESCUED exactly once")
	void transportingDriver_frees() {
		driverIsTransporting();
		holdEvery200(0, 3000);

		verify(pipeline, times(1)).release(prisoner, ReleaseReason.RESCUED);
	}

	@Test
	@DisplayName("a freed transport driver is not pushed to PURSUING and keeps its guarded id for the leg to clear")
	void freedDriver_notPushedToPursuing() {
		driverIsTransporting();
		holdEvery200(0, 3000);

		verify(pipeline, times(1)).release(prisoner, ReleaseReason.RESCUED);
		verify(driver, never()).transitionTo(CopState.PURSUING);
		verify(driver, never()).setGuardedPlayerId(null);
	}

	@Test
	@DisplayName("2.8 s on the transport driver frees nobody (the hold time is unchanged)")
	void transportingDriver_shortHold_doesNotFree() {
		driverIsTransporting();
		holdEvery200(0, 2800);

		verify(pipeline, never()).release(any(), any());
	}

	@Test
	@DisplayName("a prisoner who is no longer cuffed is not released through the TRANSPORTING driver")
	void transportingDriver_notCuffed_noRelease() {
		driverIsTransporting();
		when(detainment.isHandcuffed(prisoner)).thenReturn(false);

		holdEvery200(0, 3000);

		verify(pipeline, never()).release(any(), any());
	}

	@Test
	@DisplayName("a cop in any other non-guarding state is still not rescuable")
	void otherState_stillIgnored() {
		when(driver.getCurrentState()).thenReturn(CopState.PATROL);

		holdEvery200(0, 3000);

		verify(pipeline, never()).release(any(), any());
	}
}
