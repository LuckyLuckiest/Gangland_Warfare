package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 0.22.0 x 0.23.0 merged-tree gate (cnc23 pre-gate items 1, 2 and 6): a 0.22.0 TRANSPORTING escort or driver and
 * roadblock staff (POSTED) never become a dog handler, never inherit the dog on a handler hand-over, and the chase end
 * paths 0.22.0 adds close the pair within one sweep. The handler filter is a PURSUING/COMBAT allow-list.
 */
@DisplayName("K9Controller x 0.22.0 - escorts and roadblock staff are never handlers, every chase end closes the pair")
class K9ControllerMergeTest {

	private K9Fixture fx;

	@BeforeEach
	void setUp() {
		fx = new K9Fixture();
	}

	/** The 0.22.0 states a cop can stand in without being part of the chase. */
	enum NotAChaser {
		TRANSPORTING, POSTED, IDLE, GUARDING, RETURNING
	}

	enum EndPath {
		JAIL_INTAKE, PRISONER_TRANSPORT_START, BAIL, LICENCE_OR_HUNTER_CAPTURE
	}

	@ParameterizedTest
	@EnumSource(NotAChaser.class)
	@DisplayName("item 1/6: a group whose only cops are escorts or posted staff gets no dog, in the group or beside it")
	void spawn_neverPicksANonChaser(NotAChaser state) {
		fx.setState(fx.handler(), CopState.valueOf(state.name()));
		fx.cop(4, CopState.valueOf(state.name()));
		// beside the group: a fresh escort of another list, never visible to the group's cop scan
		fx.cop(8, CopState.TRANSPORTING, mock(CopGroup.class), new java.util.ArrayList<>());

		fx.tick();

		assertEquals(0, fx.factoryCalls.size(), "no wolf is asked for");
		assertNull(fx.controller.unitFor(fx.targetId));
		assertFalse(fx.controller.isActive(fx.targetId));
	}

	@Test
	@DisplayName("item 1/6: a PURSUING cop is chosen over a TRANSPORTING escort standing nearer in the same list")
	void spawn_skipsTheEscortForThePursuer() {
		CopNpc escort = fx.cop(-2, CopState.TRANSPORTING);
		fx.setState(fx.handler(), CopState.TRANSPORTING);
		CopNpc pursuer = fx.cop(6, CopState.PURSUING);

		fx.tick();

		K9Unit unit = fx.controller.unitFor(fx.targetId);
		assertNotNull(unit);
		assertSame(pursuer, unit.handler());
		assertFalse(unit.handler() == escort);
	}

	@ParameterizedTest
	@EnumSource(value = NotAChaser.class, names = {"TRANSPORTING", "POSTED"})
	@DisplayName("item 1/6: when the handler leaves, the dog is never handed to an escort or posted cop: the pair closes")
	void handover_neverToANonChaser(NotAChaser state) {
		fx.spawnPair();
		K9Dog dog = fx.dog();
		CopNpc other = fx.cop(3, CopState.valueOf(state.name()));
		fx.setState(fx.handler(), CopState.RETURNING);

		fx.tick();

		assertNull(fx.controller.unitFor(fx.targetId), "nobody eligible is left: the pair closes");
		verify(dog).destroy(any());
		assertFalse(fx.controller.isHandler(other));
	}

	@ParameterizedTest
	@EnumSource(EndPath.class)
	@DisplayName("item 2: whichever 0.22.0 path ends the chase (group gone), the pair is closed at the next second, an escort is not adopted")
	void chaseEnd_closesThePair(EndPath path) {
		fx.spawnPair();
		K9Dog dog = fx.dog();
		fx.cop(5, CopState.TRANSPORTING, mock(CopGroup.class), new java.util.ArrayList<>());
		fx.currentGroup.set(null);

		fx.controller.second();

		verify(dog).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
		assertFalse(fx.controller.isActive(fx.targetId));
	}

	@Test
	@DisplayName("item 2: the AI tick told 'no group' (the chase ended in the same tick) closes the pair at once")
	void chaseEnd_tickWithNoGroup() {
		fx.spawnPair();
		K9Dog dog = fx.dog();

		fx.controller.tick(fx.target, null);

		verify(dog).destroy(any());
		assertNull(fx.controller.unitFor(fx.targetId));
	}
}
