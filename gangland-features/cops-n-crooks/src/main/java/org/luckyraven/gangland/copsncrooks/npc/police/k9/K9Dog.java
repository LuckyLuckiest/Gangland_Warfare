package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import com.cryptomorin.xseries.XAttribute;
import lombok.CustomLog;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.WolfModifiers;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.civilians.npc.entity.EntityMark;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcDifficulty;
import org.luckyraven.keystone.npc.NpcMeleeProfile;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.sound.SoundEffect;

/**
 * The police dog: an {@link AbstractNpc} on a WOLF body (not a CopNpc, not a squad member). The body is made and spawned
 * by {@link K9Controller}; this class never spawns. DESIGN-k9-carrier 2.3. @since 0.23.0
 */
@CustomLog
public final class K9Dog extends AbstractNpc {

	/** Wolf bite: reach 2.0, approach 1.2, 20-tick cooldown, +-15%, 70% at the edge. Set in the constructor. */
	public static final NpcMeleeProfile BITE = new NpcMeleeProfile(2.0, 1.2, 20, 0.15, 0.7);

	private final K9Settings     settings;
	private final NpcMarkManager marks;
	private       Entity         equipped;
	private       boolean        angry;

	public K9Dog(JavaPlugin plugin, NPC npc, Location spawn, CopConfigProvider nav, K9Settings settings,
	             NpcMarkManager marks) {
		super(plugin, npc, spawn, nav, NpcDifficulty.NORMAL);
		this.settings = settings;
		this.marks    = marks;
		setMeleeProfile(BITE);

		WolfModifiers wolf = npc.getOrAddTrait(WolfModifiers.class);
		wolf.setTamed(true);
		wolf.setCollarColor(DyeColor.BLUE);
		wolf.setSitting(false);

		float speed = (float) settings.speed();
		npc.getNavigator().getDefaultParameters().speedModifier(speed);
		npc.getNavigator().getLocalParameters().speedModifier(speed);
	}

	/** Once per AI tick: lowers the bite cooldown ({@code decrementAttackCooldown}). */
	public void tick() {
		decrementAttackCooldown();
	}

	/** {@link #BITE}'s reach (the melee profile accessor of the superclass is package-private). */
	public double biteReach() {
		return BITE.reach();
	}

	/** Re-applies {@link #equip()} when Citizens swapped the entity. */
	public void refreshBody() {
		Entity entity = npc.getEntity();
		if (entity == null || entity == equipped) {
			return;
		}
		equipped = entity;
		equip();
	}

	/** Citizens WolfModifiers angry flag (survives an entity swap). */
	public void setAngry(boolean angry) {
		this.angry = angry;
		npc.getOrAddTrait(WolfModifiers.class).setAngry(angry);
	}

	/** SoundEffect ENTITY_WOLF_AMBIENT, or ENTITY_WOLF_GROWL when angry, at the dog. */
	public void bark() {
		Entity entity = npc.getEntity();
		if (entity == null) {
			return;
		}
		Location at = entity.getLocation();
		if (at == null || at.getWorld() == null) {
			return;
		}
		String sound = angry ? "ENTITY_WOLF_GROWL" : "ENTITY_WOLF_AMBIENT";
		new SoundEffect(SoundEffect.SoundType.VANILLA, sound, 1.0f, 1.0f).playAtLocation(at);
	}

	@Override
	protected boolean canUseRangedAttack() {
		return false;
	}

	@Override
	protected double getAttackDamage() {
		return settings.biteDamage();
	}

	@Override
	protected void equip() {
		Entity entity = npc.getEntity();
		if (!(entity instanceof LivingEntity living)) {
			return;
		}
		marks.setMark(entity, EntityMark.POLICE.name());
		AttributeInstance max = living.getAttribute(XAttribute.MAX_HEALTH.get());
		if (max != null) {
			max.setBaseValue(settings.health());
		}
		living.setHealth(settings.health());
	}

	@Override
	protected void cleanupTransientState() {
		// nothing to release
	}
}
