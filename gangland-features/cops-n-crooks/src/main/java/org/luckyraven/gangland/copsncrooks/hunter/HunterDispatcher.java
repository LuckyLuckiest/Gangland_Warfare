package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.gangland.civilians.npc.spawn.CivilianSpawnManager;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.wanted.escape.PostEscapeSearch;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.Collection;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 0.22.0 NPC bounty hunters (P-HUNT-1..8): a one-second synchronous tick that sends a posse of hunters after an online
 * player with a big bounty and no stars, walks it to the last reported spot, switches a hunter to combat only once it
 * sees the mark, and ends the posse (capture, death, give-up, stand-down, quit, wiped) with a fixed cooldown.
 * <p>Spike result (CivilianCombatBehavior:91): a tip-only squad reads {@code millisSinceSighting() == Long.MAX_VALUE},
 * so a hunter put into COMBAT without a sighting would drop to IDLE on its first tick. The dispatcher therefore drives
 * the walk itself ({@code navigateTo(tip)}) and enters COMBAT only after {@code canSee}.
 *
 * @since 0.22.0
 */
public final class HunterDispatcher implements BeanLifecycle {

	/** Why a posse ended; the {@code reason=} of the {@code HUNTERS end} log line. */
	public enum End {
		CAPTURE,
		DEATH,
		GAVE_UP,
		STOOD_DOWN,
		QUIT,
		WIPED
	}

	/** The outside world of the tick, injectable so tests need no server. */
	public record Hooks(LongSupplier clock, BooleanSupplier citizens, Supplier<Collection<? extends Player>> online,
	                    BiConsumer<Player, String> tell, Consumer<String> debug) {

		/** Real clock, NpcSupport.available(), Bukkit.getOnlinePlayers(), chat and the module's DEBUG log. */
		public static Hooks live() {
			throw new UnsupportedOperationException("TDD stub");
		}
	}

	public HunterDispatcher(JavaPlugin plugin, Supplier<HunterSettings> settings, LastReported lastReported,
	                        WantedClearContract wanted, PostEscapeSearch search, DetainmentService detainment,
	                        UserManager<Player> users, HunterSpawnLocator locator, CivilianSpawnManager spawner,
	                        NpcMarkManager markManager, HunterMessages messages, Hooks hooks) {
	}

	/** The one-second tick: evaluates P-HUNT-1 per online player, steers live posses, retires ended ones. */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * {@code /glw hunter send}: a tier-1 sized posse now, ignoring cooldown, tier, heat and stars; still needs Citizens
	 * and a spawn spot, and uses the player's own location as the tip when none was reported.
	 *
	 * @return whether a posse went out
	 */
	public boolean dispatchNow(Player target) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The nearest living member of the target's posse within Capture_Radius of him; null when none. */
	@Nullable
	public CivilianNpc captor(Player target) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Ends the posse for the reason: message, log, cooldown, hunters retire or despawn. No posse: no-op. */
	public void end(UUID targetId, End reason) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A hunter died or was removed; when it was the last one of its posse the posse ends WIPED. */
	public void onHunterDeath(CivilianNpc hunter) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The attacker damaged a hunter: that hunter may now fight back against it. */
	public void onHunterDamaged(Entity hunterEntity, Entity attacker) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Whether the target has a posse out. */
	public boolean hasPosse(UUID targetId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Starts the one-second SYNC tick timer (a reload starts it again after {@link #onPreClear()} cancelled it). */
	@Override
	public void onInitialize(boolean firstLoad) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onShutdown() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
