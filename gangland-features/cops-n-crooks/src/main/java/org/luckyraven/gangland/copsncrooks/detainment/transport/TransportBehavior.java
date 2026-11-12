package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopBehavior;

/**
 * The behaviour of {@code CopState.TRANSPORTING} (0.22.0 lane transport). Inert on purpose: {@link TransportService}
 * walks the driver and the escorts from its own tick, this state only keeps every other behaviour (GUARDING would hold
 * them beside the prisoner) from acting.
 *
 * @since 0.22.0
 */
public class TransportBehavior implements CopBehavior {

	@Override
	public void tick(CopNpc cop) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onEnter(CopNpc cop) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onExit(CopNpc cop) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
