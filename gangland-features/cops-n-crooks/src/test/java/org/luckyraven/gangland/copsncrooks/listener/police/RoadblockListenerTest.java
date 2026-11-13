package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockSettings;
import org.luckyraven.gangland.core.events.wanted.WantedEndEvent;
import org.luckyraven.gangland.core.wanted.Wanted;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane roadblocks, P-ROAD-1 / P-ROAD-4: the thin listener. A car move first asks the service whether it crossed
 * a strip (firing CarSpikedEvent with the strip's multiplier and cost) and then whether a new roadblock goes down;
 * Enabled false ignores the move; the chase end sends the staff home.
 */
@DisplayName("RoadblockListener - car moves and chase end")
class RoadblockListenerTest {

	private static final RoadblockSettings SETTINGS = new RoadblockSettings(true, 3, 6.0, 40, 160, 8, 5, "SPRUCE_FENCE", 60, 2, 45,
	                                                                        java.util.List.of(),
	                                                                        new RoadblockSettings.Spike(4, 30, 160, 8, 5,
	                                                                                                    "TRIPWIRE", 0.3,
	                                                                                                    70, 60));

	private BukkitStatics            bukkit;
	private RoadblockService         service;
	private RoadblockSettings.Loader loader;
	private RoadblockListener        listener;
	private World                    world;
	private Player                   driver;
	private Entity                   car;

	@BeforeEach
	void setUp() {
		bukkit   = BukkitStatics.install();
		service  = mock(RoadblockService.class);
		loader   = mock(RoadblockSettings.Loader.class);
		world    = mock(World.class);
		driver   = mock(Player.class);
		car      = mock(Entity.class);
		when(loader.get()).thenReturn(SETTINGS);
		when(driver.getUniqueId()).thenReturn(UUID.randomUUID());
		listener = new RoadblockListener(service, loader);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private Location at(double x) {
		return new Location(world, x, 65.0, 0.5);
	}

	private CarMoveEvent move() {
		return new CarMoveEvent(driver, car, at(99.5), at(100.5), 8.0);
	}

	@Test
	@DisplayName("a car move asks the service to decide with the event's driver, from, to and speed")
	void carMove_decides() {
		listener.onCarMove(move());

		verify(service).decide(driver, at(99.5), at(100.5), 8.0);
	}

	@Test
	@DisplayName("Enabled false: the listener ignores the move entirely (the service is never touched)")
	void disabledNothing() {
		listener.onCarMove(move());
		verify(service).decide(any(), any(), any(), anyDouble());

		RoadblockSettings off = new RoadblockSettings(false, 3, 6.0, 40, 160, 8, 5, "SPRUCE_FENCE", 60, 2, 45,
		                                              SETTINGS.roadMaterials(), SETTINGS.spike());
		RoadblockService quiet = mock(RoadblockService.class);
		when(loader.get()).thenReturn(off);

		new RoadblockListener(quiet, loader).onCarMove(move());

		verifyNoInteractions(quiet);
	}

	@Test
	@DisplayName("no strip crossed: no CarSpikedEvent is fired")
	void noCrossing_noEvent() {
		when(service.spikeHit(any(), any(), any())).thenReturn(false);

		listener.onCarMove(move());

		verify(bukkit.pluginManager(), never()).callEvent(any(CarSpikedEvent.class));
	}

	@Test
	@DisplayName("a strip crossed fires one CarSpikedEvent: the driver, the car, the move's end, multiplier 0.3, cost 70")
	void crossing_firesCarSpikedEvent() {
		when(service.spikeHit(car, at(99.5), at(100.5))).thenReturn(true);

		listener.onCarMove(move());

		ArgumentCaptor<CarSpikedEvent> captor = ArgumentCaptor.forClass(CarSpikedEvent.class);
		verify(bukkit.pluginManager()).callEvent(captor.capture());
		CarSpikedEvent event = captor.getValue();
		assertSame(driver, event.getDriver());
		assertSame(car, event.getVehicle());
		assertEquals(at(100.5), event.getAt());
		assertEquals(0.3, event.getSpeedMultiplier());
		assertEquals(70, event.getDurabilityCost());
	}

	@Test
	@DisplayName("the strip test runs before a new roadblock is decided, so a fresh strip is never hit by the move that laid it")
	void spikeChecked_beforeDecide() {
		listener.onCarMove(move());

		InOrder order = inOrder(service);
		order.verify(service).spikeHit(car, at(99.5), at(100.5));
		order.verify(service).decide(driver, at(99.5), at(100.5), 8.0);
	}

	@Test
	@DisplayName("the chase end (WantedEndEvent) ends the suspect's chase in the service")
	void wantedEnd_endsChase() {
		UUID   id     = UUID.randomUUID();
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);

		listener.onWantedEnd(new WantedEndEvent(player, mock(Wanted.class)));

		verify(service).endChase(id);
	}

	@Test
	@DisplayName("the handlers listen at MONITOR (PullOverListener pattern) and the class is a @ListenerHandler")
	void handlersAtMonitor() throws NoSuchMethodException {
		assertNotNull(RoadblockListener.class.getAnnotation(ListenerHandler.class));
		for (String name : new String[] {"onCarMove", "onWantedEnd"}) {
			Class<?> eventType = name.equals("onCarMove") ? CarMoveEvent.class : WantedEndEvent.class;
			EventHandler handler = RoadblockListener.class.getMethod(name, eventType).getAnnotation(EventHandler.class);
			assertEquals(EventPriority.MONITOR, handler.priority(), name);
		}
	}
}
