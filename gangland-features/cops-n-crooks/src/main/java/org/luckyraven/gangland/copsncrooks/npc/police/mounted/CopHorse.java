package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import com.cryptomorin.xseries.XMaterial;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.HorseModifiers;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcDifficulty;

/**
 * The police horse: an {@link AbstractNpc} on a HORSE body that carries one {@code CopNpc} rider. Never melees, never
 * shoots and carries no police mark. Its Citizens protection is stripped at spawn like every Gangland NPC, so a
 * player's hit lands and can kill it; an NPC's hit never lands (T-1084). The body is made, spawned and seated by
 * {@link MountedUnits}; this class never spawns.
 *
 * @since 0.23.0
 */
public class CopHorse extends AbstractNpc {

	protected final MountedSettings settings;

	public CopHorse(JavaPlugin plugin, NPC npc, Location spawn, CopConfigProvider nav, MountedSettings settings) {
		super(plugin, npc, spawn, nav, NpcDifficulty.NORMAL);
		this.settings = settings;

		HorseModifiers horse = npc.getOrAddTrait(HorseModifiers.class);
		horse.setSaddle(XMaterial.SADDLE.parseItem());

		float speed = (float) settings.speed();
		npc.getNavigator().getDefaultParameters().speedModifier(speed);
		npc.getNavigator().getLocalParameters().speedModifier(speed);
	}

	@Override
	protected boolean canUseRangedAttack() {
		return false;
	}

	@Override
	protected double getAttackDamage() {
		return 0.0;
	}

	@Override
	protected void equip() {
		// nothing to equip: the saddle is set in the constructor
	}

	@Override
	protected void cleanupTransientState() {
		// nothing to release
	}

	/**
	 * Checks only that the body is spawned and alive. This override skips the base {@code isValid} so that
	 * {@code ensureDamageable} is not run every tick.
	 */
	@Override
	public boolean isValid() {
		return npc.isSpawned() && npc.getEntity() != null && !npc.getEntity().isDead();
	}
}
