package org.luckyraven.gangland.copsncrooks.record.recognize;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.bean.BeanLifecycle;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 0.22.0 lane recognized (P-RECOG-1): once a second, a player at zero stars in a district where the record bounty is at
 * least {@code Record.Recognized} is started at one star (cause {@code RECOGNIZED}) by a live cop that sees him.
 *
 * @since 0.22.0
 */
public class RecognitionTick implements BeanLifecycle {

	/** What the pure core decides for one player. */
	public enum Decision {
		RECOGNIZE,
		NONE
	}

	private final JavaPlugin                             plugin;
	private final Supplier<Collection<? extends Player>> players;
	private final UserManager<Player>                    users;
	private final WantedStars                            stars;
	private final CriminalRecord                         record;
	private final RecordSettings.Source                  settings;
	private final RecordMessages                         messages;
	private final PlaceNames                             places;
	private final Supplier<List<CopNpc>>                 cops;
	private final Predicate<UUID>                        held;
	private final LongSupplier                           clock;

	public RecognitionTick(JavaPlugin plugin, Supplier<Collection<? extends Player>> players, UserManager<Player> users,
	                       WantedStars stars, CriminalRecord record, RecordSettings.Source settings,
	                       RecordMessages messages, PlaceNames places, Supplier<List<CopNpc>> cops,
	                       Predicate<UUID> held, LongSupplier clock) {
		this.plugin   = plugin;
		this.players  = players;
		this.users    = users;
		this.stars    = stars;
		this.record   = record;
		this.settings = settings;
		this.messages = messages;
		this.places   = places;
		this.cops     = cops;
		this.held     = held;
		this.clock    = clock;
	}

	/** The pure rule: RECOGNIZE only when every condition holds; a threshold <= 0 or a disabled record never does. */
	public static Decision decide(RecordSettings settings, int stars, long districtBounty, boolean cooling,
	                              boolean seenByCop) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** One pass over every online player (main thread). */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** An arrest (jail intake) starts the cooldown so a released player is not recognized at the jail exit. */
	public void onArrest(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A player left: drop his cooldown. */
	public void forget(UUID playerId) {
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
}
