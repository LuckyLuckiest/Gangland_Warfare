package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 0.23.1 police cars (C-81): {@code MountedUnits.holds(cop)} is the read-only question "is this cop one of the mounted
 * unit's riders, seated or with his horse waiting?" that the police-car unit asks through its {@code horseOf} seam.
 */
@DisplayName("MountedUnits.holds")
class MountedUnitsHoldsTest {

	@Test
	@DisplayName("holds_seatedRider: true for a rider on his horse")
	void holds_seatedRider() {
		MountedFixture fx = new MountedFixture();
		fx.mounted();
		assertTrue(fx.units.holds(fx.rider()));
	}

	@Test
	@DisplayName("holds_waitingHorse: true for a rider who got off and whose horse waits")
	void holds_waitingHorse() {
		MountedFixture fx = new MountedFixture();
		fx.mounted();
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertFalse(fx.rider().isMounted(), "he is off the horse");
		assertTrue(fx.units.holds(fx.rider()));
	}

	@Test
	@DisplayName("holds_falseAfterEnd: false once the unit ended (endAll)")
	void holds_falseAfterEnd() {
		MountedFixture fx = new MountedFixture();
		fx.mounted();
		fx.units.endAll();
		assertFalse(fx.units.holds(fx.rider()));
	}

	@Test
	@DisplayName("holds_falseNeverMounted: false for a cop the unit never held")
	void holds_falseNeverMounted() {
		MountedFixture fx = new MountedFixture();
		fx.mounted();
		assertFalse(fx.units.holds(mock(CopNpc.class)));
	}
}
