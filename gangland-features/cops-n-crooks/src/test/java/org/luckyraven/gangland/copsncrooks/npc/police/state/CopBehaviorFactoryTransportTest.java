package org.luckyraven.gangland.copsncrooks.npc.police.state;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportBehavior;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.behavior.*;
import org.luckyraven.gangland.npc.RetreatSettings;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.22.0 lane transport: {@code CopState.TRANSPORTING}, appended last, has its behaviour; every older mapping holds. */
@DisplayName("CopBehaviorFactory - the TRANSPORTING state (0.22.0)")
class CopBehaviorFactoryTransportTest {

	private BukkitStatics     bukkit;
	private CopConfigProvider provider;

	@BeforeEach
	void setUp() {
		bukkit   = BukkitStatics.install();
		provider = mock(CopConfigProvider.class);
		when(provider.getAiTickRate()).thenReturn(10);
		when(provider.getCuffCooldownTicks()).thenReturn(40);
		when(provider.getAlertRange()).thenReturn(40.0);
		when(provider.getRetreatSettings()).thenReturn(RetreatSettings.DEFAULT);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private Map<CopState, CopBehavior> behaviors() {
		return new CopBehaviorFactory(provider, () -> mock(CopSpawnManager.class), mock(DetainmentService.class),
		                              new CuffLockRegistry(), id -> false).createBehaviors();
	}

	private static CopState transporting() {
		for (CopState state : CopState.values()) {
			if (state.name().equals("TRANSPORTING")) {
				return state;
			}
		}
		throw new AssertionError("CopState.TRANSPORTING is missing");
	}

	@Test
	@DisplayName("TRANSPORTING is appended after OVERWATCH, so no stored ordinal of an older state shifts")
	void appendedAfterOverwatch() {
		List<CopState> all = List.of(CopState.values());

		assertTrue(all.indexOf(transporting()) > all.indexOf(CopState.OVERWATCH));
		assertEquals(List.of(CopState.IDLE, CopState.PURSUING, CopState.CUFFING, CopState.GUARDING, CopState.COMBAT,
		                     CopState.RETURNING, CopState.POSTED, CopState.PATROL, CopState.WARNING,
		                     CopState.OVERWATCH), all.subList(0, 10));
	}

	@Test
	@DisplayName("the factory returns the transport behaviour for TRANSPORTING")
	void transportingStateRegistered() {
		assertInstanceOf(TransportBehavior.class, behaviors().get(transporting()));
	}

	@Test
	@DisplayName("every pre-0.22.0 state keeps its behaviour class")
	void olderMappingsUnchanged() {
		Map<CopState, CopBehavior> behaviors = behaviors();

		assertInstanceOf(IdleBehavior.class, behaviors.get(CopState.IDLE));
		assertInstanceOf(PursuingBehavior.class, behaviors.get(CopState.PURSUING));
		assertInstanceOf(CuffingBehavior.class, behaviors.get(CopState.CUFFING));
		assertInstanceOf(GuardingBehavior.class, behaviors.get(CopState.GUARDING));
		assertInstanceOf(CombatBehavior.class, behaviors.get(CopState.COMBAT));
		assertInstanceOf(ReturningBehavior.class, behaviors.get(CopState.RETURNING));
		assertInstanceOf(PostedBehavior.class, behaviors.get(CopState.POSTED));
		assertInstanceOf(PatrolBehavior.class, behaviors.get(CopState.PATROL));
		assertInstanceOf(WarningBehavior.class, behaviors.get(CopState.WARNING));
		assertInstanceOf(OverwatchBehavior.class, behaviors.get(CopState.OVERWATCH));
	}
}
