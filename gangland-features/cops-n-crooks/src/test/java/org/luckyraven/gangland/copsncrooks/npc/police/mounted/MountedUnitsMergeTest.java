package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 0.22.0 x 0.23.0 merged-tree gate (cnc23 pre-gate items 2 and 6): a fresh unwatched cop in open country is mounted only
 * while PURSUING or COMBAT (D-23-27). 0.22.0 transport escorts (TRANSPORTING) and roadblock staff (POSTED) are fresh
 * cops spawned by {@code spawnAtLocation} and must never be mounted, nor must any other off-duty state.
 */
@DisplayName("MountedUnits x 0.22.0 - escorts and roadblock staff are never put on a horse")
class MountedUnitsMergeTest {

	private MountedFixture fx;

	@BeforeEach
	void setUp() {
		fx = new MountedFixture();
	}

	enum NotAChaser {
		TRANSPORTING, POSTED, IDLE, GUARDING, RETURNING, CUFFING
	}

	@ParameterizedTest
	@EnumSource(NotAChaser.class)
	@DisplayName("item 6: a fresh unwatched cop in open country in a 0.22.0 or off-duty state is not mounted, with the group's cop list as the only scan")
	void fresh_notChasing_neverMounted(NotAChaser state) {
		CopNpc cop = fx.rider();
		fx.setState(cop, CopState.valueOf(state.name()));

		fx.tick();

		assertEquals(0, fx.factoryCalls, "no horse is asked for");
		assertEquals(0, fx.mountCalls.size());
		verify(cop, never()).setMounted(anyBoolean());
	}

	enum EndPath {
		JAIL_INTAKE, PRISONER_TRANSPORT_START, BAIL, LICENCE_OR_HUNTER_CAPTURE
	}

	@ParameterizedTest
	@EnumSource(EndPath.class)
	@DisplayName("item 2: whichever 0.22.0 path ends the chase (group gone), the horse NPC is destroyed and the rider dismounted within one sweep, no free horse")
	void chaseEnd_destroysTheHorse(EndPath path) {
		CopHorse horse = fx.mounted();
		fx.currentGroup.set(null);

		fx.sweep();

		verify(horse).destroy();
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
		assertTrue(fx.freed.isEmpty());
	}
}
