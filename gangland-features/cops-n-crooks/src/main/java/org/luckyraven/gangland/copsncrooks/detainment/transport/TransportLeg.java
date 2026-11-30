package org.luckyraven.gangland.copsncrooks.detainment.transport;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.station.Station;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One running transport (0.22.0 lane transport): the prisoner, the transport officer (driver), the escorts and the
 * station they walk to. Memory only (P-TRANS-6).
 *
 * @since 0.22.0
 */
@Getter
public class TransportLeg {

	private final UUID         prisonerId;
	private final CopNpc       driver;
	private final List<CopNpc> escorts;
	private final Station      station;
	/** Clock ms the leg started at. */
	private final long         startedAt;
	/** Clock ms the gang alert last went out; 0 before the first. */
	@Setter
	private       long         lastAlertAt;
	/** Whether the lead is walking to the prisoner before any leash (0.23.1 P-TRN-1). */
	@Getter(AccessLevel.NONE)
	private       boolean      pickingUp;
	/** Body uuid of each leg cop, recorded at construction so a dying cop still resolves once its body is gone. */
	@Getter(AccessLevel.NONE)
	private final Map<CopNpc, UUID>  bodyIds = new IdentityHashMap<>();
	/** Cops whose death event has fired (identity, not equals). */
	@Getter(AccessLevel.NONE)
	private final Set<CopNpc>        dead    = Collections.newSetFromMap(new IdentityHashMap<>());

	public TransportLeg(UUID prisonerId, CopNpc driver, List<CopNpc> escorts, Station station, long startedAt) {
		this.prisonerId = prisonerId;
		this.driver     = driver;
		this.escorts    = escorts;
		this.station    = station;
		this.startedAt  = startedAt;

		for (CopNpc cop : cops()) {
			Entity body = cop.getEntity();
			bodyIds.put(cop, body == null ? null : body.getUniqueId());
		}
	}

	/** Whether the lead is still walking to the prisoner (0.23.1 P-TRN-1). Off by default, so a 0.22.0 leg is unchanged. */
	public boolean isPickingUp() {
		return pickingUp;
	}

	/** Opens the pickup phase (0.23.1 P-TRN-1). */
	public void beginPickup() {
		pickingUp = true;
	}

	/** Closes the pickup phase (0.23.1 P-TRN-1). */
	public void endPickup() {
		pickingUp = false;
	}

	/** The driver first, then the escorts. */
	public List<CopNpc> cops() {
		List<CopNpc> all = new ArrayList<>(escorts.size() + 1);
		all.add(driver);
		all.addAll(escorts);
		return all;
	}

	/** Records a death the cop's own validity may not show yet (a {@code CopDeathEvent} fires before the body is gone). */
	public void markDead(CopNpc cop) {
		dead.add(cop);
	}

	/** The cops neither {@link #markDead marked dead} nor invalid, in {@link #cops()} order. */
	public List<CopNpc> liveCops() {
		List<CopNpc> live = new ArrayList<>();
		for (CopNpc cop : cops()) {
			if (!dead.contains(cop) && cop.isValid()) {
				live.add(cop);
			}
		}
		return live;
	}

	/** The driver while he lives, else the first live escort, else {@code null}: the cop the prisoner is led by. */
	public @Nullable CopNpc lead() {
		List<CopNpc> live = liveCops();
		return live.isEmpty() ? null : live.get(0);
	}

	/** Whether the driver and every escort are dead. */
	public boolean wiped() {
		return liveCops().isEmpty();
	}

	/** The leg cop whose body is {@code entity} (by identity or by the body id recorded at the start), else {@code null}. */
	public @Nullable CopNpc copOf(@Nullable Entity entity) {
		if (entity == null) {
			return null;
		}

		UUID id = entity.getUniqueId();
		for (CopNpc cop : cops()) {
			Entity body = cop.getEntity();
			if (body == entity) {
				return cop;
			}
			if (id == null) {
				continue;
			}
			if (id.equals(bodyIds.get(cop)) || (body != null && id.equals(body.getUniqueId()))) {
				return cop;
			}
		}
		return null;
	}
}
