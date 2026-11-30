package org.luckyraven.gangland.civilians.npc.npc;

import com.cryptomorin.xseries.XAttribute;
import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import lombok.Getter;
import lombok.Setter;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.civilians.npc.SquadHold;
import org.luckyraven.gangland.npc.NpcRole;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.gangland.civilians.npc.CivilianGroup;
import org.luckyraven.gangland.civilians.npc.CivilianService;
import org.luckyraven.gangland.civilians.npc.CivilianState;
import org.luckyraven.gangland.civilians.npc.FactionSquads;
import org.luckyraven.gangland.civilians.npc.config.CivilianNavigationConfig;
import org.luckyraven.gangland.civilians.npc.config.CivilianTypeConfig;
import org.luckyraven.gangland.civilians.npc.state.CivilianBehavior;
import org.luckyraven.gangland.civilians.witness.WitnessCall;
import org.luckyraven.keystone.item.ItemParser;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@CustomLog
public class CivilianNpc extends AbstractNpc {

	/**
	 * Faction of the bounty-hunter posse ({@code Types.bounty_hunter}). A hunter fights the mark, so entering COMBAT
	 * must not flag it wanted-by-police: {@code CopManager:1672} hunts every flagged hostile civilian.
	 */
	public static final String POLICE_NEUTRAL_FACTION = "bounty_hunter";

	@Getter
	private final           CivilianTypeConfig                   typeConfig;
	@Getter
	private final @Nullable String                               groupId;
	private final           Map<CivilianState, CivilianBehavior> behaviors;
	private final @Nullable ItemParser                           itemParser;
	/**
	 * Queue of non-player entity targets for NPC-to-NPC combat. The head of the queue is the current active entity
	 * target. Entity targets take priority over the player target (self-defense). Use {@link #addEntityTargetToFront}
	 * to bump an attacker to the front.
	 */
	private final           Deque<LivingEntity>                  entityTargetQueue = new ArrayDeque<>();
	@Getter
	private                 CivilianState                        currentState      = CivilianState.IDLE;
	@Getter
	@Setter
	private @Nullable       UUID                                 targetPlayerId;
	/**
	 * True when this hostile civilian is actively in combat — used by cops to identify wanted NPCs.
	 */
	@Getter
	private                 boolean                              wantedByPolice;
	/**
	 * Reach of the held gun in blocks, or null when unknown; clamps the role's firing band.
	 */
	@Getter
	@Setter
	private @Nullable       Double                               weaponReach;

	/**
	 * The 911 call this civilian is making while {@link CivilianState#CALLING}; null otherwise. Set and cleared by
	 * {@code WitnessService}.
	 */
	@Getter
	@Setter
	private @Nullable WitnessCall witnessCall;

	/**
	 * Location of the last entity that damaged this NPC — used by flee behavior.
	 */
	@Getter
	@Setter
	private @Nullable Location lastAttackerLocation;

	/**
	 * The group this NPC belongs to, if any. Set by the factory after all members are created.
	 */
	@Getter
	@Setter
	private @Nullable CivilianGroup group;

	/**
	 * The spawner ID that created this NPC via proximity spawning, or {@code null} if spawned manually.
	 */
	@Getter
	@Setter
	private @Nullable Integer spawnerId;

	/**
	 * The combat squad this civilian hunts with, and the id of the target that squad hunts; set by
	 * {@link #joinSquad(NpcSquad, UUID)}, cleared by {@link #leaveSquad()} (the COMBAT behavior leaves on exit).
	 */
	@Getter
	private @Nullable NpcSquad squad;
	@Getter
	private @Nullable UUID     squadTargetId;

	/**
	 * Resolves the shared faction squad for a combat entry that did not come from a hit (turf-defender retarget, idle
	 * re-engage); {@code null} falls back to a private squad of the NPC's own. Set by {@link CivilianService} on
	 * {@link CivilianService#register}, injected here rather than constructor-wired to avoid a bean cycle.
	 */
	@Getter
	@Setter
	private @Nullable FactionSquads factionSquads;

	/**
	 * The job this civilian was given at spawn ({@link #applyRole}); {@link NpcRole#NONE} for a plain one.
	 */
	@Getter
	private NpcRole role = NpcRole.NONE;

