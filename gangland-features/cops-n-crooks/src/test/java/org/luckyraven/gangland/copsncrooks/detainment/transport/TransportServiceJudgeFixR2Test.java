package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 transport judge-fix r1 (C-66 Q4): a squad in standoff stands the escort down, like a cease-fire. */
@DisplayName("TransportService - judge-fix r1 standoff")
class TransportServiceJudgeFixR2Test {

	private TransportFixture fixture;

	@BeforeEach
	void setUp() {
		fixture = new TransportFixture();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
	}

	private TransportLeg begin(TransportService service) {
		TransportService.Outcome outcome = service.start(fixture.prisoner);
		assertTrue(outcome.isStarted(), "expected a leg, fell back: " + outcome.fallbackReason());
		return outcome.leg();
	}

	private CopNpc fight(TransportService service, TransportLeg leg, Player attacker, CopGroup squad) {
		service.setGroupLookup((Function<UUID, CopGroup>) id -> id.equals(attacker.getUniqueId()) ? squad : null);
		CopNpc escort = leg.getEscorts().get(0);
		escort.transitionTo(CopState.COMBAT);
		escort.setCombatForced(true);
		escort.setTargetPlayerId(attacker.getUniqueId());
		return escort;
	}

	@Test
	@DisplayName("an escort fighting an attacker whose squad is in standoff stands down to TRANSPORTING")
	void standoff_standsDownEscort() {
		TransportService service  = fixture.service();
		TransportLeg     leg      = begin(service);
		Player           attacker = fixture.player(10, 10);
		CopGroup         squad    = mock(CopGroup.class);
		when(squad.isStandoff(anyLong())).thenReturn(true);
		CopNpc escort = fight(service, leg, attacker, squad);

		service.tick();

		verify(escort, never()).tick(attacker);
		assertEquals(CopState.TRANSPORTING, escort.getCurrentState());
		assertNull(escort.getTargetPlayerId());
	}

	@Test
	@DisplayName("guard: a live squad (no cease-fire, no standoff) keeps the escort fighting")
	void liveSquad_keepsFighting() {
		TransportService service  = fixture.service();
		TransportLeg     leg      = begin(service);
		Player           attacker = fixture.player(10, 10);
		CopGroup         squad    = mock(CopGroup.class);
		CopNpc           escort   = fight(service, leg, attacker, squad);

		service.tick();

		verify(escort).tick(attacker);
	}
}
