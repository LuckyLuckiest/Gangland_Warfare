package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponRayTargetHitEvent;
import org.luckyraven.bartizan.api.raytrace.RayTarget;
import org.luckyraven.bartizan.api.raytrace.RaytraceRequest;
import org.luckyraven.bartizan.api.weapon.Weapon;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperRayTargets.ChopperTarget;
import org.luckyraven.keystone.npc.NpcSupport;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ChopperRayTargets}: Bartizan's bullet steps find the chopper; each hit goes to the controller, which counts
 * it once per shooter and body per tick.
 */
@DisplayName("ChopperRayTargets")
class ChopperRayTargetsTest {

	private final ChopperController controller = mock(ChopperController.class);
	private final ChopperRayTargets targets    = new ChopperRayTargets(controller);
	private final UUID              bodyId     = UUID.randomUUID();
	private final World             world      = mock(World.class);
	private final Location          origin     = new Location(world, 0, 70, 0);
	private final Vector            direction  = new Vector(1, 0, 0);

	private MockedStatic<NpcSupport> npcSupport;

	@BeforeEach
	void setUp() {
		npcSupport = Mockito.mockStatic(NpcSupport.class);
		npcSupport.when(() -> NpcSupport.isNpc(any(Entity.class))).thenReturn(false);
	}

	@AfterEach
	void tearDown() {
		npcSupport.close();
	}

	private Player player() {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.getWorld()).thenReturn(world);
		return player;
	}

	private static RaytraceRequest request(LivingEntity shooter, WeaponType type) {
		Weapon weapon = mock(Weapon.class);
		when(weapon.getCategory()).thenReturn(type);
		RaytraceRequest request = mock(RaytraceRequest.class);
		when(request.getShooter()).thenReturn(shooter);
		when(request.getWeapon()).thenReturn(weapon);
		return request;
	}

	private WeaponRayTargetHitEvent hit(Player shooter, Object handle) {
		return new WeaponRayTargetHitEvent(mock(Weapon.class), shooter, new RayTarget(handle, 5.0), origin, 3.0);
	}

	@Test
	@DisplayName("trace_nearestBody: a gun fired by a player gets the controller's nearest body and its distance")
	void trace_nearestBody() {
		when(controller.rayHit(origin, direction, 96.0))
				.thenReturn(Optional.of(new ChopperController.ChopperHit(bodyId, 7.0)));

		RayTarget target = targets.trace(request(player(), WeaponType.GUN), origin, direction, 96.0);

		assertEquals(7.0, target.distance());
		assertEquals(new ChopperTarget(bodyId), target.handle());
	}

	@Test
	@DisplayName("trace_nearestBody: no body on the ray is no target")
	void trace_noBody() {
		when(controller.rayHit(origin, direction, 96.0)).thenReturn(Optional.empty());

		assertNull(targets.trace(request(player(), WeaponType.GUN), origin, direction, 96.0));
	}

	@Test
	@DisplayName("trace_ignoresNonGunsAndNpcs: only a player's gun asks the controller")
	void trace_ignoresNonGunsAndNpcs() {
		Player npc = player();
		npcSupport.when(() -> NpcSupport.isNpc(npc)).thenReturn(true);

		assertNull(targets.trace(request(player(), WeaponType.MELEE), origin, direction, 96.0));
		assertNull(targets.trace(request(npc, WeaponType.GUN), origin, direction, 96.0));
		assertNull(targets.trace(request(mock(LivingEntity.class), WeaponType.GUN), origin, direction, 96.0));
		verify(controller, never()).rayHit(any(), any(), Mockito.anyDouble());
	}

	@Test
	@DisplayName("every hit is forwarded with the event's damage: three pellets of one shooter are three hits")
	void hit_forwardedToTheControllerDedupe() {
		Player a = player();
		Player b = player();

		for (int i = 0; i < 3; i++) {
			targets.onTargetHit(hit(a, new ChopperTarget(bodyId)));
		}
		targets.onTargetHit(hit(b, new ChopperTarget(bodyId)));

		verify(controller, times(3)).onHit(a, bodyId, 3.0);
		verify(controller).onHit(b, bodyId, 3.0);
	}

	@Test
	@DisplayName("hit_foreignHandle_ignored: another plugin's target handle is not ours")
	void hit_foreignHandle_ignored() {
		targets.onTargetHit(hit(player(), "somebody else's handle"));

		verify(controller, never()).onHit(any(), any(), Mockito.anyDouble());
		assertInstanceOf(ChopperRayTargets.class, targets);
	}
}
