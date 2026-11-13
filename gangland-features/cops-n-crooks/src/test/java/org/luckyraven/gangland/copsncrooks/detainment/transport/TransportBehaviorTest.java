package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/** 0.22.0 lane transport: the TRANSPORTING state acts on nothing; the service walks the cops. */
@DisplayName("TransportBehavior - inert by design")
class TransportBehaviorTest {

	private final TransportBehavior behavior = new TransportBehavior();
	private final CopNpc            cop      = mock(CopNpc.class);

	@Test
	@DisplayName("tick, enter and exit do not touch the cop (no cuffing, no guarding, no walking home)")
	void inert() {
		assertDoesNotThrow(() -> behavior.onEnter(cop));
		assertDoesNotThrow(() -> behavior.tick(cop));
		assertDoesNotThrow(() -> behavior.onExit(cop));

		verifyNoInteractions(cop);
	}
}
