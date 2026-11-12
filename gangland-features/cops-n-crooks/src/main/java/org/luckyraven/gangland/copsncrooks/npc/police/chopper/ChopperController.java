package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import lombok.CustomLog;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.crime.CrimeService;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Police chopper logic (0.23.0, P-CH-1..P-CH-10): launches up to two bodies per chase through an injected launcher,
 * lights a suspect standing under open sky, counts player hits to a crash, and removes everything on every exit path.
 * The body is reached only through {@link ChopperBody}. Main thread only (the cop AI tick and the controller's own
 * 1 Hz sweep); every time comes from the {@link LongSupplier}.
 *
 * @since 0.23.0
 */
@CustomLog
public class ChopperController {

	private final JavaPlugin                                                                  plugin;
	private final Supplier<CopConfigProvider>                                                 provider;
	private final CopManager                                                                  copManager;
	private final CopRadio                                                                    radio;
	private final ChaseArcs                                                                   chaseArcs;
	private final CrimeService                                                                crimeService;
	private final WantedMessages                                                              messages;
	private final ToIntFunction<Player>                                                       levelOf;
	private final LongSupplier                                                                clock;
	private final BiFunction<Location, Supplier<@Nullable Location>, Optional<ChopperBody>> launcher;

	private @Nullable BukkitTask task;

	/**
	 * @param launcher builds a body at the centre; the supplier is its anchor (the squad's last-known location, null in
	 *                 another world); empty when the body cannot be placed (the controller retries next tick)
	 */
	public ChopperController(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                         CopRadio radio, ChaseArcs chaseArcs, CrimeService crimeService, WantedMessages messages,
	                         ToIntFunction<Player> levelOf, LongSupplier clock,
	                         BiFunction<Location, Supplier<@Nullable Location>, Optional<ChopperBody>> launcher) {
		this.plugin       = plugin;
		this.provider     = provider;
		this.copManager   = copManager;
		this.radio        = radio;
		this.chaseArcs    = chaseArcs;
		this.crimeService = crimeService;
		this.messages     = messages;
		this.levelOf      = levelOf;
		this.clock        = clock;
		this.launcher     = launcher;
	}

	/** True when {@code player} stands within {@code beamRadius} (horizontal) of the chopper with nothing solid straight above him. */
	public static boolean lit(Player player, Location chopper, double beamRadius) {
		Location eye   = player.getEyeLocation();
		World    world = eye.getWorld();
		if (world == null || !world.equals(chopper.getWorld())) {
			return false;
		}

		double dx = chopper.getX() - eye.getX();
		double dz = chopper.getZ() - eye.getZ();
		if (dx * dx + dz * dz > beamRadius * beamRadius) {
			return false;
		}

		double rise = chopper.getY() - eye.getY();
		if (rise <= 0) {
			return false;
		}

		// Fluids and passable blocks (grass, torches) never block the spotlight; only a solid block does.
		return world.rayTraceBlocks(eye, new Vector(0, 1, 0), rise, FluidCollisionMode.NEVER, true) == null;
	}

	/** Cop AI tick hook: launch, slot upkeep and the spotlight for one target. A null group or a disabled chopper stands down. */
	public void tick(Player target, @Nullable CopGroup group) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A player hit {@code bodyId} (vanilla damage on a part); NPC shooters, unknown and crashing bodies are ignored. */
	public void onHit(Player shooter, UUID bodyId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A gun shot: counts one hit on the nearest live body the eye ray reaches with no block in between. */
	public void onShot(Player shooter, Location eye, Vector dir) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Starts the 1 Hz sweep (idempotent); the task is never cancelled. */
	public void start() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The 1 Hz sweep: stands down chases whose target went offline or lost the group, crash timeouts, position lines. */
	void sweep() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Removes every body, clears every owned glow, drops all state; the sweep task keeps running. */
	public void endAll() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Removes {@code target}'s bodies, clears the glow the chopper set and drops the chase. */
	public void standDown(Player target) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Clears the owned glow (it persists in player data otherwise), then {@link #standDown(Player)}. */
	public void onQuit(Player player) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Locations of the live, non-crashing bodies of {@code playerId}'s chase (the scanner map source). */
	public List<Location> locationsOf(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
