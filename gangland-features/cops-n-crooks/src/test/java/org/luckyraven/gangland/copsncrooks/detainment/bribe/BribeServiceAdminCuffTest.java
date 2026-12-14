package org.luckyraven.gangland.copsncrooks.detainment.bribe;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.core.wanted.WantedCause;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 admin cuff (P-N05-2, D-10, CJ-17): no cop holds the cuff lock after {@code /glw cuff}; the lead of the
 * transport leg takes the handcuff bribe instead, and every other combination keeps the shipped WRONG_COP.
 */
@DisplayName("BribeService.mayBribe - admin cuff")
class BribeServiceAdminCuffTest {

	private final UUID playerId = UUID.randomUUID();
	private final UUID leadId   = UUID.randomUUID();
	private final UUID otherId  = UUID.randomUUID();

	private Player                    player;
	private DetainmentService         detainment;
	private DetainmentEconomyContract economy;
	private WantedClearContract       wanted;
	private ReleasePipeline           release;
	private CuffLockRegistry          locks;
	private BribeService              bribes;
	private CopNpc                    lead;
	private CopNpc                    other;

	private CopNpc cop(UUID id) {
		CopNpc cop = mock(CopNpc.class);
		NPC    npc = mock(NPC.class);
		when(npc.getUniqueId()).thenReturn(id);
		when(cop.getNpc()).thenReturn(npc);
		return cop;
	}

	@BeforeEach
	void setUp() {
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(playerId);

		detainment = mock(DetainmentService.class);
		when(detainment.isHandcuffed(player)).thenReturn(true);

		DetainmentCostsContract costs = mock(DetainmentCostsContract.class);
		when(costs.computeHandcuffBribeCost(2)).thenReturn(1000.0);
		wanted = mock(WantedClearContract.class);
		when(wanted.getWantedLevel(playerId)).thenReturn(2);
		economy = mock(DetainmentEconomyContract.class);
		when(economy.tryCharge(eq(player), anyDouble())).thenReturn(ChargeResult.SUCCESS);
		release = mock(ReleasePipeline.class);
		locks   = new CuffLockRegistry();

		bribes = new BribeService(detainment, mock(DetainmentRegistry.class), costs, economy, wanted, release, locks,
		                          mock(DetainmentSoundContract.class));
		lead  = cop(leadId);
		other = cop(otherId);
	}

	@Test
	@DisplayName("no lock owner and the transport lead is this cop: mayBribe is true and the bribe charges and releases")
	void noLockOwner_transportLead_mayBribe() {
		bribes.setTransportLead(id -> id.equals(playerId) ? leadId : null);

		assertTrue(bribes.mayBribe(playerId, lead));
		assertEquals(BribeResult.SUCCESS, bribes.tryHandcuffBribe(player, lead));

		verify(economy).tryCharge(player, 1000.0);
		verify(wanted).clearWanted(playerId, WantedCause.BRIBE);
		verify(release).release(player, ReleaseReason.HANDCUFF_BRIBE);
		verify(lead).transitionTo(org.luckyraven.gangland.copsncrooks.npc.police.state.CopState.RETURNING);
	}

	@Test
	@DisplayName("no lock owner and the transport lead is another cop: WRONG_COP, nothing charged")
	void noLockOwner_otherCop_wrongCop() {
		bribes.setTransportLead(id -> leadId);

		assertFalse(bribes.mayBribe(playerId, other));
		assertEquals(BribeResult.WRONG_COP, bribes.tryHandcuffBribe(player, other));

		verify(economy, never()).tryCharge(any(), anyDouble());
		verify(release, never()).release(any(), any());
	}

	@Test
	@DisplayName("the lock is owned by another cop: WRONG_COP even for the cop that leads a leg")
	void lockOwnedByAnotherCop_leadStillWrongCop() {
		locks.tryAcquire(playerId, otherId);
		bribes.setTransportLead(id -> leadId);

		assertFalse(bribes.mayBribe(playerId, lead));
		assertEquals(BribeResult.WRONG_COP, bribes.tryHandcuffBribe(player, lead));
		verify(economy, never()).tryCharge(any(), anyDouble());
	}

	@Test
	@DisplayName("the lock owner is this cop: mayBribe is true without asking the transport (cop cuff unchanged)")
	void lockOwner_isThisCop_mayBribe() {
		locks.tryAcquire(playerId, otherId);
		bribes.setTransportLead(id -> {
			throw new AssertionError("the transport must not be asked when a lock owner exists");
		});

		assertTrue(bribes.mayBribe(playerId, other));
		assertEquals(BribeResult.SUCCESS, bribes.tryHandcuffBribe(player, other));
	}

	@Test
	@DisplayName("no transport lead (the timer variant) and no lock owner: nobody to bribe, WRONG_COP")
	void noTransport_noOwner_wrongCop() {
		bribes.setTransportLead(id -> null);

		assertFalse(bribes.mayBribe(playerId, lead));
		assertEquals(BribeResult.WRONG_COP, bribes.tryHandcuffBribe(player, lead));
	}

	@Test
	@DisplayName("the default transport lead (never wired, Citizens/transport absent) answers nobody")
	void defaultLead_isNobody() {
		assertFalse(bribes.mayBribe(playerId, lead));
		assertEquals(BribeResult.WRONG_COP, bribes.tryHandcuffBribe(player, lead));
	}

	@Test
	@DisplayName("a player who is not handcuffed is still NOT_HANDCUFFED, before the cop is checked")
	void notHandcuffed_stillNotHandcuffed() {
		when(detainment.isHandcuffed(player)).thenReturn(false);
		bribes.setTransportLead(id -> leadId);

		assertEquals(BribeResult.NOT_HANDCUFFED, bribes.tryHandcuffBribe(player, lead));
	}
}
