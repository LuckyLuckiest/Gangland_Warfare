package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcDifficulty;

/**
 * The police horse: an {@link AbstractNpc} on a HORSE body that carries one {@code CopNpc} rider. Never melees, never
 * shoots, carries no police mark and stays Citizens-protected (D-23-06): the rider is knocked off, the horse is not
 * killed. The body is made, spawned and seated by {@link MountedUnits}; this class never spawns. @since 0.23.0
 */
public class CopHorse extends AbstractNpc {

	protected final MountedSettings settings;

	public CopHorse(JavaPlugin plugin, NPC npc, Location spawn, CopConfigProvider nav, MountedSettings settings) {
		super(plugin, npc, spawn, nav, NpcDifficulty.NORMAL);
		this.settings = settings;
	}

	@Override
	protected boolean canUseRangedAttack() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected double getAttackDamage() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected void equip() {
		// TDD stub: the saddle and the speed arrive with the green work
	}

	@Override
	protected void cleanupTransientState() {
		// nothing to release
	}
}
