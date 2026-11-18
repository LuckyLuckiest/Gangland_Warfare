package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.vehicle.NpcCars;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Police cars (0.23.1, DESIGN-police-cars section 4), shaped like {@code MountedUnits}: a pursuing cop who sees a
 * wanted player driving a gadget car is put in a police car that follows the suspect's tyre trail. TDD skeleton:
 * every behaviour throws until the green chunks land. The ONLY constructor is public (the T-1055 lesson).
 *
 * @since 0.23.1
 */
@CustomLog
public class PoliceCarUnits {

	/** The owner id every police car is spawned for (a non-null owner refuses a player). */
	public static final UUID POLICE = UUID.nameUUIDFromBytes("gangland:police-car".getBytes(StandardCharsets.UTF_8));

	private final JavaPlugin                      plugin;
	private final Supplier<CopConfigProvider>     provider;
	private final CopManager                      copManager;
	private final CopSpawnManager                 spawns;
	private final ToIntFunction<Player>           levelOf;
	private final LongSupplier                    clock;
	private final Supplier<Optional<NpcCars>>     cars;
	private final Predicate<CopNpc>               handlerOf;
	private final Predicate<CopNpc>               horseOf;

	public PoliceCarUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                      CopSpawnManager spawns, ToIntFunction<Player> levelOf, LongSupplier clock,
	                      Supplier<Optional<NpcCars>> cars, Predicate<CopNpc> handlerOf, Predicate<CopNpc> horseOf) {
		this.plugin     = plugin;
		this.provider   = provider;
		this.copManager = copManager;
		this.spawns     = spawns;
		this.levelOf    = levelOf;
		this.clock      = clock;
		this.cars       = cars;
		this.handlerOf  = handlerOf;
		this.horseOf    = horseOf;
	}

	/** AI-tick hook, after the cops ticked: converts, drives and cleans up this target's police cars. */
	public void tick(Player target, @Nullable CopGroup group) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@code CarMoveEvent}: samples the suspect's tyre trail while he has a cop group. */
	public void onCarMove(Player driver, Location to) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@code CopDeathEvent}: a driver or waiting cop died; this lane only cleans up (police-cars-wait frees the car). */
	public void onDriverDeath(CopNpc cop) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Quit: drops the player's trail. */
	public void forget(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Starts the 1 Hz sweep; idempotent. */
	public void start() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Shutdown/reload hook: every car removed, state cleared; the sweep task keeps running. */
	public void endAll() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
