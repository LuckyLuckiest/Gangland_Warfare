package org.luckyraven.gangland.copsncrooks.npc.police.npc;

import com.cryptomorin.xseries.XAttribute;
import lombok.CustomLog;
import lombok.Getter;
import lombok.Setter;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.SneakTrait;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopRole;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopTierConfig;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopBehavior;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.ThreadLocalRandom;

@CustomLog
public class CopNpc extends AbstractNpc {

	@Getter
	private final CopTierConfig              tierConfig;
	private final Map<CopState, CopBehavior> behaviors;
	/**
	 * Non-player entities that attacked this cop while it was focused on a player. Engaged in order after the player
	 * target is resolved — cops finish their primary job first.
	 */
	private final Deque<LivingEntity>        pendingEntityAttackers = new ArrayDeque<>();
	@Getter
	private       CopState                   currentState           = CopState.IDLE;
	@Getter
	@Setter
	private       UUID                       targetPlayerId;
	@Getter
	@Setter
	private       LivingEntity               targetEntity;
	@Getter
	@Setter
	private       boolean                    combatForced;
	/**
	 * Player this cop is actively guarding after a successful cuff. Carried across the CUFFING → GUARDING → RETURNING
	 * transitions so the guarding behavior knows who to stay next to. {@code null} when not guarding.
	 */
	@Getter
	@Setter
	private       UUID                       guardedPlayerId;
	/**
	 * The group this cop was assigned to ({@link CopGroup#add}); its squad is the group's shared awareness of the
	 * wanted player. {@code null} until assigned.
	 */
	@Getter
	@Setter
	private @Nullable CopGroup               group;
	/**
	 * The squad role this cop spawned with ({@link CopNpcFactory}); its {@link #getTierConfig() tier config} already
	 * has the role laid over it. {@code null} with roles off.
	 */
	@Getter
	@Setter
	private @Nullable CopRole                role;
	/**
	 * The hurt squad mate this medic is treating ({@code CopFieldCare}), {@code null} when none. While set, the
	 * fighting behaviours leave this cop's movement to field care (it still fires).
	 */
	@Getter
	@Setter
	private @Nullable CopNpc                 patient;
	/** Whether a medic is treating this cop right now: it holds still and crouches ({@link #setUnderCare}). */
	@Getter
	private           boolean                underCare;
	/**
	 * Whether this cop's last retreat tick was still walking to cover ({@code CopRetreat}): field care lets it walk on
	 * and starts the channel once it is in cover.
	 */
	@Getter
	@Setter
	private           boolean                movingToCover;
	/**
	 * This cop's own squad for a target outside any group (a cop with no group: tests, stray spawns): seeded with that
	 * target's position when it is first handed to the cop, replaced when the target changes.
	 */
	private @Nullable NpcSquad               soloSquad;
	private @Nullable UUID                   soloTargetId;
	/** The squad {@link #squadFor} last handed out; left when the next one differs, so no squad keeps a stale member. */
	private @Nullable NpcSquad               lastSquad;
	/**
	 * Everything {@link CopNpcFactory} puts on the entity itself (tier Health, police mark, armour, held weapon) — all
	 * of it lives on the Bukkit entity, not the Citizens NPC, so it is lost when Citizens swaps the entity out.
	 */
	private @Nullable Consumer<LivingEntity> loadout;
	/** The entity {@link #loadout} was last applied to. */
	private @Nullable Entity                 loadoutEntity;
	/** {@code "&9Officer &fBob &7#1592"} as configured ({@code Cops.Names}); {@code null} for tests and stray spawns. */
	@Getter
	@Setter
	private @Nullable String                 callsign;
	/** The first name the cop was picked with ({@code Cops.Names.First_Names}); {@code null} for tests and stray spawns. */
	@Getter
	@Setter
	private @Nullable String                 firstName;
	/**
	 * Where this cop last checked in on the radio (0.21.2, T-545): the spot dispatch sends units to when he stops
	 * answering. {@code null} until the first check-in ({@code CopCrimeReports}' task, within 10 ticks of the spawn).
	 */
	@Getter
	private @Nullable Location               lastReport;
	/** When he last checked in (ms); 0 before the first check-in. */
	@Getter
	private           long                   lastReportAt;
	/**
	 * Until when (ms) this beat cop holds the spot he was sent to, a silent officer's last check-in (0.21.2, T-579):
	 * {@code PatrolBehavior} neither wanders nor walks back to his beat before then. 0 = no hold.
	 */
	@Getter
	@Setter
	private           long                   investigateUntil;
	/**
	 * When he was spawned (ms, the wall clock {@code CopCrimeReports} reads): a cop younger than
	 * {@code Check_In.Spawn_Grace_Seconds} cannot close a scene (0.21.2 R3, owner ruling T-601). 0 = unknown (mocks).
	 */
	@Getter
	private final     long                   spawnedAt;
	/**
	 * The station anchor a beat cop walks his beat around when he was spawned elsewhere, at an unwatched spot near a
	 * watched station (0.21.2 R3, owner ruling T-606); {@code null} = his spawn spot is his beat's centre.
	 */
	@Getter
	@Setter
	private @Nullable Location               beatAnchor;
	/** Seated on a police horse (0.23.0 mounted, D-23-25): never counts as unreachable or hopeless while set. */
	@Getter
	@Setter
	private           boolean                mounted;
	/** The navigator's own pathfinding range (Citizens {@code default-range-blocks}), read on the first walk. */
	private float                            baseWalkRange = Float.NaN;

