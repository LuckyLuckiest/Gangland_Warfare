package org.luckyraven.gangland.gadget.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.npc.GadgetNpcCars;
import org.luckyraven.gangland.vehicle.NpcCars;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;

/**
 * Lane npc-cars-seam (P-CAR-12): the gadget configuration offers its car as one {@link NpcCars} bean.
 */
class GadgetNpcCarsBeanTest {

	@Test
	@DisplayName("npcCars(carService) is a GadgetNpcCars (an NpcCars)")
	void bean_isGadgetNpcCars() {
		NpcCars bean = new GadgetModuleConfig(mock(JavaPlugin.class)).npcCars(mock(CarService.class));

		assertInstanceOf(GadgetNpcCars.class, bean);
	}
}
