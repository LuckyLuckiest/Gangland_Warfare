package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.gangland.copsncrooks.place.SetupPoint;
import org.luckyraven.gangland.copsncrooks.place.SetupPointRegistry;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService.Cause;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService.Result;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerSettings;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** {@link BreakerModuleConfig} (0.22.0 lane breakers): the settings bean over breakers.yml and the service wiring. */
@SuppressWarnings("unchecked")
@DisplayName("BreakerModuleConfig - breaker beans")
class BreakerModuleConfigTest {

	@TempDir(cleanup = CleanupMode.NEVER)
	Path tempDir;

	private final BreakerModuleConfig config = new BreakerModuleConfig();
	private final BukkitStatics       bukkit = BukkitStatics.install();

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@Test
	@DisplayName("it stays a @Configuration in the CONFIG phase (the fnd skeleton test pins it)")
	void staysAConfigPhaseConfiguration() {
		Configuration annotation = BreakerModuleConfig.class.getAnnotation(Configuration.class);

		assertNotNull(annotation);
		assertEquals(Phase.CONFIG, annotation.phase());
	}

	@Test
	@DisplayName("breakerSettings and breakerService are @Bean methods")
	void twoBeans() throws NoSuchMethodException {
		for (Method method : List.of(
				BreakerModuleConfig.class.getMethod("breakerSettings", FileManager.class),
				BreakerModuleConfig.class.getMethod("breakerService", JavaPlugin.class, AdminRegionRegistry.class,
				                                    SetupPointRegistry.class, TempBlocks.class, CopManager.class,
				                                    BreakerSettings.Source.class, ChaseArcs.class))) {
			assertTrue(method.isAnnotationPresent(Bean.class), method.getName() + " is not a @Bean");
		}
	}

	@Test
	@DisplayName("breakerSettings reads breakers.yml through the file manager, live: keys the file lacks keep their default, a rewritten file is seen at once")
	void breakerSettings_readsTheFileLive() throws IOException {
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		Path        file        = tempDir.resolve("breakers.yml");
		Files.writeString(file, "Breakers:\n   Enabled: false\n   Restore_Seconds: 30\n", StandardCharsets.UTF_8);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);

		BreakerSettings.Source source = config.breakerSettings(fileManager);

		assertEquals(false, source.get().enabled());
		assertEquals(30, source.get().restoreSeconds());
		assertEquals(400, source.get().maxBlocks(), "keys the file lacks keep their default");

		Files.writeString(file, "Breakers:\n   Restore_Seconds: 45\n", StandardCharsets.UTF_8);
		fileManager.reloadFiles();

		assertEquals(45, source.get().restoreSeconds());
		assertTrue(source.get().enabled());
	}

	/** The test JVM has no server registry: make sure Slowness resolves by name, as it does on a server. */
	private static PotionEffectType slowness() {
		PotionEffectType slow = PotionEffectType.getByName("SLOW");
		if (slow == null) {
			slow = new PotionEffectType(2) {
				@Override
				public double getDurationModifier() {
					return 1.0;
				}

				@Override
				public String getName() {
					return "SLOW";
				}

				@Override
				public boolean isInstant() {
					return false;
				}

				@Override
				public org.bukkit.Color getColor() {
					return org.bukkit.Color.GRAY;
				}
			};
			PotionEffectType.registerPotionEffectType(slow);
		}
		return slow;
	}

	@Test
	@DisplayName("breakerService reads the live cops from CopManager.liveCops(), turns blocks to Bukkit.createBlockData(Material.AIR) and stuns with the real Slowness type")
	void breakerService_isWiredToLiveCopsAndAir() {
		PotionEffectType slow = slowness();
		World world = mock(World.class);
		when(world.getName()).thenReturn("world");
		Block planks = mock(Block.class);
		when(planks.getType()).thenReturn(Material.OAK_PLANKS);
		when(planks.isEmpty()).thenReturn(false);
		when(planks.getBlockData()).thenReturn(mock(BlockData.class));
		when(planks.getLocation()).thenReturn(new Location(world, 0, 64, 0));
		when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(planks);
		when(world.spawnFallingBlock(any(Location.class), any(BlockData.class))).thenAnswer(
				invocation -> mock(FallingBlock.class));
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);
		BlockData air = mock(BlockData.class);
		bukkit.statics().when(() -> Bukkit.createBlockData(Material.AIR)).thenReturn(air);

		AdminRegionRegistry regions = new AdminRegionRegistry(mock(IRepository.class));
		SetupPointRegistry  points  = new SetupPointRegistry(mock(IRepository.class));
		regions.create("Gate", new Location(world, 0, 64, 0), new Location(world, 0, 64, 0), "breaker");
		points.create(SetupPoint.BREAKER_TRIGGER, "Gate", new Location(world, 5, 64, 5));
		TempBlocks tempBlocks = mock(TempBlocks.class);
		when(tempBlocks.place(anyString(), anyMap(), anyLong())).thenAnswer(invocation -> {
			Map<Location, BlockData> changes = invocation.getArgument(1);
			return new TempBlockSet(1L, invocation.getArgument(0), new ArrayList<>(changes.keySet()), 0L);
		});
		CopManager copManager = mock(CopManager.class);
		CopNpc       cop    = mock(CopNpc.class);
		LivingEntity entity = mock(LivingEntity.class);
		when(entity.getLocation()).thenReturn(new Location(world, 1, 64, 0));
		when(cop.getEntity()).thenReturn(entity);
		when(cop.isValid()).thenReturn(true);
		when(copManager.liveCops()).thenReturn(List.of(cop));

		BreakerService service = config.breakerService(mock(JavaPlugin.class), regions, points, tempBlocks, copManager,
		                                               () -> new BreakerSettings(true, 90, 6.0, 2, 5, 4.0, 400, true,
		                                                                         true),
		                                               new ChaseArcs(System::currentTimeMillis));

		assertEquals(Result.FIRED, service.fire("Gate", null, Cause.ARROW).result());
		ArgumentCaptor<PotionEffect> effect = ArgumentCaptor.forClass(PotionEffect.class);
		verify(entity).addPotionEffect(effect.capture());
		assertEquals(slow, effect.getValue().getType(), "the Slowness supplier is wired to XPotion.SLOWNESS, never null");

		verify(copManager).liveCops();
		ArgumentCaptor<Map<Location, BlockData>> changes = ArgumentCaptor.forClass(Map.class);
		verify(tempBlocks).place(anyString(), changes.capture(), anyLong());
		assertTrue(changes.getValue().values().stream().allMatch(data -> data == air), "AIR comes from Bukkit.createBlockData");
	}
}