	/**
	 * Squads told to hold (commander down); injected by the registry like {@link #factionSquads}.
	 */
	@Getter
	@Setter
	private @Nullable SquadHold squadHold;

	public CivilianNpc(JavaPlugin plugin, NPC npc, CivilianTypeConfig typeConfig, @Nullable String groupId,
	                   Map<CivilianState, CivilianBehavior> behaviors, Location spawnLocation,
	                   CivilianNavigationConfig navConfig, @Nullable ItemParser itemParser) {
		super(plugin, npc, spawnLocation, navConfig, typeConfig.ai().difficulty());
		this.typeConfig = typeConfig;
		this.groupId    = groupId;
		this.behaviors  = behaviors;
		this.itemParser = itemParser;
	}

	/**
	 * Gives this civilian a squad job once, right after it spawned.
	 */
	public void applyRole(NpcRole role) {
		this.role = role;
		setFanPlacement(role.placement());
		setLeaderPriority(role.leaderPriority());

		// The firing band needs a gun: an unarmed guard keeps the default band rather than stand 12-24 blocks off
		if (isRangedAttacker()) {
			double[] band = role.rangedBand(getWeaponReach());
			if (band != null) setRangedBand(band[0], band[1]);
		}

		LivingEntity living = getEntity();
		if (role.healthMultiplier() != 1.0 && living != null) {
			AttributeInstance maxHealth = living.getAttribute(XAttribute.MAX_HEALTH.get());
			if (maxHealth != null) {
				maxHealth.setBaseValue(maxHealth.getBaseValue() * role.healthMultiplier());
				living.setHealth(maxHealth.getBaseValue());
			}
		}
	}

	// ── AbstractGanglandNpc contract ─────────────────────────────────────────

	@Override
	public boolean canUseRangedAttack() {
		return isHostile() && (!typeConfig.weaponNamePool().isEmpty() || !typeConfig.weaponPool().isEmpty());
	}

	@Override
	public double getAttackDamage() {
		return typeConfig.ai().attackDamage();
	}

	@Override
	public void equip() {
		if (!isValid()) return;
		Entity entity = npc.getEntity();
		if (!(entity instanceof LivingEntity livingEntity)) return;

		EntityEquipment equipment = livingEntity.getEquipment();
		if (equipment == null) return;

		equipment.setHelmet(resolveItem(typeConfig.wearables().helmet()));
		equipment.setChestplate(resolveItem(typeConfig.wearables().chestplate()));
		equipment.setLeggings(resolveItem(typeConfig.wearables().leggings()));
		equipment.setBoots(resolveItem(typeConfig.wearables().boots()));

		// The ranged-attack SPI (Bartizan, when installed) manages its own held-item visuals via
		// AbstractNpc#refreshHeldItem — this vanilla-material pool is only the fallback for a civilian with no
		// ranged attack assigned (no weapon name pool, or Bartizan absent).
		if (!typeConfig.weaponPool().isEmpty()) {
			int index = ThreadLocalRandom.current().nextInt(typeConfig.weaponPool().size());
			equipment.setItemInMainHand(typeConfig.weaponPool().get(index));
		}

		if (!(livingEntity instanceof Player)) {
			equipment.setHelmetDropChance(0f);
			equipment.setChestplateDropChance(0f);
			equipment.setLeggingsDropChance(0f);
			equipment.setBootsDropChance(0f);
			equipment.setItemInMainHandDropChance(0f);
		}
	}

	/**
	 * Transitions the NPC to a new AI state, invoking exit/enter callbacks.
	 */
	public void transitionTo(CivilianState newState) {
		log.debug("Transitioning civilian {}-{} from {} state to {} state.", npc.getName(), npc.getId(), currentState,
		          newState);
		if (currentState == newState) return;

		// Hostile civilians become wanted when entering combat, except the police-neutral posse
		if (isHostile()) {
			wantedByPolice = (newState == CivilianState.COMBAT) && !POLICE_NEUTRAL_FACTION.equals(typeConfig.faction());
		}

		CivilianBehavior oldBehavior = behaviors.get(currentState);
		if (oldBehavior != null) oldBehavior.onExit(this);

		currentState = newState;

		CivilianBehavior newBehavior = behaviors.get(currentState);
		if (newBehavior != null) newBehavior.onEnter(this);
	}

