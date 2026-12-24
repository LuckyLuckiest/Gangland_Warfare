package org.luckyraven.gangland.npcshops.trader;

import com.cryptomorin.xseries.XAttribute;
import lombok.Getter;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.SkinTrait;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.npcshops.ShopNpcs;
import org.luckyraven.gangland.npcshops.trader.trait.TraderTraitProfile;

import java.util.Objects;

public final class TraderNpc {

	public static final String METADATA_TRADER_ID = "gangland.trader.id";

	/** In blocks; the distance at which the game closes a chest the player walked away from. */
	private static final double REACH = 8D;

	@Getter
	private final TraderData data;
	@Getter
	private final NPC        npc;

	public TraderNpc(TraderData data, NPC npc) {
		this.data = data;
		this.npc  = npc;
	}

	public static TraderNpc spawn(TraderData data, TraderTraitProfile trait) {
		String name = data.getDisplayName() != null ? data.getDisplayName() : "Trader";

		NPC npc = CitizensAPI.getNPCRegistry().createNPC(EntityType.PLAYER, name);
		// No name-based Mojang skin fetch: its arrival despawns/respawns the NPC (Skin.applyAndRespawn) into a new
		// entity without the health/gravity/invulnerability set below (same fix as civilians' CitizensNpcs).
		npc.getOrAddTrait(SkinTrait.class).setFetchDefaultSkin(false);
		// Citizens must NOT persist our traders in its own saves.yml — TraderRepository is the sole
		// source of truth. Matches the pattern used for cops in CopNpcFactory.java:81.
		npc.data().setPersistent(NPC.Metadata.SHOULD_SAVE, false);
		npc.data().setPersistent(METADATA_TRADER_ID, data.getId().toString());
		npc.setProtected(trait.invulnerable());

		npc.spawn(data.getSpawnLocation());

		Entity entity = npc.getEntity();
		if (entity instanceof LivingEntity living) {
			living.setInvulnerable(trait.invulnerable());
			living.setGravity(false);

			double            hp   = Math.max(1.0, trait.maxHealth());
			AttributeInstance attr = living.getAttribute(XAttribute.MAX_HEALTH.get());
			if (attr != null) attr.setBaseValue(hp);
			living.setHealth(hp);
		}

		return new TraderNpc(data, npc);
	}

	public void faceLocation(Location target) {
		ShopNpcs.faceLocation(npc, target);
	}

	public void resetPosition() {
		ShopNpcs.resetPosition(npc, data.getSpawnLocation());
	}

	public boolean isAlive() {
		return ShopNpcs.isAlive(npc);
	}

	/** Whether this player can still trade here: both are alive, and he has not walked away. */
	public boolean isInReachOf(Player player) {
		if (player.isDead() || !isAlive()) return false;

		Location here  = npc.getEntity().getLocation();
		Location there = player.getLocation();
		return Objects.equals(here.getWorld(), there.getWorld()) && here.distanceSquared(there) <= REACH * REACH;
	}

	public void destroy() {
		ShopNpcs.destroy(npc);
	}

}