	/**
	 * Blocks of pathfinding range kept past a walk's goal: a search circle around a last-known spot grows past it, up to
	 * Keystone's {@code NpcSquad.SEARCH_MAX_RADIUS} (48, private there) when the spot itself is unreachable.
	 */
	static final double WALK_RANGE_MARGIN = 56.0;

	public CopNpc(JavaPlugin plugin, NPC npc, CopTierConfig tierConfig, Map<CopState, CopBehavior> behaviors,
	              Location spawnLocation, CopConfigProvider configProvider) {
		super(plugin, npc, spawnLocation, configProvider, tierConfig.difficulty());
		this.tierConfig   = tierConfig;
		this.behaviors    = behaviors;
		this.combatForced = false;
		this.spawnedAt    = System.currentTimeMillis();
	}

	// ── AbstractNpc contract ─────────────────────────────────────────

	/** {@inheritDoc} With the pathfinding range widened to reach the squad's last-known spot ({@link #coverWalk}). */
	@Override
	public void pursue(LivingEntity target, @Nullable NpcSquad squad, double sightRange) {
		if (squad != null) coverWalk(squad.lastKnownLocation());
		super.pursue(target, squad, sightRange);
	}

	/** {@inheritDoc} With the pathfinding range widened to reach {@code destination} ({@link #coverWalk}). */
	@Override
	public void navigateTo(Location destination) {
		coverWalk(destination);
		super.navigateTo(destination);
	}

	/** {@inheritDoc} Always 0 while {@link #isMounted() mounted}: the horse walks, the rider's own navigator never does. */
	@Override
	public long millisUnreachable() {
		if (mounted) {
			throw new UnsupportedOperationException("TDD stub");
		}
		return super.millisUnreachable();
	}

	/** {@inheritDoc} Never hopeless while {@link #isMounted() mounted}. */
	@Override
	public boolean isNavigationHopeless() {
		if (mounted) {
			throw new UnsupportedOperationException("TDD stub");
		}
		return super.isNavigationHopeless();
	}

	/**
	 * Citizens stops any walk, a path or a planned route leg alike, whose end is farther than the navigator's
	 * pathfinding range on its next tick ({@code CitizensNavigator.run}: {@code STUCK}), and Keystone 1.15.4 hands it
	 * whole legs to a far goal: a hand-off pointman 239 blocks from its lead under {@code default-range-blocks: 100}
	 * logged "route walk failed 2 legs" and stood until the stuck recycle (0.21.1 r6). So the range is set to reach
	 * {@code goal} plus {@link #WALK_RANGE_MARGIN} (both parameter sets, as {@link #applySpeed}), and goes back to the
	 * server's own range for a near goal so the vanilla pathfinder's search stays small.
	 */
	// ponytail: per-NPC range on the goal it walks to; the upstream fix is Keystone capping each walk and route leg
	// inside the navigator's range (docket KS-NP-NEW), after which this goes
	private void coverWalk(@Nullable Location goal) {
		LivingEntity body = getEntity();
		if (goal == null || body == null || goal.getWorld() != body.getWorld()) return;
		var defaults = npc.getNavigator().getDefaultParameters();
		if (Float.isNaN(baseWalkRange)) baseWalkRange = defaults.range();
		float range = (float) Math.max(baseWalkRange, body.getLocation().distance(goal) + WALK_RANGE_MARGIN);
		if (range == defaults.range()) return;
		defaults.range(range);
		npc.getNavigator().getLocalParameters().range(range);
	}

	@Override
	public boolean canUseRangedAttack() {
		return tierConfig.canUseWeapons();
	}

