package org.luckyraven.gangland.copsncrooks.npc.police.standoff;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.StandoffSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.perimeter.PerimeterController;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.keystone.npc.NpcSquad;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

/**
 * D-23-25 C: the standoff trigger reads {@code millisUnreachable()} and {@code isNavigationHopeless()} of each hunting
 * cop; a cop seated on a police horse answers 0 and false through {@code CopNpc} itself, so three mounted riders whose
 * own navigators are stale never start a standoff. {@link StandoffController} is used read-only.
 */
@DisplayName("StandoffController - mounted riders never trigger UNREACHABLE or NO_ROUTE")
class StandoffControllerMountedTest {

	private static final long SEC = 1000L;
	private static final long T0  = 1_000_000L;

	/** One chase: a suspect, his group of three hunting cops with stale navigation, and a controller. */
	private static final class Rig {

		final UUID                 playerId = UUID.randomUUID();
		final Player               player   = mock(Player.class);
		final World                world    = flatWorld();
		final Location             centre   = new Location(world, 0, 64, 0);
		final CopGroup             group    = mock(CopGroup.class);
		final NpcSquad             squad    = mock(NpcSquad.class);
		final List<CopNpc>         cops     = new ArrayList<>();
		final AtomicReference<Long> standoffUntil = new AtomicReference<>(0L);
		final StandoffController   controller;

		@SuppressWarnings("unchecked")
		Rig() {
			CopConfigProvider provider = mock(CopConfigProvider.class);
			UserManager<Player> users  = mock(UserManager.class);
			User<Player>        user   = mock(User.class);
			when(player.getUniqueId()).thenReturn(playerId);
			when(player.getLocation()).thenReturn(centre.clone());
			when(group.getCops()).thenReturn(cops);
			when(group.getSquad()).thenReturn(squad);
			when(squad.isInContact()).thenReturn(true);
			when(squad.hasFreshSighting()).thenReturn(true);
			when(squad.lastKnownLocation()).thenAnswer(i -> player.getLocation());
			when(group.getTargetPlayerId()).thenReturn(playerId);
			doAnswer(i -> {
				standoffUntil.set(i.getArgument(0));
				return null;
			}).when(group).setStandoffUntil(anyLong());
			when(group.isStandoff(anyLong())).thenAnswer(i -> (long) i.getArgument(0) < standoffUntil.get());
			when(provider.getStandoffSettings()).thenReturn(StandoffSettings.DEFAULT);
			when(users.getUser(player)).thenReturn(user);
			controller = new StandoffController(() -> provider, mock(CopRadio.class), mock(PerimeterController.class),
			                                    mock(WantedStars.class), users, p -> false, () -> T0);
		}

		/** A hunting cop whose own navigator has been stuck for 10 s and found no route. */
		CopNpc staleHunter(double x) {
			CopNpc       cop    = mock(CopNpc.class);
			LivingEntity entity = mock(LivingEntity.class);
			when(entity.getLocation()).thenReturn(new Location(world, x, 64, 0));
			when(cop.getEntity()).thenReturn(entity);
			when(cop.getTargetPlayerId()).thenReturn(playerId);
			when(cop.getGroup()).thenReturn(group);
			when(cop.isValid()).thenReturn(true);
			when(cop.getCurrentState()).thenReturn(CopState.PURSUING);
			when(cop.millisUnreachable()).thenReturn(10 * SEC);
			when(cop.isNavigationHopeless()).thenReturn(true);
			cops.add(cop);
			return cop;
		}

		/** Seats the cop: the real {@code CopNpc} mounted flag and overrides run, the rest stays a mock. */
		static void seat(CopNpc cop) {
			doCallRealMethod().when(cop).setMounted(anyBoolean());
			doCallRealMethod().when(cop).millisUnreachable();
			doCallRealMethod().when(cop).isNavigationHopeless();
			cop.setMounted(true);
		}

		long starts() {
			return mockingDetails(group).getInvocations().stream()
			                            .filter(i -> i.getMethod().getName().equals("setStandoffUntil") &&
			                                         (long) i.getArgument(0) != 0L).count();
		}
	}

	@Test
	@DisplayName("mountedRiders_neverTriggerUnreachable: the same three stale hunters start a standoff on foot, none once they are all mounted")
	void mountedRiders_neverTriggerUnreachable() {
		Rig onFoot = new Rig();
		for (int i = 1; i <= 3; i++) onFoot.staleHunter(i);
		onFoot.controller.tick(onFoot.player, onFoot.group);
		assertEquals(1, onFoot.starts(), "control: three cops unreachable for 10 s start it");
		assertTrue(onFoot.controller.isActive(onFoot.playerId));

		Rig riders = new Rig();
		for (int i = 1; i <= 3; i++) Rig.seat(riders.staleHunter(i));
		riders.controller.tick(riders.player, riders.group);
		assertEquals(0, riders.starts());
		assertFalse(riders.controller.isActive(riders.playerId));
	}

	@Test
	@DisplayName("one mounted rider among stale foot cops: he reports 0 and not hopeless, the foot cops still make a majority")
	void oneMountedRider_footCopsStillCount() {
		Rig    rig   = new Rig();
		CopNpc rider = rig.staleHunter(1);
		Rig.seat(rider);
		rig.staleHunter(2);
		rig.staleHunter(3);
		assertEquals(0L, rider.millisUnreachable());
		assertFalse(rider.isNavigationHopeless());
		rig.controller.tick(rig.player, rig.group);
		assertEquals(1, rig.starts(), "two of three still unreachable is a majority");
		assertTrue(rig.controller.isActive(rig.playerId));
	}

	// ── a flat world, as StandoffControllerTest ──────────────────────────────

	private static World flatWorld() {
		World world = mock(World.class);
		when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
		when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(i -> {
			Block block = mock(Block.class);
			when(block.isPassable()).thenReturn((int) i.getArgument(1) >= 64);
			return block;
		});
		when(world.rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), eq(FluidCollisionMode.NEVER),
		                          anyBoolean())).thenAnswer(i -> (RayTraceResult) null);
		return world;
	}
}
