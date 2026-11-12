package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import lombok.CustomLog;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.civilians.npc.combat.DownedTargetFilter;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Owns every {@link K9Unit}: spawns the pair, drives the dog on the AI tick, runs the 1 Hz scent/check/sweep task and
 * the worried fan-out. Not a bean in this lane (k9-bind wires it). DESIGN-k9-carrier 2.3/2.4. @since 0.23.0
 */
@CustomLog
public class K9Controller {

	/**
	 * Adds one seam to the brief's constructor: {@code dogOf} wraps the spawned body in the {@link K9Dog}, so tests can
	 * hand the controller a mocked dog. The body itself ({@code dogNpcs}) is injected because Keystone 1.17.0's bodies
	 * are not used in this lane.
	 */
	K9Controller(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CopRadio radio, NpcMarkManager marks, DownedTargetFilter downed, ToIntFunction<Player> levelOf,
	             LongSupplier clock, Function<Location, Optional<NPC>> dogNpcs, BiFunction<NPC, Location, K9Dog> dogOf) {
		// TDD stub: nothing kept yet
	}

	/**
	 * The brief's package-private constructor (design parameters plus {@code dogNpcs}, D-23-08): wraps each created body in
	 * a real {@link K9Dog}. k9-bind adds the design's public constructor on top of it.
	 */
	K9Controller(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CopRadio radio, NpcMarkManager marks, DownedTargetFilter downed, ToIntFunction<Player> levelOf,
	             LongSupplier clock, Function<Location, Optional<NPC>> dogNpcs) {
		this(plugin, provider, copManager, spawns, radio, marks, downed, levelOf, clock, dogNpcs,
		     (npc, at) -> new K9Dog(plugin, npc, at, provider.get(), provider.get().getK9Settings(), marks));
	}

	/** AI-tick hook body ({@code addAiTickHook(k9::tick)}). */
	public void tick(Player target, @Nullable CopGroup group) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** 1 Hz body: scent samples, due checks, the orphan sweep. */
	public void second() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Schedules {@link #second()} every 20 ticks once; a second call is a no-op. */
	public void start() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Shutdown hook: destroys every dog, drops units and trails; the 1 Hz task keeps running. */
	public void endAll() {
		throw new UnsupportedOperationException("TDD stub");
	}

	public @Nullable K9Unit unitOfDog(Entity entity) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Whether {@code entity} is a K9 dog (the police-unit registry predicate). */
	public boolean isDog(Entity entity) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public boolean isActive(UUID targetId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The pair hunting {@code targetId}, {@code null} when none (test seam). */
	@Nullable K9Unit unitFor(UUID targetId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** How many scent samples {@code targetId}'s trail holds, 0 when there is none (test seam). */
	int scentSize(UUID targetId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void onDogHit(K9Unit unit, Player attacker) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void onDogDeath(K9Unit unit, @Nullable Player killer) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
