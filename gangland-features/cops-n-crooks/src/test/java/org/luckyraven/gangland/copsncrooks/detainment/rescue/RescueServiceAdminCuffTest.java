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
 * 0.23.2 admin cuff (P-N05-2): an escort started by the transit for an ADMIN-cuffed player has no cuff-lock owner; the
 * shipped TRANSPORTING rule frees him all the same. Pins the shipped rule: no production change in this lane.
 */
@DisplayName("RescueService - the escort of an admin cuff")
@SuppressWarnings("unchecked")
class RescueServiceAdminCuffTest {

	private final UUID rescuerId  = UUID.randomUUID();
	private final UUID prisonerId = UUID.randomUUID();

	private final long[] now = {0L};

	private ReleasePipeline                pipeline;
	private Player                         rescuer;
	private Player                         prisoner;
	private CopNpc                         driver;
	private Entity                         driverEntity;
	private CuffLockRegistry               locks;
	private RescueService                  service;
	private MockedStatic<ActionBarManager> bar;

	@BeforeEach
	void setUp() {
		CopManager copManager = mock(CopManager.class);
		DetainmentService detainment = mock(DetainmentService.class);
		pipeline = mock(ReleasePipeline.class);
		GangMembership      gangs    = mock(GangMembership.class);
		UserManager<Player> users    = mock(UserManager.class);
		WantedMessages      messages = mock(WantedMessages.class);
		User<Player>        user     = mock(User.class);
		rescuer      = mock(Player.class);
		prisoner     = mock(Player.class);
		driver       = mock(CopNpc.class);
		driverEntity = mock(Entity.class);
		locks        = new CuffLockRegistry();

		when(rescuer.getUniqueId()).thenReturn(rescuerId);
		when(rescuer.getName()).thenReturn("Rex");
		when(prisoner.getUniqueId()).thenReturn(prisonerId);
		when(prisoner.getName()).thenReturn("Alex");
		when(copManager.findCopByEntity(driverEntity)).thenReturn(driver);
		when(driver.isValid()).thenReturn(true);
		when(driver.getGuardedPlayerId()).thenReturn(prisonerId);
		CopState transporting = TransportFixture.transporting();
		when(driver.getCurrentState()).thenReturn(transporting);
		when(detainment.isHandcuffed(prisoner)).thenReturn(true);
		when(detainment.isRestrained(rescuer)).thenReturn(false);
		when(gangs.alliedOrSame(rescuerId, prisonerId)).thenReturn(true);
		when(users.getUser(any(Player.class))).thenReturn(user);
		when(messages.format(any(), any())).thenReturn("msg");

		bar = mockStatic(ActionBarManager.class);

		service = new RescueService(() -> new RescueSettings(true, 3, 1), copManager, detainment, locks, pipeline, gangs,
		                            mock(WantedStars.class), users, messages, mock(JavaPlugin.class),
		                            id -> id.equals(prisonerId) ? prisoner : null, () -> now[0]);
	}

	@AfterEach
	void tearDown() {
		bar.close();
	}

	private void holdEvery200(long fromMs, long toMs) {
		for (long t = fromMs; t <= toMs; t += 200) {
			now[0] = t;
			service.onClick(rescuer, driverEntity);
		}
	}

	@Test
	@DisplayName("no cop holds the cuff lock and the escort is TRANSPORTING: a 3 s crew hold frees the prisoner as RESCUED")
	void transportingEscortOfAnAdminCuff_isRescuable() {
		holdEvery200(0, 3000);

		verify(pipeline, times(1)).release(prisoner, ReleaseReason.RESCUED);
	}

	@Test
	@DisplayName("a hold that stops short of the 3 s does not free him")
	void shortHold_doesNotFree() {
		holdEvery200(0, 2000);

		verify(pipeline, never()).release(any(), any());
	}
}
