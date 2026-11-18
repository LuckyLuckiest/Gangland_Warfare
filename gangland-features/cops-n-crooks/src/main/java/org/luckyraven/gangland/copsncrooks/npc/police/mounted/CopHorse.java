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
 * shoots, carries no police mark and stays Citizens-protected (D-23-06): a player's hit lands on it, an NPC's never
 * does (T-1084), and the rider is knocked off, the horse is not killed. The body is made, spawned and seated by {@link MountedUnits}; this class never spawns. @since 0.23.0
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
	 * D-23-06: the horse stays Citizens-protected. The base {@code isValid} would strip protection and invulnerability,
	 * so this override only checks the body is spawned and alive and never calls {@code super.isValid()}.
	 */
	@Override
	public boolean isValid() {
		return npc.isSpawned() && npc.getEntity() != null && !npc.getEntity().isDead();
	}
}
