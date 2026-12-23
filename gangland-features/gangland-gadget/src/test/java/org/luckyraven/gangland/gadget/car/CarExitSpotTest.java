package org.luckyraven.gangland.gadget.car;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.24.0 R3: nobody is put out into lava or fire. The car stands at 0.5/64/0.5 on flat ground and heads for yaw 0. */
@DisplayName("CarExitSpot - beside the car, but not into lava, fire or deep water")
class CarExitSpotTest {

	private final World                 world  = mock(World.class);
	private final Map<String, Material> blocks = new HashMap<>();
	private final Location              car    = new Location(world, 0.5, 64, 0.5);

	@BeforeEach
	void setUp() {
		when(world.getBlockAt(any(Location.class))).thenAnswer(invocation -> {
			Location at    = invocation.getArgument(0);
			Material type  = blocks.getOrDefault(at.getBlockX() + "/" + at.getBlockY(),
			                                     at.getY() < 64 ? Material.STONE : Material.AIR);
			Block    block = mock(Block.class);
			when(block.getType()).thenReturn(type);
			when(block.isPassable()).thenReturn(type != Material.STONE);
			when(block.isLiquid()).thenReturn(type == Material.LAVA || type == Material.WATER);
			return block;
		});
	}

	@Test
	@DisplayName("whichever way the car stands, he is out of its click boxes: they lie along the body and never turn")
	void outOfTheClickBoxes() {
		double half = 2.64 / 2; // the widest body in models.yml
		for (int yaw = 0; yaw < 360; yaw++) {
			Location spot = CarExitSpot.beside(car, yaw);
			for (double along = -3; along <= 3; along += 0.1) {
				double x = 0.5 - Math.sin(Math.toRadians(yaw)) * along;
				double z = 0.5 + Math.cos(Math.toRadians(yaw)) * along;
				assertTrue(Math.max(Math.abs(spot.getX() - x), Math.abs(spot.getZ() - z)) > half,
				           "yaw " + yaw + ", box " + along);
			}
		}
	}

	@Test
	@DisplayName("nothing in the way: the driver's side")
	void clear_left() {
		assertEquals(2.4, CarExitSpot.beside(car, 0).getX(), 1e-9);
	}

	@ParameterizedTest
	@EnumSource(value = Material.class, names = {"LAVA", "FIRE", "SOUL_FIRE"})
	@DisplayName("it burns at his feet or his head: the other side")
	void burning_otherSide(Material hot) {
		blocks.put("2/64", hot);
		assertEquals(-1.4, CarExitSpot.beside(car, 0).getX(), 1e-9, "feet");

		blocks.clear();
		blocks.put("2/65", hot);
		assertEquals(-1.4, CarExitSpot.beside(car, 0).getX(), 1e-9, "head");
	}

	@Test
	@DisplayName("lava on both sides: over the car")
	void lavaOnBothSides_above() {
		blocks.put("2/64", Material.LAVA);
		blocks.put("-2/64", Material.LAVA);
		assertEquals(car, CarExitSpot.beside(car, 0));
	}

	@Test
	@DisplayName("above the car only walls count: fire under a low ceiling does not put him into the room above")
	void fireUnderLowCeiling_staysInTheRoom() {
		blocks.put("0/64", Material.FIRE);
		blocks.put("0/66", Material.STONE);
		assertEquals(car, CarExitSpot.above(car));
	}

	@Test
	@DisplayName("water over his head is not taken, a puddle at his feet is")
	void water() {
		blocks.put("2/64", Material.WATER);
		assertEquals(2.4, CarExitSpot.beside(car, 0).getX(), 1e-9, "one block deep");

		blocks.put("2/65", Material.WATER);
		assertEquals(-1.4, CarExitSpot.beside(car, 0).getX(), 1e-9, "two blocks deep");
	}
}
