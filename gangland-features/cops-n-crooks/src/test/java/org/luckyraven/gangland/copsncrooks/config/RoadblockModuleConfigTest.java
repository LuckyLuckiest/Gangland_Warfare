package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadFinder;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.persistence.FileManager;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 lane roadblocks: the beans, and the resolver that makes the staff real cops (PatrolWiringTest pattern). */
@DisplayName("RoadblockModuleConfig")
class RoadblockModuleConfigTest {

	@Test
	@DisplayName("declares the beans of the feature: the settings loader and the service; installRoadblocks is a @PostConstruct")
	void declaresBeans() throws NoSuchMethodException {
		Set<Class<?>> produced = new HashSet<>();
		for (Method method : RoadblockModuleConfig.class.getDeclaredMethods()) {
			if (method.isAnnotationPresent(Bean.class)) produced.add(method.getReturnType());
		}

		assertTrue(produced.containsAll(Set.of(RoadblockSettings.Loader.class, RoadblockService.class)),
		           "beans: " + produced);
		assertTrue(RoadblockModuleConfig.class.getMethod("installRoadblocks").isAnnotationPresent(PostConstruct.class));
	}

	@Test
	@DisplayName("the loader bean registers itself with the file manager and initialises it, like the other lane loaders")
	void settingsLoader_registered() {
		FileManager fileManager = mock(FileManager.class);

		RoadblockSettings.Loader loader = new RoadblockModuleConfig(mock(JavaPlugin.class), new DependencyContainer())
				.roadblockSettingsLoader(mock(JavaPlugin.class), fileManager);

		assertNotNull(loader);
		verify(fileManager).registerInitializer(loader);
		verify(fileManager).initializeAll();
	}

	@Test
	@DisplayName("the service bean is built from the loader, TempBlocks, the spawn manager, the mark manager and the user manager")
	@SuppressWarnings("unchecked")
	void roadblockService_built() {
		RoadblockSettings.Loader loader = mock(RoadblockSettings.Loader.class);
		UserManager<Player>      users  = mock(UserManager.class);

		RoadblockService service = new RoadblockModuleConfig(mock(JavaPlugin.class), new DependencyContainer())
				.roadblockService(loader, mock(TempBlocks.class), mock(CopSpawnManager.class), mock(NpcMarkManager.class),
				                  users);

		assertNotNull(service);
	}

	@Test
	@DisplayName("installRoadblocks registers service::staffCopOf as a cop resolver on the cop manager")
	@SuppressWarnings("unchecked")
	void installRoadblocks_registersResolver() {
		CopManager          copManager = mock(CopManager.class);
		RoadblockService    service    = mock(RoadblockService.class);
		DependencyContainer container  = new DependencyContainer();
		container.registerInstance(CopManager.class, copManager);
		container.registerInstance(RoadblockService.class, service);
		container.registerInstance(org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio.class, mock(org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio.class));

		new RoadblockModuleConfig(mock(JavaPlugin.class), container).installRoadblocks();

		ArgumentCaptor<Function<Entity, CopNpc>> resolver = ArgumentCaptor.forClass(Function.class);
		verify(copManager).addCopResolver(resolver.capture());
		Entity entity = mock(Entity.class);
		CopNpc staff  = mock(CopNpc.class);
		when(service.staffCopOf(entity)).thenReturn(staff);
		assertSame(staff, resolver.getValue().apply(entity));
		verify(service).staffCopOf(any());
	}

	@Test
	@DisplayName("the live terrain reads a cell in an unloaded chunk as nothing and never asks the world for the block (Q-ROAD-7)")
	void terrainOf_unloadedChunk_readsAsNothing() {
		World world = mock(World.class);
		when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(false);

		RoadFinder.Terrain terrain = RoadblockModuleConfig.terrainOf(world);

		assertFalse(terrain.solid(140, 64, 0));
		assertTrue(terrain.air(140, 65, 0));
		assertEquals("AIR", terrain.material(140, 64, 0));
		verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
		verify(world, never()).getBlockAt(any(Location.class));
	}

