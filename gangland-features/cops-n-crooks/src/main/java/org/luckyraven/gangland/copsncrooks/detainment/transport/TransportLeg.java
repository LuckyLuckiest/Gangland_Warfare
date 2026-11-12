package org.luckyraven.gangland.copsncrooks.detainment.transport;

import lombok.Getter;
import lombok.Setter;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.station.Station;

import java.util.List;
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

	public TransportLeg(UUID prisonerId, CopNpc driver, List<CopNpc> escorts, Station station, long startedAt) {
		this.prisonerId = prisonerId;
		this.driver     = driver;
		this.escorts    = escorts;
		this.station    = station;
		this.startedAt  = startedAt;
	}

	/** The driver first, then the escorts. */
	public List<CopNpc> cops() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Records a death the cop's own validity may not show yet (a {@code CopDeathEvent} fires before the body is gone). */
	public void markDead(CopNpc cop) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The cops neither {@link #markDead marked dead} nor invalid, in {@link #cops()} order. */
	public List<CopNpc> liveCops() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The driver while he lives, else the first live escort, else {@code null}: the cop the prisoner is led by. */
	public @Nullable CopNpc lead() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Whether the driver and every escort are dead. */
	public boolean wiped() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The leg cop whose body is {@code entity} (by identity or by the body id recorded at the start), else {@code null}. */
	public @Nullable CopNpc copOf(@Nullable Entity entity) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
