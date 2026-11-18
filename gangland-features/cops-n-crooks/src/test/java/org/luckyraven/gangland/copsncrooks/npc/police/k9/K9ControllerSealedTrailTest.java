package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

/** T-1065: a trail head inside a sealed room is unreachable; the dog must aim Bark_Radius-1 from the target instead. */
class K9ControllerSealedTrailTest {

	private K9Fixture fx;

	@BeforeEach
	void setUp() {
		fx = new K9Fixture();
	}

	@Test
	@DisplayName("T-1065/T-1072 track, trail head within Bark_Radius of the target, dog far: navigateTo a point Bark_Radius-2 (4) from the target on the dog's side")
	void trailHeadNearTarget_dogAimsJustOutsideBarkRadius() {
		fx.sendTrack();
		K9Dog dog = fx.dog();
		fx.moveTarget(36);
		clearInvocations(dog);

		fx.tick();

		verify(dog, atLeastOnce()).navigateTo(argThat((Location l) -> Math.abs(l.getX() - 32.0) < 1e-6));
	}

	@Test
	@DisplayName("T-1065 track, trail head far from the target: navigateTo the sample itself as before")
	void trailHeadFarFromTarget_followsSample() {
		fx.sendTrack();
		K9Dog dog = fx.dog();
		fx.moveTarget(80);
		clearInvocations(dog);

		fx.tick();

		verify(dog, atLeastOnce()).navigateTo(argThat((Location l) -> l.getX() == 31.0));
	}
}