	@Test
	@DisplayName("the live terrain names materials the XMaterial way: GRASS_PATH (1.16.5 API) reads as DIRT_PATH, so Road_Materials matches on every version")
	void terrainOf_usesXMaterialNames() {
		World world = mock(World.class);
		Block path  = mock(Block.class);
		Block air   = mock(Block.class);
		when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
		when(path.getType()).thenReturn(Material.GRASS_PATH);
		when(air.getType()).thenReturn(Material.AIR);
		when(world.getBlockAt(140, 64, 0)).thenReturn(path);
		when(world.getBlockAt(140, 65, 0)).thenReturn(air);

		RoadFinder.Terrain terrain = RoadblockModuleConfig.terrainOf(world);

		assertEquals("DIRT_PATH", terrain.material(140, 64, 0));
		assertTrue(terrain.solid(140, 64, 0));
		assertFalse(terrain.air(140, 64, 0));
		assertTrue(terrain.air(140, 65, 0));
		assertFalse(terrain.solid(140, 65, 0));
	}

	@Test
	@DisplayName("an item-only material (STRING) has no block data: null, it does not throw out of the car-move handler")
	void blockData_itemOnlyMaterial_null() {
		assertNull(RoadblockModuleConfig.blockData("STRING"));
	}

	@Test
	@DisplayName("installRoadblocks wires the service's cease-fire to the suspect's cop group")
	@SuppressWarnings("unchecked")
	void installRoadblocks_wiresCeaseFire() {
		CopManager          copManager = mock(CopManager.class);
		RoadblockService    service    = mock(RoadblockService.class);
		DependencyContainer container  = new DependencyContainer();
		container.registerInstance(CopManager.class, copManager);
		container.registerInstance(RoadblockService.class, service);
		container.registerInstance(org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio.class, mock(org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio.class));
		java.util.UUID calm = java.util.UUID.randomUUID();
		java.util.UUID loud = java.util.UUID.randomUUID();
		org.luckyraven.gangland.copsncrooks.npc.police.CopGroup group =
				mock(org.luckyraven.gangland.copsncrooks.npc.police.CopGroup.class);
		when(group.isCeaseFire()).thenReturn(true);
		when(copManager.groupOf(calm)).thenReturn(group);

		new RoadblockModuleConfig(mock(JavaPlugin.class), container).installRoadblocks();

		ArgumentCaptor<java.util.function.Predicate<java.util.UUID>> fire =
				ArgumentCaptor.forClass(java.util.function.Predicate.class);
		verify(service).setCeaseFire(fire.capture());
		assertTrue(fire.getValue().test(calm));
		assertFalse(fire.getValue().test(loud), "no group, no cease-fire");
	}

	@Test
	@DisplayName("T-1016/gate r1 B1: installRoadblocks wires the standoff check too, on the radio clock: staff cops hold fire in a standoff")
	@SuppressWarnings("unchecked")
	void installRoadblocks_wiresStandoff() {
		CopManager          copManager = mock(CopManager.class);
		RoadblockService    service    = mock(RoadblockService.class);
		org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio radio = mock(org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio.class);
		DependencyContainer container  = new DependencyContainer();
		container.registerInstance(CopManager.class, copManager);
		container.registerInstance(RoadblockService.class, service);
		container.registerInstance(org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio.class, radio);
		java.util.UUID tense = java.util.UUID.randomUUID();
		java.util.UUID loud  = java.util.UUID.randomUUID();
		org.luckyraven.gangland.copsncrooks.npc.police.CopGroup group =
				mock(org.luckyraven.gangland.copsncrooks.npc.police.CopGroup.class);
		when(radio.now()).thenReturn(5000L);
		when(group.isCeaseFire()).thenReturn(false);
		when(group.isStandoff(5000L)).thenReturn(true);
		when(copManager.groupOf(tense)).thenReturn(group);

		new RoadblockModuleConfig(mock(JavaPlugin.class), container).installRoadblocks();

		ArgumentCaptor<java.util.function.Predicate<java.util.UUID>> fire =
				ArgumentCaptor.forClass(java.util.function.Predicate.class);
		verify(service).setCeaseFire(fire.capture());
		assertTrue(fire.getValue().test(tense), "a group in a standoff holds fire");
		assertFalse(fire.getValue().test(loud), "no group, no hold");
	}

	@Test
	@DisplayName("a material name the server does not know has no block data (null), it does not throw (Q-ROAD-6)")
	void blockData_unknownName_null() {
		assertNull(RoadblockModuleConfig.blockData("NOT_A_BLOCK_AT_ALL"));
	}
}
