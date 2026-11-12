package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import lombok.CustomLog;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcDifficulty;
import org.luckyraven.keystone.npc.NpcMeleeProfile;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

/**
 * The police dog: an {@link AbstractNpc} on a WOLF body (not a CopNpc, not a squad member). The body is made and spawned
 * by {@link K9Controller}; this class never spawns. DESIGN-k9-carrier 2.3. @since 0.23.0
 */
@CustomLog
public final class K9Dog extends AbstractNpc {

	/** Wolf bite: reach 2.0, approach 1.2, 20-tick cooldown, +-15%, 70% at the edge. Set in the constructor. */
	public static final NpcMeleeProfile BITE = new NpcMeleeProfile(2.0, 1.2, 20, 0.15, 0.7);

	public K9Dog(JavaPlugin plugin, NPC npc, Location spawn, CopConfigProvider nav, K9Settings settings,
	             NpcMarkManager marks) {
		super(plugin, npc, spawn, nav, NpcDifficulty.NORMAL);
		// TDD stub: no wolf setup, no melee profile, no settings kept yet
	}

	/** Once per AI tick: lowers the bite cooldown ({@code decrementAttackCooldown}). */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@link #BITE}'s reach (the melee profile accessor of the superclass is package-private). */
	public double biteReach() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Re-applies {@link #equip()} when Citizens swapped the entity. */
	public void refreshBody() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Citizens WolfModifiers angry flag (survives an entity swap). */
	public void setAngry(boolean angry) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** SoundEffect ENTITY_WOLF_AMBIENT, or ENTITY_WOLF_GROWL when angry, at the dog. */
	public void bark() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected boolean canUseRangedAttack() {
		return false;
	}

	@Override
	protected double getAttackDamage() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected void equip() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected void cleanupTransientState() {
		// nothing to release
	}
}
