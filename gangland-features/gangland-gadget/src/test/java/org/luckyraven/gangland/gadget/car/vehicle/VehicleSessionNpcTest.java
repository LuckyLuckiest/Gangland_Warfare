package org.luckyraven.gangland.gadget.car.vehicle;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.ExhaustSide;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-CAR-10 / P-CAR-11 session half (lane gadget-npc-drive, brief R1): a car an NPC drives is a {@link VehicleSession}
 * whose driver is null and whose body is the seated NPC. It has no boss bar viewer and no action bar, the registry keys
 * (driverUUID) come from the body, and a player session keeps every value it has in 0.23.0.
 */
@DisplayName("VehicleSession - NPC driven session")
class VehicleSessionNpcTest {

	private static final UUID PLACER = UUID.randomUUID();

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> bar;
	private BossBar                        bossBar;
	private VehicleEntity                  entity;
	private LivingEntity                   body;
	private UUID                           bodyUuid;

	@BeforeEach
	void setUp() {
		bukkit  = BukkitStatics.install();
		bossBar = mock(BossBar.class);
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(bossBar);
		bar = mockStatic(ActionBarManager.class);

		entity   = mock(VehicleEntity.class);
		bodyUuid = UUID.randomUUID();
		body     = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(bodyUuid);
		when(body.isValid()).thenReturn(true);
		when(body.isDead()).thenReturn(false);
	}

	@AfterEach
	void tearDown() {
		bar.close();
		bukkit.close();
	}

	private static Car car() {
		return Car.builder()
		          .carId("sports_car")
		          .displayName("Sports Car")
		          .itemMaterial(Material.MINECART)
		          .lore(List.of())
		          .maxSpeed(0.8)
		          .maxHealth(100.0)
		          .fuelEnabled(true)
		          .maxDurability(500)
		          .build();
	}

	private VehicleSession npc() {
		return VehicleSession.npcDriven(entity, car(), body, PLACER, 400, 60, 100, ExhaustSide.LEFT);
	}

	private VehicleSession player(Player driver) {
		return new VehicleSession(entity, car(), driver, PLACER, 400, 60, 100, ExhaustSide.LEFT);
	}

	private static Player playerMock() {
		Player driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(UUID.randomUUID());
		when(driver.isOnline()).thenReturn(true);
		return driver;
	}

	@Test
	@DisplayName("npcDriven_marksSession: driver null, NPC flag, body and registry key from the NPC, values carried over")
	void npcDriven_marksSession() {
		VehicleSession session = npc();

		assertNull(session.getDriver());
		assertTrue(session.isNpcDriven());
		assertSame(body, session.getBody());
		assertEquals(bodyUuid, session.getDriverUUID());
		assertEquals(PLACER, session.getPlacerUUID());
		assertEquals(400, session.getCurrentDurability());
		assertEquals(60, session.getCurrentFuel());
		assertEquals(100, session.getMaxFuel());
		assertEquals(ExhaustSide.LEFT, session.getExhaustSide());
		assertSame(entity, session.getEntity());
	}

	@Test
	@DisplayName("npcDriven_noBossBarViewer: the boss bar exists but nobody is ever added to it")
	void npcDriven_noBossBarViewer() {
		npc();

		verify(bossBar, never()).addPlayer(any(Player.class));
	}

	@Test
	@DisplayName("npcDriven_noActionBar: updateDisplays refreshes the boss bar and sends no action bar to anyone")
	void npcDriven_noActionBar() {
		VehicleSession session = npc();

		session.updateDisplays("fuel");

		verify(bossBar, times(2)).setProgress(0.8);
		bar.verifyNoInteractions();
	}

	@Test
	@DisplayName("npcDriven_removeDisplays: unchanged, the bar is cleared for all viewers")
	void npcDriven_removeDisplays() {
		npc().removeDisplays();

		verify(bossBar).removeAll();
	}

	@Test
	@DisplayName("driverPresent_followsBody: valid and alive -> present; invalid or dead -> gone")
	void driverPresent_followsBody() {
		VehicleSession session = npc();
		assertTrue(session.isDriverPresent());

		when(body.isValid()).thenReturn(false);
		assertFalse(session.isDriverPresent(), "isValid false (chunk unloaded or removed)");

		when(body.isValid()).thenReturn(true);
		when(body.isDead()).thenReturn(true);
		assertFalse(session.isDriverPresent(), "isDead true (the Citizens death tick)");
	}

	@Test
	@DisplayName("steerPath_copiedAndGoal: the list is copied, the goal is its first point, empty -> null")
	void steerPath_copiedAndGoal() {
		VehicleSession session = npc();
		World          world   = mock(World.class);
		Location       first   = new Location(world, 0, 64, 10);
		Location       second  = new Location(world, 0, 64, 20);

		assertNull(session.steerGoal(), "no path yet");

		List<Location> path = new ArrayList<>(List.of(first, second));
		session.setSteerPath(path);
		path.clear();
		path.add(new Location(world, 99, 64, 99));

		assertSame(first, session.steerGoal(), "a later change of the caller's list has no effect");

		session.setSteerPath(List.of());
		assertNull(session.steerGoal());
	}

	@Test
	@DisplayName("playerSession_unchanged: the public constructor keeps driver, body == driver, no path, presence = online")
	void playerSession_unchanged() {
		Player         driver  = playerMock();
		VehicleSession session = player(driver);

		assertFalse(session.isNpcDriven());
		assertSame(driver, session.getDriver());
		assertSame(driver, session.getBody());
		assertEquals(driver.getUniqueId(), session.getDriverUUID());
		assertNull(session.steerGoal());
		assertTrue(session.isDriverPresent());

		when(driver.isOnline()).thenReturn(false);
		assertFalse(session.isDriverPresent());
	}

	@Test
	@DisplayName("playerSession_stillGetsBossBarAndActionBar: the player path is what it was in 0.23.0")
	void playerSession_stillGetsBossBarAndActionBar() {
		Player         driver  = playerMock();
		VehicleSession session = player(driver);

		verify(bossBar).addPlayer(driver);

		session.updateDisplays("fuel");

		bar.verify(() -> ActionBarManager.sendBackground(eq(driver), eq("fuel"), eq(10)));
	}
}
