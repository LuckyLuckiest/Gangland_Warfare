package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.luckyraven.gangland.civilians.npc.FactionSquads;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.keystone.npc.NpcSquad;

import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * The squad of one posse (0.22.0, P-HUNT-2, D-22-60): one {@link NpcSquad} hunting one target, seeded with the last
 * reported spot as a TIP (never as a sighting, R4) before any hunter joins. {@code CivilianService.squadFor} is never
 * used for hunters. It also keeps the give-up clock, because {@code NpcSquad.millisSinceSighting()} is
 * {@code Long.MAX_VALUE} until the first sighting and so cannot time a posse that is still walking to its tip.
 *
 * @since 0.22.0
 */
public final class HunterSquads implements FactionSquads {

	private final UUID         targetId;
	private final Location     tip;
	private final LongSupplier clock;
	private       NpcSquad     squad;
	private       long         lastSightingAt;

	public HunterSquads(UUID targetId, Location tip, LongSupplier clock) {
		this.targetId       = targetId;
		this.tip            = tip;
		this.clock          = clock;
		this.lastSightingAt = clock.getAsLong();
	}

	/** The one squad: created with {@code reportTip(tip)} on first use, so {@code hasFreshSighting()} is false. */
	public NpcSquad squad() {
		if (squad == null) {
			squad = new NpcSquad();
			squad.reportTip(tip);
		}
		return squad;
	}

	/** {@code "hunters:" + targetId}: never empty, so a hunter's squad never merges with a street squad. */
	@Override
	public String scope() {
		return "hunters:" + targetId;
	}

	/** The posse squad, with {@code npc} joined to it; it never reports a sighting from the live position. */
	@Override
	public NpcSquad squadFor(CivilianNpc npc, LivingEntity target) {
		NpcSquad posse = squad();

		npc.joinSquad(posse, targetId);
		return posse;
	}

	/** A hunter saw the target now: the give-up clock restarts. */
	public void noteSighting() {
		lastSightingAt = clock.getAsLong();
	}

	/** Milliseconds since the later of creation and the last {@link #noteSighting()}. */
	public long silentMillis() {
		return clock.getAsLong() - lastSightingAt;
	}

	/** Whether {@link #silentMillis()} is over {@code giveUpMillis}. */
	public boolean gaveUp(long giveUpMillis) {
		return silentMillis() > giveUpMillis;
	}
}
