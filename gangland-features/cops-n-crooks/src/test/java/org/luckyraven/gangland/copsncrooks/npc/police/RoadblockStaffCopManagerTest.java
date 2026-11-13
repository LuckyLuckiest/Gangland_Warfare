package org.luckyraven.gangland.copsncrooks.npc.police;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;
import org.luckyraven.gangland.copsncrooks.listener.detainment.CopListener;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadTerrain;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService.Decision;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.wanted.heat.HeatLedger;
import org.luckyraven.gangland.copsncrooks.wanted.report.CopCrimeReports;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane roadblocks, P-ROAD-2 against a REAL {@link CopManager}: the staff are registered through
 * {@code addCopResolver(service::staffCopOf)} (D-22-68), so the cop listeners treat them as cops - {@code isCopNpc},
 * {@code findCopByEntity}, a death fires {@link CopDeathEvent} - and they are never part of a group, so
 * Max_Per_Player (group cops only) neither counts them nor blocks them. Lives in the CopManager's test package because
 * {@code CopManagerFixture} is package-private.
 */
@DisplayName("Roadblock staff cops - through the real CopManager")
class RoadblockStaffCopManagerTest {

	private CopManagerFixture        fx;
	private MockedStatic<NpcSupport> npcs;
	private RoadblockService         service;
	private final List<CopNpc>       staff = new ArrayList<>();

	@BeforeEach
	void setUp() {
		fx   = new CopManagerFixture();
		npcs = mockStatic(NpcSupport.class);
		npcs.when(NpcSupport::registry).thenReturn(Optional.empty());

		TempBlocks tempBlocks = mock(TempBlocks.class);
		when(tempBlocks.place(anyString(), anyMap(), anyLong())).thenAnswer(inv -> {
			java.util.Map<Location, BlockData> changes = inv.getArgument(1);
			return new TempBlockSet(1L, inv.getArgument(0), new ArrayList<>(changes.keySet()),
			                        fx.clock[0] + (long) inv.getArgument(2));
		});
		when(fx.spawner.spawnAtLocation(any(), anyInt(), anyBoolean())).thenAnswer(inv -> {
			Location spot = inv.getArgument(0);
			CopNpc   cop  = fx.cop(CopState.IDLE, spot.getX(), spot.getZ());
			staff.add(cop);
			return cop;
		});
		RoadblockSettings settings = new RoadblockSettings(true, 3, 6.0, 40, 160, 8, 5, "SPRUCE_FENCE", 60, 2, 45,
		                                                   List.of("GRAY_CONCRETE"),
		                                                   new RoadblockSettings.Spike(4, 30, 160, 8, 5, "TRIPWIRE", 0.5, 50, 60));
		service = new RoadblockService(mock(JavaPlugin.class), () -> settings, tempBlocks, fx.spawner,
		                               mock(NpcMarkManager.class), player -> 3, name -> mock(BlockData.class),
		                               world -> RoadTerrain.straight("GRAY_CONCRETE"),
		                               () -> fx.clock[0]);
		fx.manager.addCopResolver(service::staffCopOf);
	}

	@AfterEach
	void tearDown() {
		npcs.close();
		fx.close();
	}

	private Decision blockTheRoad(Player suspect) {
		Location from = new Location(fx.world, 99.5, 65, 0.5);
		Location to   = new Location(fx.world, 100.5, 65, 0.5);
		return service.decide(suspect, from, to, 8.0);
	}

	@Test
	@DisplayName("after a barrier the manager knows the staff body as a cop (isCopNpc, findCopByEntity); a stranger is not one")
	void staffResolvedAsCop() {
		Player suspect = fx.player(100.5, 0.5);

		assertEquals(Decision.BARRIER, blockTheRoad(suspect));

		assertEquals(2, staff.size());
		for (CopNpc cop : staff) {
			assertTrue(fx.manager.isCopNpc(cop.getEntity()));
			assertSame(cop, fx.manager.findCopByEntity(cop.getEntity()));
		}
		Entity stranger = mock(Entity.class);
		assertFalse(fx.manager.isCopNpc(stranger));
		assertNull(fx.manager.findCopByEntity(stranger));
	}

	@Test
	@DisplayName("a staff cop's death goes through the CopListener death path and fires exactly one CopDeathEvent")
	void staffDeath_firesCopDeathEvent() {
		blockTheRoad(fx.player(100.5, 0.5));
		CopNpc       dying = staff.get(0);
		LivingEntity body  = dying.getEntity();
		when(dying.isValid()).thenReturn(false); // invalid during its own death event
		assertSame(dying, fx.manager.findDyingCop(body));

		new CopListener(fx.manager, mock(HeatLedger.class), mock(CopCrimeReports.class)).onCopDeath(
				new EntityDeathEvent(body, new ArrayList<ItemStack>(), 5));

		org.mockito.ArgumentCaptor<CopDeathEvent> event = org.mockito.ArgumentCaptor.forClass(CopDeathEvent.class);
		verify(fx.bukkit.pluginManager()).callEvent(event.capture());
		assertSame(dying, event.getValue().getNpc());
		verify(dying).markForRemoval();
	}

	@Test
	@DisplayName("Max_Per_Player 1 with a full group: the barrier is still staffed with Staff_Cops 2 and the group is unchanged")
	void staffNotCountedInMaxPerPlayer() {
		when(fx.provider.getMaxCopsPerPlayer()).thenReturn(1);
		Player suspect = fx.player(100.5, 0.5);
		fx.manager.onWantedStart(suspect, CopManagerFixture.wanted(3));
		CopNpc grouped = fx.cop(CopState.PURSUING, 1, 1);
		fx.manager.groupFor(suspect.getUniqueId()).add(grouped);
		int before = fx.manager.groupFor(suspect.getUniqueId()).getSquad().members().size();

		assertEquals(Decision.BARRIER, blockTheRoad(suspect));

		assertEquals(2, staff.size());
		CopGroup group = fx.manager.groupFor(suspect.getUniqueId());
		assertEquals(before, group.getSquad().members().size());
		for (CopNpc cop : staff) {
			assertNull(cop.getGroup());
			assertFalse(group.getSquad().members().contains(cop));
		}
	}
}
