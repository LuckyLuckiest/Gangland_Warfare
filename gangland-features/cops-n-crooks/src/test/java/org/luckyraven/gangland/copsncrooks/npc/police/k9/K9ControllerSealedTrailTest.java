package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.bukkit.Location;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.bukkit.entity.LivingEntity;
import org.mockito.InOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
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
	@DisplayName("T-1077 track, dog does not move for 3 AI ticks while its goal is far: dog.stopNavigation() is called (route reset), then navigateTo is re-issued")
	void stillDogInTrack_navigationResetThenReissued() {
		fx.sendTrack();
		K9Dog dog = fx.dog();
		fx.moveTarget(80);
		fx.tick();
		clearInvocations(dog);

		fx.tick();
		fx.tick();
		fx.tick();

		InOrder order = inOrder(dog);
		order.verify(dog).stopNavigation();
		order.verify(dog, atLeastOnce()).navigateTo(any(Location.class));
	}

	@Test
	@DisplayName("T-1077 track, dog keeps moving: stopNavigation is never called")
	void movingDogInTrack_noReset() {
		fx.sendTrack();
		K9Dog dog = fx.dog();
		fx.moveTarget(80);
		fx.tick();
		clearInvocations(dog);

		for (int i = 1; i <= 4; i++) {
			fx.moveDog(i);
			fx.tick();
		}

		verify(dog, never()).stopNavigation();
	}

	@Test
	@DisplayName("T-1077 heel, dog at the handler (goal reached, standing still): stopNavigation is never called")
	void idleHeelDog_noReset() {
		fx.spawnPair();
		K9Dog dog = fx.dog();
		clearInvocations(dog);

		for (int i = 0; i < 5; i++) {
			fx.tick();
		}

		verify(dog, never()).stopNavigation();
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

	private void ticks(int n) {
		for (int i = 0; i < n; i++) {
			fx.tick();
		}
	}

	@Test
	@DisplayName("T-1077 heel, dog frozen far from its handler, nobody watching: the 2nd unstick teleports it to the handler")
	void frozenHeelDog_unwatched_teleportsToHandler() {
		fx.spawnPair();
		LivingEntity body = fx.dogBody();
		fx.moveDog(20);

		ticks(6);

		verify(body, atLeastOnce()).teleport(argThat((Location l) -> l.getX() == 0.0));
	}

	@Test
	@DisplayName("T-1077 return, dog frozen far from its handler, nobody watching: the 2nd unstick teleports it to the handler")
	void frozenReturnDog_unwatched_teleportsToHandler() {
		fx.returning();
		LivingEntity body = fx.dogBody();

		ticks(6);

		verify(body, atLeastOnce()).teleport(argThat((Location l) -> l.getX() == 0.0));
	}

	@Test
	@DisplayName("T-1077 heel, dog frozen but a player watches the dog: no teleport")
	void frozenHeelDog_dogWatched_noTeleport() {
		fx.spawnPair();
		LivingEntity body = fx.dogBody();
		fx.moveDog(20);
		fx.watchedX.add(20.0);

		ticks(6);

		verify(body, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("T-1077 heel, dog frozen but a player watches the handler: no teleport")
	void frozenHeelDog_handlerWatched_noTeleport() {
		fx.spawnPair();
		LivingEntity body = fx.dogBody();
		fx.moveDog(20);
		fx.watchedX.add(0.0);

		ticks(6);

		verify(body, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("T-1077 track, dog frozen on a far goal: the 2nd unstick recalls it (RETURN), no teleport from TRACK itself")
	void frozenTrackDog_recalled() {
		K9Unit unit = fx.sendTrack();
		LivingEntity body = fx.dogBody();
		fx.moveTarget(80);
		fx.moveDog(20);

		ticks(6);

		assertEquals(K9Unit.State.RETURN, unit.state());
		verify(body, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("T-1077 track, dog keeps moving: never recalled by the unstick")
	void movingTrackDog_notRecalled() {
		K9Unit unit = fx.sendTrack();
		fx.moveTarget(80);

		for (int i = 1; i <= 8; i++) {
			fx.moveDog(i);
			fx.tick();
		}

		assertEquals(K9Unit.State.TRACK, unit.state());
	}
}
