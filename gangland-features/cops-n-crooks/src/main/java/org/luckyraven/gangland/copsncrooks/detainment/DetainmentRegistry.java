package org.luckyraven.gangland.copsncrooks.detainment;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class DetainmentRegistry implements BeanLifecycle {

	private final IRepository<DetainedPlayer> detainmentRepository;
	private final JailRegistry                jailRegistry;

	@Getter
	private final Map<UUID, DetainedPlayer> detainedPlayers;

	public DetainmentRegistry(IRepository<DetainedPlayer> detainmentRepository, JailRegistry jailRegistry) {
		this.detainmentRepository = detainmentRepository;
		this.jailRegistry         = jailRegistry;
		this.detainedPlayers      = new ConcurrentHashMap<>();

		// Set the data supplier so the repository can save the current state
		detainmentRepository.setDataSupplier(detainedPlayers::values);
	}

	public DetainmentState getState(UUID playerId) {
		DetainedPlayer detainedPlayer = detainedPlayers.get(playerId);
		return detainedPlayer == null ? DetainmentState.NORMAL : detainedPlayer.getState();
	}

	public Map<UUID, DetainmentState> getStates() {
		Map<UUID, DetainmentState> states = new HashMap<>();

		for (DetainedPlayer detainedPlayer : detainedPlayers.values()) {
			states.put(detainedPlayer.getPlayerId(), detainedPlayer.getState());
		}

		return states;
	}

	public void setState(UUID playerId, DetainmentState state) {
		setState(playerId, state, null);
	}

	/**
	 * 0.21.0: records the arrest origin in the same save that creates or moves the row. A null origin leaves an existing
	 * origin alone.
	 */
	public void setState(UUID playerId, DetainmentState state, @Nullable ArrestOrigin origin) {
		if (state == DetainmentState.NORMAL) {
			DetainedPlayer removed = detainedPlayers.remove(playerId);
			if (removed != null) {
				detainmentRepository.delete(removed);
			}
			return;
		}

		DetainedPlayer detainedPlayer = detainedPlayers.get(playerId);

		Integer resolvedJailId = resolveJailId(playerId);
		if (detainedPlayer == null) {
			Integer jailId = state == DetainmentState.JAILED ? resolvedJailId : null;

			detainedPlayer = new DetainedPlayer(playerId, jailId, state);
			if (origin != null) detainedPlayer.setOrigin(origin);

			detainedPlayers.put(playerId, detainedPlayer);
			detainmentRepository.save(detainedPlayer);
			return;
		}

		if (state == DetainmentState.JAILED && detainedPlayer.getJailId() == null) {
			detainedPlayer.setJailId(resolvedJailId);
		}

		if (origin != null) detainedPlayer.setOrigin(origin);
		detainedPlayer.setState(state);
		detainmentRepository.save(detainedPlayer);
	}

	/**
	 * 0.22.0: records (or clears, with null) the licensed bounty hunter who captured {@code playerId}, in one save. A
	 * player with no detainment row is left alone.
	 *
	 * @since 0.22.0
	 */
	public void setCaptor(UUID playerId, @Nullable UUID captor) {
		DetainedPlayer detainedPlayer = detainedPlayers.get(playerId);
		if (detainedPlayer == null) return;
		detainedPlayer.setCaptor(captor);
		detainmentRepository.save(detainedPlayer);
	}

	@Nullable
	public Jail findEmptyJail() {
		for (Jail jail : jailRegistry.getCells()) {
			if (jail.getJailedPlayersId().size() >= jail.getMaxCapacity()) continue;

			return jail;
		}
		return null;
	}

	public boolean isDetained(UUID playerId) {
		return getState(playerId) != DetainmentState.NORMAL;
	}

	/**
	 * Save all detainment data to database
	 */
	public void saveAll() {
		detainmentRepository.saveAllFromMemory();
	}

	/**
	 * Persists a single {@link DetainedPlayer} row immediately. Used after mutating timer / snapshot fields outside of
	 * {@link #setState} so a crash between mutations and the next auto-save doesn't lose the value.
	 */
	public void save(DetainedPlayer detainedPlayer) {
		if (detainedPlayer == null) return;
		detainmentRepository.save(detainedPlayer);
	}

	/**
	 * Reloads detainment data from the database, clearing the current in-memory state first.
	 */
	public void reload() {
		detainedPlayers.clear();
		loadDetainedPlayers();
	}

	@Override
	public void onClear() {
		detainedPlayers.clear();
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		loadDetainedPlayers();
	}

	/**
	 * Resolves the jail ID for a player transitioning to the JAILED state. First checks if {@link JailRegistry} has
	 * already assigned them to a specific jail (via {@link DetainmentService#jail}), then falls back to the first
	 * available jail.
	 */
	@Nullable
	private Integer resolveJailId(UUID playerId) {
		Integer assigned = jailRegistry.getJailIdForPlayer(playerId);
		if (assigned != null) return assigned;

		Jail emptyJail = findEmptyJail();
		return emptyJail == null ? null : emptyJail.getId();
	}

	private void loadDetainedPlayers() {
		for (DetainedPlayer detainedPlayer : detainmentRepository.loadAll()) {
			detainedPlayers.put(detainedPlayer.getPlayerId(), detainedPlayer);
		}
	}
}