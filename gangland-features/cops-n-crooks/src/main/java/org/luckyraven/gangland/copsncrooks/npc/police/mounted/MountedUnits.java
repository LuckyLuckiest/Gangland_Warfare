package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import lombok.CustomLog;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.npc.NpcSupport;

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Mounted units (0.23.0, DESIGN-k9-carrier section 3): ring-dispatched cops in open country ride Citizens horses,
 * a rider knocked off frees a vanilla horse that is a {@code Horse_Theft} for whoever rides it. An AI-tick hook
 * ({@link #tick}) converts, drives and cleans up; a 1 Hz sweep ({@link #start}) owns rider death and the freed horses.
 *
 * <p>Seams (every Bukkit/Citizens static goes through one): {@code horseNpcs} makes the HORSE body
 * ({@code NpcSupport.create(HORSE, "Police Horse")}, creates only), {@code mounter}/{@code dismounter} are
 * {@code NpcSupport.mount/dismount}, {@code horseOf} wraps a spawned body in a {@link CopHorse}, {@code turfClaimed}
 * is "a turf claims this spot", {@code rng} is the knock-off roll. @since 0.23.0
 */
@CustomLog
public class MountedUnits {

	private final JavaPlugin                        plugin;
	private final Supplier<CopConfigProvider>       provider;
	private final CopManager                        copManager;
	private final CopSpawnManager                   spawns;
	private final CrimeService                      crimes;
	private final ToIntFunction<Player>             levelOf;
	private final Predicate<Location>               turfClaimed;
	private final LongSupplier                      clock;
	private final DoubleSupplier                    rng;
	private final Supplier<Optional<NPC>>           horseNpcs;
	private final BiPredicate<NPC, NPC>             mounter;
	private final Consumer<NPC>                     dismounter;
	private final BiFunction<NPC, Location, CopHorse> horseOf;

	MountedUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CrimeService crimes, ToIntFunction<Player> levelOf, Predicate<Location> turfClaimed, LongSupplier clock,
	             DoubleSupplier rng, Supplier<Optional<NPC>> horseNpcs, BiPredicate<NPC, NPC> mounter,
	             Consumer<NPC> dismounter, BiFunction<NPC, Location, CopHorse> horseOf) {
		this.plugin      = plugin;
		this.provider    = provider;
		this.copManager  = copManager;
		this.spawns      = spawns;
		this.crimes      = crimes;
		this.levelOf     = levelOf;
		this.turfClaimed = turfClaimed;
		this.clock       = clock;
		this.rng         = rng;
		this.horseNpcs   = horseNpcs;
		this.mounter     = mounter;
		this.dismounter  = dismounter;
		this.horseOf     = horseOf;
	}

	public MountedUnits(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager,
	                    CopSpawnManager spawns, CrimeService crimes, ToIntFunction<Player> levelOf,
	                    Predicate<Location> turfClaimed, LongSupplier clock) {
		this(plugin, provider, copManager, spawns, crimes, levelOf, turfClaimed, clock,
		     () -> ThreadLocalRandom.current().nextDouble(), () -> NpcSupport.create(EntityType.HORSE, "Police Horse"),
		     NpcSupport::mount, NpcSupport::dismount,
		     (npc, at) -> new CopHorse(plugin, npc, at, provider.get(), provider.get().getMountedSettings()));
	}

	/** AI-tick hook, after the cops ticked: converts qualifying ring cops, drives and cleans up this target's riders. */
	public void tick(Player target, @Nullable CopGroup group) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** {@code CopManager.addCopAttackedHook}: a player hit a cop; a rider is knocked off at {@code Knock_Off_Chance}. */
	public void onRiderHit(CopNpc cop, Player attacker) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * A cop died ({@code CopDeathEvent}, silent or announced): a tracked rider is knocked off and his horse freed; an
	 * untracked cop, or a second signal for the same rider, does nothing. Death is signalled, never inferred from an
	 * invalid body ({@code CopGroup.release} despawns living cops).
	 */
	public void onRiderDeath(CopNpc cop) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Starts the 1 Hz sweep (rider death, freed-horse theft and expiry); idempotent. */
	public void start() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Shutdown hook: every horse NPC destroyed (rider dismounted first), untaken freed horses removed. */
	public void endAll() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
