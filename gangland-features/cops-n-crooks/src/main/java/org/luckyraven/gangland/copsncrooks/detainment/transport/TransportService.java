package org.luckyraven.gangland.copsncrooks.detainment.transport;

import lombok.CustomLog;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The escorted walk from a cuff to the station jail (0.22.0 lane transport, P-TRANS-1..6): a driver cop and
 * {@code Escort_Size} escorts lead the prisoner, on a leash, to the nearest station that has a jail. Asked first by
 * {@code TransitService.schedule}; anything that cannot work answers a fallback reason and the shipped timer runs.
 * Legs are memory only. The sync tick runs every 10 ticks on the main thread.
 *
 * @since 0.22.0
 */
@CustomLog
public class TransportService implements BeanLifecycle {

	/** Fallback reasons, as logged ({@code TRANSPORT fallback <p> reason=<r>}). */
	public static final String FALLBACK_DISABLED       = "disabled";
	public static final String FALLBACK_CITIZENS       = "citizens";
	public static final String FALLBACK_NO_STATION     = "no_station";
	public static final String FALLBACK_HUNTER_CAPTURE = "hunter_capture";
	public static final String FALLBACK_NO_SPAWN_SPOT  = "no_spawn_spot";
	public static final String FALLBACK_SPAWN_FAILED   = "spawn_failed";
	public static final String FALLBACK_ALREADY        = "already";

	/** How a leg ended. Only {@link #ARRIVE} and {@link #TIMEOUT} commit, only {@link #RESCUED} releases. */
	public enum End {
		ARRIVE, TIMEOUT, RESCUED, QUIT, CANCEL, RELOAD, SHUTDOWN
	}

	/** The answer to {@link #start}: the leg that began, or why the shipped timer must run instead. */
	public record Outcome(@Nullable TransportLeg leg, @Nullable String fallbackReason) {

		public static Outcome started(TransportLeg leg) {
			return new Outcome(leg, null);
		}

		public static Outcome fallback(String reason) {
			return new Outcome(null, reason);
		}

		public boolean isStarted() {
			return leg != null;
		}
	}

	/**
	 * What the service hands a prisoner to when a leg ends: {@code commit} on arrival and timeout (intake, once),
	 * {@code release} on a rescue, {@code handBack} on a reload (the shipped timer takes the prisoner over).
	 */
	public record Exits(Consumer<Player> commit, BiConsumer<Player, ReleaseReason> release,
	                    Consumer<Player> handBack) {
	}

	public TransportService(JavaPlugin plugin, Supplier<TransportSettings> settings, StationRegistry stations,
	                        CopSpawnManager spawner, NpcMarkManager markManager,
	                        DetainmentRegistry detainmentRegistry, DetainmentService detainmentService,
	                        TransportAlerts alerts, TransportMessages messages, Function<UUID, Player> onlinePlayers,
	                        BooleanSupplier citizensAvailable, LongSupplier clock, Exits exits) {
	}

	/** Starts a leg for a freshly cuffed {@code prisoner}, or says why not. Main thread. */
	public Outcome start(Player prisoner) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Ends the prisoner's leg, if any (idempotent): despawns its cops and runs the exit {@code reason} calls for. */
	public void end(UUID prisonerId, End reason) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public boolean hasLeg(UUID prisonerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public @Nullable TransportLeg legOf(UUID prisonerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The leg cop whose body is {@code entity}: the {@code CopManager.addCopResolver} function. */
	public @Nullable CopNpc legCopOf(@Nullable Entity entity) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A leg cop died (fed by {@code CopDeathEvent}): counts toward the wipe check at once. */
	public void onCopDeath(CopNpc cop) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The 10-tick sync tick: prune, arrival, timeout, leash, walk, alerts. */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onClear() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onShutdown() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
