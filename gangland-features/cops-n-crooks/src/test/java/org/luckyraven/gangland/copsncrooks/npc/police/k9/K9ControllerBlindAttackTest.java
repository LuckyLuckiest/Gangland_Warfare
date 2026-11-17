package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T-1061: a dog sent to ATTACK without its own sight must still move (squad last-known, else the target). */
class K9ControllerBlindAttackTest {

	private K9Fixture fx;

	@BeforeEach
	void setUp() {
		fx = new K9Fixture();
	}

	@Test
	@DisplayName("T-1061 attack tick, dog cannot see the target, squad has a last-known: navigateTo(lastKnown), no pursue")
	void blindDog_navigatesToSquadLastKnown() {
		fx.sendAttack();
		K9Dog dog = fx.dog();
		when(dog.canSee(any(LivingEntity.class), anyDouble())).thenReturn(false);
		Location lastKnown = new Location(fx.world, 17, 64, 3);
		when(fx.squad.lastKnownLocation()).thenReturn(lastKnown);
		clearInvocations(dog);

		fx.tick();

		verify(dog).navigateTo(lastKnown);
		verify(dog, never()).pursue(any(), any(), anyDouble());
	}

	@Test
	@DisplayName("T-1061 attack tick, dog cannot see the target, no last-known: navigateTo(the target's location)")
	void blindDog_noLastKnown_navigatesToTarget() {
		fx.sendAttack();
		K9Dog dog = fx.dog();
		when(dog.canSee(any(LivingEntity.class), anyDouble())).thenReturn(false);
		when(fx.squad.lastKnownLocation()).thenReturn(null);
		clearInvocations(dog);

		fx.tick();

		verify(dog).navigateTo(any(Location.class));
		verify(dog, never()).pursue(any(), any(), anyDouble());
	}

	@Test
	@DisplayName("T-1061 attack tick, dog sees the target: pursue(target, null, Attack_Range) as before")
	void sightedDog_pursues() {
		fx.sendAttack();
		K9Dog dog = fx.dog();
		when(dog.canSee(any(LivingEntity.class), anyDouble())).thenReturn(true);
		clearInvocations(dog);

		fx.tick();

		verify(dog).pursue(eq(fx.target), isNull(), eq(24.0));
		verify(dog, never()).navigateTo(any(Location.class));
	}
}