	// ── State machine ─────────────────────────────────────────────────────────

	/**
	 * Runs one AI tick for this civilian.
	 */
	public void tick() {
		if (!isValid()) {
			markForRemoval();
			return;
		}

		// If the entity has been teleported to a different world (e.g. through a portal), remove it
		// so the spawner can replace it rather than waiting indefinitely for it to die elsewhere.
		LivingEntity entity = getEntity();
		if (entity != null && spawnLocation.getWorld() != null && !entity.getWorld().equals(spawnLocation.getWorld())) {
			markForRemoval();
			return;
		}

		decrementAttackCooldown();
		updateNavigationProgress();

		CivilianBehavior behavior = behaviors.get(currentState);
		if (behavior == null) return;
		behavior.tick(this);
	}

	/**
	 * Returns whether this civilian is configured as hostile.
	 */
	public boolean isHostile() {
		return typeConfig.hostile() || (group != null && group.getConfig().hostile());
	}

	/**
	 * Returns the current active entity target (head of queue), skipping and removing any stale entries. Entity targets
	 * take priority over the player target — civilians fight back before resuming offence.
	 */
	@Nullable
	public LivingEntity getTargetEntity() {
		while (!entityTargetQueue.isEmpty()) {
			LivingEntity head = entityTargetQueue.peek();
			if (head != null && head.isValid() && !head.isDead()) return head;
			entityTargetQueue.poll();
		}
		return null;
	}

	// ── Entity target queue ───────────────────────────────────────────────────

	/**
	 * Replaces the entire entity target queue with a single entity. Pass {@code null} to clear all entity targets.
	 */
	public void setTargetEntity(@Nullable LivingEntity entity) {
		entityTargetQueue.clear();
		if (entity != null) entityTargetQueue.addLast(entity);
	}

	/**
	 * Inserts {@code entity} at the front of the entity target queue, making it the immediate target. Duplicate entries
	 * are removed before insertion so the entity appears exactly once. Use this when the civilian is attacked — the
	 * attacker becomes the highest-priority target.
	 */
	public void addEntityTargetToFront(LivingEntity entity) {
		if (entity == null) return;
		entityTargetQueue.remove(entity);
		entityTargetQueue.addFirst(entity);
	}

	/**
	 * Drops only {@code entity} from the entity target queue, keeping the rest in order. Returns whether it was queued.
	 */
	public boolean removeEntityTarget(LivingEntity entity) {
		return entityTargetQueue.remove(entity);
	}

	// ── Combat squad ──────────────────────────────────────────────────────────

	/**
	 * Joins {@code squad}, which hunts {@code targetId}, leaving any other squad first.
	 */
	public void joinSquad(NpcSquad squad, UUID targetId) {
		if (this.squad != squad) leaveSquad();
		squad.add(this);
		this.squad         = squad;
		this.squadTargetId = targetId;
	}

	/**
	 * Leaves the current squad, if any: frees its slot and any route plan it owns.
	 */
	public void leaveSquad() {
		if (squad != null) squad.remove(this);
		squad         = null;
		squadTargetId = null;
	}

	@Override
	protected void cleanupTransientState() {
		entityTargetQueue.clear();
		wantedByPolice = false;
		leaveSquad();
		CivilianBehavior behavior = behaviors.get(currentState);
		if (behavior == null) return;
		behavior.onExit(this);
	}

	// ── Helpers ───────────────────────────────────────────────────────────────

	/**
	 * Resolves an item string via ItemParser if available, with XMaterial fallback.
	 */
	@Nullable
	private ItemStack resolveItem(@Nullable String entry) {
		if (entry == null || entry.isBlank()) return null;

		if (itemParser != null) return itemParser.parse(entry);

		try {
			Optional<XMaterial> xMat = XMaterial.matchXMaterial(entry.toUpperCase());
			if (xMat.isPresent()) {
				Material mat = xMat.get().get();
				if (mat != null) return new ItemStack(mat);
			}
		} catch (IllegalArgumentException ignored) {
		}

		return null;
	}
}
