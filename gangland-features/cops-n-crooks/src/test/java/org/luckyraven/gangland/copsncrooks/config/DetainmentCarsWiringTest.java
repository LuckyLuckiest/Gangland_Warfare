package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.vehicle.CarFacts;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.permission.PermissionManager;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.24.0 F3: the detainment bean finds the gadget module's cars, registered after it, and the line of the message file. */
@DisplayName("CopsNCrooksModuleConfig - the detainment service reaches the gadget cars")
class DetainmentCarsWiringTest {

	@Test
	void putsOutThroughTheContainer() {
		DependencyContainer container = new DependencyContainer();
		DetainmentRegistry  registry  = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		DetainmentService   service   = new CopsNCrooksModuleConfig(mock(JavaPlugin.class), container)
				.detainmentService(registry, mock(JailService.class), mock(DetainmentMessageContract.class),
				                   mock(PermissionManager.class), mock(TextPrompts.class));

		NpcCars        cars     = mock(NpcCars.class);
		WantedMessages messages = mock(WantedMessages.class);
		container.registerInstance(NpcCars.class, cars);
		container.registerInstance(WantedMessages.class, messages);
		when(messages.format(WantedMessages.Key.TAKEN_OUT_OF_CAR, Map.of())).thenReturn("out");

		Entity car    = mock(Entity.class);
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.getLocation()).thenReturn(new Location(null, 0, 64, 0));
		Entity[] seat = {car};
		when(player.getVehicle()).thenAnswer(invocation -> seat[0]);
		when(cars.factsOf(car)).thenReturn(Optional.of(new CarFacts("sedan", "Sedan", "white")));
		when(cars.putOut(player)).thenAnswer(invocation -> {
			seat[0] = null;
			return true;
		});

		CuffLockRegistry locks = new CuffLockRegistry();
		UUID             cop   = UUID.randomUUID();
		container.registerInstance(CuffLockRegistry.class, locks);
		assertFalse(service.isBeingCuffed(player));
		locks.tryAcquire(player.getUniqueId(), cop);
		assertTrue(service.isBeingCuffed(player), "P1: a cop holds the cuff lock on him");
		locks.release(player.getUniqueId(), cop);
		assertFalse(service.isBeingCuffed(player));

		assertEquals(Optional.of("sedan"), service.carType(car));
		assertTrue(service.takeOutOfVehicle(player, "cuffing"));
		verify(player).sendMessage("out");
	}
}
