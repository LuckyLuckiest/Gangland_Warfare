package org.luckyraven.gangland.copsncrooks.hunter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.npc.entity.SpawnConfigProvider;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.22.0 P-HUNT-1: the locator's spawn config overrides only the three ring distances; the cops provider answers the rest. */
@DisplayName("HunterSpawnLocator.Config")
class HunterSpawnConfigTest {

	private final SpawnConfigProvider cops = mock(SpawnConfigProvider.class);

	@Test
	@DisplayName("the three distances come from hunters.yml, every other knob from the cops spawn provider")
	void distancesOverriddenRestDelegated() {
		when(cops.getMinSpawnDistance()).thenReturn(10.0);
		when(cops.getMaxSpawnDistance()).thenReturn(20.0);
		when(cops.getPhase1MinDistance()).thenReturn(15.0);
		when(cops.getSpawnRadiusShrinkStep()).thenReturn(2.5);
		when(cops.getVerticalSearchRange()).thenReturn(7);
		when(cops.getSpawnYOffset()).thenReturn(1);
		when(cops.getMaxSpawnYDiff()).thenReturn(6.0);
		when(cops.getSpawnerMaxYDiff()).thenReturn(8.0);
		when(cops.getMinOpenHorizontalSides()).thenReturn(3);
		when(cops.getSpawnerPreferenceRadius()).thenReturn(30.0);
		when(cops.getVisibilityCheckDistance()).thenReturn(96.0);
		when(cops.getSpawnPhase1Attempts()).thenReturn(11);
		when(cops.getSpawnPhase2Attempts()).thenReturn(12);

		HunterSpawnLocator.Config config = new HunterSpawnLocator.Config(() -> HunterSettingsTest.SHIPPED, () -> cops);

		assertEquals(60.0, config.getMinSpawnDistance());
		assertEquals(90.0, config.getMaxSpawnDistance());
		assertEquals(70.0, config.getPhase1MinDistance());
		assertEquals(2.5, config.getSpawnRadiusShrinkStep());
		assertEquals(7, config.getVerticalSearchRange());
		assertEquals(1, config.getSpawnYOffset());
		assertEquals(6.0, config.getMaxSpawnYDiff());
		assertEquals(8.0, config.getSpawnerMaxYDiff());
		assertEquals(3, config.getMinOpenHorizontalSides());
		assertEquals(30.0, config.getSpawnerPreferenceRadius());
		assertEquals(96.0, config.getVisibilityCheckDistance());
		assertEquals(11, config.getSpawnPhase1Attempts());
		assertEquals(12, config.getSpawnPhase2Attempts());
	}

	@Test
	@DisplayName("both suppliers are read per call, so a reload of hunters.yml or cops.yml is seen without rebuilding the locator")
	void suppliersReadPerCall() {
		AtomicReference<HunterSettings> settings = new AtomicReference<>(HunterSettingsTest.SHIPPED);
		when(cops.getVerticalSearchRange()).thenReturn(5);
		HunterSpawnLocator.Config config = new HunterSpawnLocator.Config(settings::get, () -> cops);

		assertEquals(60.0, config.getMinSpawnDistance());
		settings.set(new HunterSettings(true, "bounty_hunter", HunterSettingsTest.SHIPPED.tiers(),
		                                new HunterSettings.Spawn(30.0, 40.0, 35.0), 600, 180, 4.0));

		assertEquals(30.0, config.getMinSpawnDistance());
		assertEquals(40.0, config.getMaxSpawnDistance());
		assertEquals(35.0, config.getPhase1MinDistance());
		assertEquals(5, config.getVerticalSearchRange());
	}

	@Test
	@DisplayName("create(): the bean survives the BeanLifecycle calls (initialize, reload, clear) with its no-op repository, and owns no spawner points")
	void createdLocatorSurvivesItsLifecycle() {
		HunterSpawnLocator locator = HunterSpawnLocator.create(() -> HunterSettingsTest.SHIPPED, () -> cops);

		assertNotNull(locator);
		assertDoesNotThrow(() -> {
			locator.onInitialize(true);
			locator.reloadSpawners();
			locator.onPreClear();
			locator.onClear();
			locator.onInitialize(false);
		}, "the repository proxy must answer loadAll() with an empty collection, not null");
		assertTrue(locator.getSpawnerIds().isEmpty());
		assertTrue(locator.getSpawners().isEmpty());
	}
}
