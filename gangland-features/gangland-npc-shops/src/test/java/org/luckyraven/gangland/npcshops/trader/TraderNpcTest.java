package org.luckyraven.gangland.npcshops.trader;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Characterises the lifecycle methods of {@link TraderNpc} that wrap a Citizens {@link NPC}. */
@DisplayName("TraderNpc - lifecycle over a Citizens NPC")
class TraderNpcTest {

	private final World    world = mock(World.class);
	private final Location spawn = new Location(world, 0, 64, 0);
	private final NPC      npc   = mock(NPC.class);
	private final TraderNpc trader = new TraderNpc(new TraderData(UUID.randomUUID(), "shop", spawn, null, "trait"), npc);

	@Test
	@DisplayName("faceLocation turns a spawned NPC and does nothing for an unspawned one")
	void faceLocation() {
		Location target = new Location(world, 5, 64, 5);

		when(npc.isSpawned()).thenReturn(false);
		trader.faceLocation(target);
		verify(npc, never()).faceLocation(any());

		when(npc.isSpawned()).thenReturn(true);
		trader.faceLocation(target);
		verify(npc).faceLocation(target);
	}

	@Test
	@DisplayName("resetPosition does not touch an unspawned NPC or one without an entity")
	void resetPosition_unspawnedOrNoEntity() {
		when(npc.isSpawned()).thenReturn(false);
		trader.resetPosition();
		verify(npc, never()).getEntity();

		when(npc.isSpawned()).thenReturn(true);
		when(npc.getEntity()).thenReturn(null);
		trader.resetPosition();
	}

	@Test
	@DisplayName("resetPosition teleports back to the spawn only when more than 0.5 blocks away")
	void resetPosition_teleportsOnlyWhenFarEnough() {
		Entity entity = mock(Entity.class);
		when(npc.isSpawned()).thenReturn(true);
		when(npc.getEntity()).thenReturn(entity);

		when(entity.getLocation()).thenReturn(new Location(world, 0.5, 64, 0)); // exactly 0.25 squared
		trader.resetPosition();
		verify(entity, never()).teleport(any(Location.class));

		when(entity.getLocation()).thenReturn(new Location(world, 1, 64, 0));
		trader.resetPosition();
		verify(entity).teleport(spawn);
	}

	@Test
	@DisplayName("GL-R-02: isInReachOf needs both alive, in one world and at most eight blocks apart")
	void isInReachOf() {
		Entity entity = mock(Entity.class);
		Player player = mock(Player.class);
		when(npc.isSpawned()).thenReturn(true);
		when(npc.getEntity()).thenReturn(entity);
		when(entity.getLocation()).thenReturn(spawn);

		when(player.getLocation()).thenReturn(new Location(world, 8, 64, 0));
		assertTrue(trader.isInReachOf(player));

		when(player.getLocation()).thenReturn(new Location(world, 8.1, 64, 0));
		assertFalse(trader.isInReachOf(player));

		when(player.getLocation()).thenReturn(new Location(mock(World.class), 0, 64, 0));
		assertFalse(trader.isInReachOf(player), "another world");

		when(player.getLocation()).thenReturn(spawn);
		when(player.isDead()).thenReturn(true);
		assertFalse(trader.isInReachOf(player), "a dead player");

		when(player.isDead()).thenReturn(false);
		assertTrue(trader.isInReachOf(player));
		when(npc.isSpawned()).thenReturn(false);
		assertFalse(trader.isInReachOf(player), "the trader is gone");
	}

	@Test
	@DisplayName("isAlive needs a spawned NPC with a live entity")
	void isAlive() {
		when(npc.isSpawned()).thenReturn(false);
		assertFalse(trader.isAlive());
		verify(npc, never()).getEntity();

		when(npc.isSpawned()).thenReturn(true);
		when(npc.getEntity()).thenReturn(null);
		assertFalse(trader.isAlive());

		Entity entity = mock(Entity.class);
		when(npc.getEntity()).thenReturn(entity);
		when(entity.isDead()).thenReturn(true);
		assertFalse(trader.isAlive());

		when(entity.isDead()).thenReturn(false);
		assertTrue(trader.isAlive());
	}

	@Test
	@DisplayName("destroy despawns a spawned NPC before destroying it, and only destroys an unspawned one")
	void destroy() {
		when(npc.isSpawned()).thenReturn(true);
		trader.destroy();
		InOrder order = inOrder(npc);
		order.verify(npc).despawn();
		order.verify(npc).destroy();

		NPC other = mock(NPC.class);
		when(other.isSpawned()).thenReturn(false);
		new TraderNpc(new TraderData(UUID.randomUUID(), "shop", spawn, null, "trait"), other).destroy();
		verify(other, never()).despawn();
		verify(other).destroy();
	}
}
