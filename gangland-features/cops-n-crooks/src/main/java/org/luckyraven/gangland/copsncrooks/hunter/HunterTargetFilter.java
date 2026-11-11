package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.entity.LivingEntity;
import org.luckyraven.keystone.npc.spi.NpcTargetFilter;

import java.util.UUID;

/**
 * One per hunter (0.22.0, P-HUNT-3): a hunter attacks only its mark and whoever damaged it, never a bystander, a cop or
 * another player. Wraps {@code base} (the downed-player filter the civilian factory installs) so a downed mark is
 * still not attackable.
 *
 * @since 0.22.0
 */
public final class HunterTargetFilter implements NpcTargetFilter {

	private final UUID            markId;
	private final NpcTargetFilter base;

	public HunterTargetFilter(UUID markId, NpcTargetFilter base) {
		this.markId = markId;
		this.base   = base;
	}

	/** {@code attackerId} damaged this hunter: it may fight back. */
	public void noteAttacker(UUID attackerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public boolean isAttackable(LivingEntity target) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
