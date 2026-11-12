package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ChopperController#lit(Player, Location, double)} (0.23.0 P-CH-3, P-CH-4): the spotlight finds a player only
 * inside the beam radius (horizontal) with no solid block on the straight-up ray to the chopper's height; fluids never
 * block it and passable blocks (grass, torches) are ignored by the ray.
 */
@DisplayName("ChopperController.lit")
class ChopperBeamTest {

	private static final double EYE_Y = 65.62;

	private final World  world  = mock(World.class);
	private final Player player = mock(Player.class);
	private final Location eye  = new Location(world, 0.0, EYE_Y, 0.0);

	ChopperBeamTest() {
		when(player.getEyeLocation()).thenReturn(eye);
	}

	private Location chopperAt(double x, double y, double z) {
		return new Location(world, x, y, z);
	}

	@Test
	@DisplayName("a chopper straight overhead with a clear ray lights him; the ray goes straight up to the chopper's Y")
	void overhead_clearRay_isLit() {
		Location chopper = chopperAt(0.0, 90.0, 0.0);

		assertTrue(ChopperController.lit(player, chopper, 24.0));

		verify(world).rayTraceBlocks(eq(eye), eq(new Vector(0, 1, 0)), eq(90.0 - EYE_Y), eq(FluidCollisionMode.NEVER),
		                             eq(true));
	}

	@Test
	@DisplayName("exactly the beam radius flat is lit, a hair more is not")
	void radiusBoundary() {
		assertTrue(ChopperController.lit(player, chopperAt(24.0, 90.0, 0.0), 24.0));
		assertFalse(ChopperController.lit(player, chopperAt(24.1, 90.0, 0.0), 24.0));
		assertTrue(ChopperController.lit(player, chopperAt(0.0, 90.0, -24.0), 24.0));
		assertFalse(ChopperController.lit(player, chopperAt(17.0, 90.0, 17.0), 24.0));
	}

	@Test
	@DisplayName("the radius is horizontal: a chopper far above but within the radius is lit")
	void radiusIsHorizontal() {
		assertTrue(ChopperController.lit(player, chopperAt(20.0, 200.0, 0.0), 24.0));
	}

	@Test
	@DisplayName("a chopper at or below his eye is never lit, even with a clear ray (D-23-33)")
	void belowEye_isNotLit() {
		assertFalse(ChopperController.lit(player, chopperAt(0.0, 60.0, 0.0), 24.0));
		assertFalse(ChopperController.lit(player, chopperAt(0.0, EYE_Y, 0.0), 24.0));
		assertTrue(ChopperController.lit(player, chopperAt(0.0, EYE_Y + 0.5, 0.0), 24.0));
	}

	@Test
	@DisplayName("a block on the ray (roof, tunnel, leaves, glass) means not lit")
	void blockOnRay_isNotLit() {
		when(world.rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), eq(FluidCollisionMode.NEVER),
		                          anyBoolean())).thenReturn(mock(RayTraceResult.class));

		assertFalse(ChopperController.lit(player, chopperAt(0.0, 90.0, 0.0), 24.0));
	}

	@Test
	@DisplayName("water above does not block (FluidCollisionMode.NEVER, passable ignored): only a block hit does")
	void waterAbove_doesNotBlock() {
		when(world.rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), eq(FluidCollisionMode.ALWAYS),
		                          anyBoolean())).thenReturn(mock(RayTraceResult.class));

		assertTrue(ChopperController.lit(player, chopperAt(3.0, 90.0, 3.0), 24.0));
		verify(world).rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), eq(FluidCollisionMode.NEVER),
		                             eq(true));
	}

	@Test
	@DisplayName("another world is never lit")
	void otherWorld_isNotLit() {
		Location chopper = new Location(mock(World.class), 0.0, 90.0, 0.0);

		assertFalse(ChopperController.lit(player, chopper, 24.0));
	}

	@Test
	@DisplayName("a chopper with no world is not lit")
	void noWorld_isNotLit() {
		assertFalse(ChopperController.lit(player, new Location(null, 0.0, 90.0, 0.0), 24.0));
	}
}
