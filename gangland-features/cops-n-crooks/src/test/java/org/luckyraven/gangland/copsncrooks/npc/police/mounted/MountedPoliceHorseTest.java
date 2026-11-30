package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** Pre-gate T-1054: {@link MountedUnits#isPoliceHorse} names the bodies of the horses the unit owns, ridden or waiting. */
@DisplayName("MountedUnits - isPoliceHorse")
class MountedPoliceHorseTest {

	private final MountedFixture fx = new MountedFixture();

	@Test
	@DisplayName("a ridden police horse is a police horse")
	void ridden() {
		CopHorse     horse = fx.mounted();
		LivingEntity body  = fx.horseBody.get(horse);
		assertTrue(fx.units.isPoliceHorse(body));
	}

	@Test
	@DisplayName("a waiting police horse is a police horse")
	void waiting() {
		CopHorse     horse = fx.mounted();
		LivingEntity body  = fx.horseBody.get(horse);
		fx.setState(fx.rider(), CopState.CUFFING);
		fx.tick();
		assertTrue(fx.units.isPoliceHorse(body));
	}

	@Test
	@DisplayName("a freed vanilla horse and an unrelated entity are not police horses")
	void freedAndUnrelated() {
		Horse freed = fx.knockOffByDeath();
		assertFalse(fx.units.isPoliceHorse(freed));
		assertFalse(fx.units.isPoliceHorse(mock(Horse.class)));
	}

	@Test
	@DisplayName("a horse whose mount ended is no longer a police horse")
	void ended() {
		CopHorse     horse = fx.mounted();
		LivingEntity body  = fx.horseBody.get(horse);
		fx.units.endAll();
		assertFalse(fx.units.isPoliceHorse(body));
	}
}
