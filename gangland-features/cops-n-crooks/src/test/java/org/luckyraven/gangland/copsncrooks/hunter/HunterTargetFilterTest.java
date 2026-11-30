package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.npc.spi.NpcTargetFilter;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.22.0 P-HUNT-3: a hunter attacks its mark and whoever damaged it, never a bystander. */
@DisplayName("HunterTargetFilter")
class HunterTargetFilterTest {

	private final UUID   markId = UUID.randomUUID();
	private final Player mark   = player(markId);
	private final NpcTargetFilter     base   = mock(NpcTargetFilter.class);
	private final HunterTargetFilter  filter = new HunterTargetFilter(markId, base);

	HunterTargetFilterTest() {
		when(base.isAttackable(org.mockito.ArgumentMatchers.any())).thenReturn(true);
	}

	private static Player player(UUID id) {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		return player;
	}

	@Test
	@DisplayName("ignoresBystanders: the mark and an attacker are attackable; another player, a cop or a mob are not")
	void ignoresBystanders() {
		Player bystander = player(UUID.randomUUID());
		Player attacker  = player(UUID.randomUUID());
		LivingEntity cop = mock(LivingEntity.class);
		when(cop.getUniqueId()).thenReturn(UUID.randomUUID());

		assertTrue(filter.isAttackable(mark));
		assertFalse(filter.isAttackable(bystander));
		assertFalse(filter.isAttackable(cop));

		filter.noteAttacker(attacker.getUniqueId());

		assertTrue(filter.isAttackable(attacker), "whoever damaged the hunter may be fought back");
		assertFalse(filter.isAttackable(bystander), "noting one attacker does not open the rest");
	}

	@Test
	@DisplayName("a mob that damaged the hunter is attackable too (the filter is by entity id, not by type)")
	void attackerMobIsAttackable() {
		Zombie zombie = mock(Zombie.class);
		UUID   id     = UUID.randomUUID();
		when(zombie.getUniqueId()).thenReturn(id);

		assertFalse(filter.isAttackable(zombie));
		filter.noteAttacker(id);
		assertTrue(filter.isAttackable(zombie));
	}

	@Test
	@DisplayName("the wrapped (downed-player) filter still vetoes: a downed mark is not attackable")
	void baseVetoWins() {
		when(base.isAttackable(mark)).thenReturn(false);

		assertFalse(filter.isAttackable(mark));
	}
}
