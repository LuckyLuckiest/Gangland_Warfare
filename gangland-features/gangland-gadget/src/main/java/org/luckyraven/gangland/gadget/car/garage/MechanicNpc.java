package org.luckyraven.gangland.gadget.car.garage;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.npc.GanglandNpcMetadata;
import org.luckyraven.keystone.npc.NpcSupport;

/**
 * One mechanic's Citizens NPC. The only class of {@link GarageMechanics} that names a Citizens type, so the bean loads
 * on a server without Citizens.
 */
final class MechanicNpc {

	private final NPC npc;

	private MechanicNpc(NPC npc) {
		this.npc = npc;
	}

	/**
	 * Spawns a mechanic; Citizens holds him back until the chunk is loaded. {@code null} without Citizens. His body is
	 * made invulnerable by {@code MechanicListener}, because Citizens makes a new one each time the chunk loads.
	 */
	static @Nullable MechanicNpc spawn(int garageId, String name, Location spot) {
		NPC npc = NpcSupport.create(EntityType.PLAYER, name).orElse(null);
		if (npc == null) return null;

		// both before the spawn: the cop module takes protection off an NPC it does not know as he spawns
		npc.data().setPersistent(GanglandNpcMetadata.MECHANIC_ID, garageId);
		npc.setProtected(true);
		npc.spawn(spot);
		return new MechanicNpc(npc);
	}

	void destroy() {
		if (npc.isSpawned()) npc.despawn();
		npc.destroy();
	}

}