	@Override
	public double getAttackDamage() {
		return tierConfig.damage();
	}

	@Override
	public void equip() {
		if (!isValid()) return;
		Entity entity = npc.getEntity();
		if (!(entity instanceof LivingEntity livingEntity)) return;

		EntityEquipment equipment = livingEntity.getEquipment();
		if (equipment == null) return;

		equipment.setHelmet(tierConfig.helmet());
		equipment.setChestplate(tierConfig.chestplate());
		equipment.setLeggings(tierConfig.leggings());
		equipment.setBoots(tierConfig.boots());

		// The ranged-attack SPI (Bartizan, when installed) manages its own held-item visuals via
		// AbstractNpc#refreshHeldItem — this vanilla-material pool is only the fallback for a cop with no ranged
		// attack assigned (no weapon name pool, or Bartizan absent). CopNpcFactory sets the Bartizan-built weapon
		// item into the main hand right after equip() runs, overriding this fallback (matches CivilianNpcFactory).
		if (!tierConfig.weaponPool().isEmpty()) {
			int index = ThreadLocalRandom.current().nextInt(tierConfig.weaponPool().size());
			equipment.setItemInMainHand(tierConfig.weaponPool().get(index));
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
	 * Transitions the cop to a new AI state, invoking exit/enter callbacks.
	 */
	public void transitionTo(CopState newState) {
		if (currentState == newState) return;
		log.debug("Transitioning cop {}-{} from {} state to {} state.", npc.getName(), npc.getId(),
		          currentState, newState);

		CopBehavior oldBehavior = behaviors.get(currentState);
		if (oldBehavior != null) oldBehavior.onExit(this);

		currentState = newState;

		// care and retreat are fighting-state things: a cop leaving PURSUING/COMBAT (cuffing, walking home) drops care
		// on both sides and its walk to cover; a hop between the two keeps them
		if (newState != CopState.PURSUING && newState != CopState.COMBAT) {
			patient       = null;
			movingToCover = false;
			if (underCare) setUnderCare(false);
		}

		CopBehavior newBehavior = behaviors.get(currentState);
		if (newBehavior == null) return;
		newBehavior.onEnter(this);
	}

	/** Sets the entity-level loadout and applies it to the current entity. */
	public void setLoadout(Consumer<LivingEntity> loadout) {
		this.loadout       = loadout;
		this.loadoutEntity = null;
		refreshLoadout();
	}

	/**
	 * Re-applies the loadout when Citizens has replaced the NPC's entity (a respawn, e.g. on chunk reload — the
	 * name-based skin-fetch respawn is disabled at creation by {@code CitizensNpcs}). The replacement starts at 20 max
	 * health with no armour, weapon or police mark; its current health is carried over from the old entity rather than
	 * refilled to the tier max, so a respawn never heals a damaged cop.
	 */
	public void refreshLoadout() {
		Entity entity = npc.getEntity();
		if (loadout == null || entity == loadoutEntity || !(entity instanceof LivingEntity living)) return;
		Entity previous = loadoutEntity;
		loadoutEntity = entity;
		loadout.accept(living);
		if (previous instanceof LivingEntity old && old.getHealth() > 0) {
			AttributeInstance max = living.getAttribute(XAttribute.MAX_HEALTH.get());
			living.setHealth(max == null ? Math.min(old.getHealth(), living.getHealth())
			                             : Math.min(old.getHealth(), max.getValue()));
		}
	}

	/**
	 * Sets the walking speed to the tier's {@code Speed} times {@code multiplier} (1 = normal, below 1 = the hurt
	 * limp). Both parameter sets: Citizens clones the default ones into the local ones on every new path, and hands
	 * out the default ones as the local ones while the NPC is not navigating.
	 */
	public void applySpeed(double multiplier) {
		float speed = (float) (tierConfig.speed() * multiplier);
		npc.getNavigator().getDefaultParameters().speedModifier(speed);
		npc.getNavigator().getLocalParameters().speedModifier(speed);
		log.debug("Cop {}-{} speed modifier {} (x{}).", npc.getName(), npc.getId(), speed, multiplier);
	}

	/** Marks this cop as being treated or not; it crouches while it is (SneakTrait survives an entity swap). */
	public void setUnderCare(boolean underCare) {
		this.underCare = underCare;
		npc.getOrAddTrait(SneakTrait.class).setSneaking(underCare);
		log.debug("Cop {}-{} under care: {} (sneaking).", npc.getName(), npc.getId(), underCare);
	}

	// ── Cop-specific state machine ────────────────────────────────────────────

	/**
	 * Runs a single AI tick using the current state's behavior.
	 *
	 * @param target the resolved target — may be a {@link Player} (wanted player) or any
	 *        {@link org.bukkit.entity.LivingEntity} (e.g. a wanted hostile civilian). Pass {@code null} when no target is
	 * 		available.
	 */
	public void tick(LivingEntity target) {
		if (!isValid()) {
			markForRemoval();
			return;
		}
		refreshLoadout();

		// Store target so behaviors can access it.
		// PLAYER-type NPC entities pass instanceof Player but must be stored as entity targets —
		// Bukkit.getPlayer(npcUuid) returns null, so targetPlayerId would be unresolvable next tick.
		if (target instanceof Player p && !CitizensAPI.getNPCRegistry().isNPC(p)) {
			setTargetPlayerId(p.getUniqueId());
			setTargetEntity(null);
		} else {
			setTargetEntity(target);
			setTargetPlayerId(null);
		}

		decrementAttackCooldown();
		updateNavigationProgress();

		CopBehavior behavior = behaviors.get(currentState);
		if (behavior == null) return;
		behavior.tick(this);
	}

	// isUsingRangedWeapon() removed — AbstractNpc#isRangedAttacker() (canUseRangedAttack() &&
	// (rangedAttack.isRanged() || isHoldingVanillaRangedWeapon())) reproduces it exactly: canUseRangedAttack()
	// already gates on tierConfig.canUseWeapons(), and rangedAttack.isRanged() replaces the old heldWeapon != null
	// check now that Bartizan owns weapon assignment.

	/**
	 * Attempts to cuff the target player.
	 */
	public boolean attemptCuff(Player player) {
		if (!isValid() || player == null) return false;
		if (!hasLineOfSight(player)) return false;
		return !(distanceTo(player) > tierConfig.cuffRadius());
	}

	/**
	 * The squad to pursue {@code target} with: the group's squad when {@code target} is the group's wanted player,
	 * otherwise the group's shared squad against that target (an attacker, a retarget, a wanted civilian), seeded with
	 * its position when first opened. An entity target, or a player this cop retargeted to, must never feed the
	 * group's last-known position. The previous squad is left whenever the answer changes.
	 */
	public NpcSquad squadFor(LivingEntity target) {
		UUID     id = target.getUniqueId();
		NpcSquad next;
		if (group != null) {
			next = id.equals(group.getTargetPlayerId()) ? group.getSquad() : group.attackerSquad(id, target.getLocation());
			if (next != group.getSquad()) group.getSquad().remove(this);
		} else {
			if (!id.equals(soloTargetId)) {
				soloSquad = new NpcSquad();
				soloSquad.reportSighting(target.getLocation());
				soloTargetId = id;
			}
			next = soloSquad;
		}
		if (lastSquad != null && lastSquad != next) lastSquad.remove(this);
		lastSquad = next;
		return next;
	}

	/** He checks in on the radio from {@code at} at {@code now} (ms) ({@link #getLastReport}). */
	public void stampReport(Location at, long now) {
		lastReport   = at.clone();
		lastReportAt = now;
	}

	/**
	 * Leaves every squad: a cop that stops hunting frees its slot and any route plan it owns. {@code pursue} re-adds it
	 * if it re-engages.
	 */
	public void leaveSquad() {
		if (group != null) {
			group.getSquad().remove(this);
			group.leaveAttackerSquads(this);
		}
		if (lastSquad != null) {
			lastSquad.remove(this);
			lastSquad = null;
		}
	}

	/**
	 * Adds an entity that attacked this cop to the pending attacker queue. Duplicates are removed before insertion so
	 * each entity appears at most once.
	 */
	public void addEntityAttacker(LivingEntity attacker) {
		if (attacker == null) return;
		pendingEntityAttackers.remove(attacker);
		pendingEntityAttackers.addLast(attacker);
	}

	/**
	 * Polls the next live entity attacker from the pending queue, removing dead/invalid entries along the way.
	 *
	 * @return the next valid entity attacker, or {@code null} if the queue is empty
	 */
	public LivingEntity pollNextEntityAttacker() {
		while (!pendingEntityAttackers.isEmpty()) {
			LivingEntity candidate = pendingEntityAttackers.poll();
			if (candidate != null && candidate.isValid() && !candidate.isDead()) return candidate;
		}
		return null;
	}

	@Override
	protected void cleanupTransientState() {
		pendingEntityAttackers.clear();
		CopBehavior behavior = behaviors.get(currentState);
		if (behavior == null) return;
		behavior.onExit(this);
	}
}
