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
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

@CustomLog
public class K9Controller {

	private final JavaPlugin                         plugin;
	private final Supplier<CopConfigProvider>        provider;
	private final CopSpawnManager                    spawns;
	private final CopManager                         copManager;
	private final CopRadio                           radio;
	private final NpcMarkManager                     marks;
	private final DownedTargetFilter                 downed;
	private final ToIntFunction<Player>              levelOf;
	private final LongSupplier                       clock;
	private final Function<Location, Optional<NPC>>  dogNpcs;
	private final BiFunction<NPC, Location, K9Dog>   dogOf;
	private final Map<UUID, K9Unit>                  units    = new HashMap<>();
	private final Map<UUID, ScentTrail>              trails   = new HashMap<>();
	private final Map<UUID, CopGroup>                dogChase = new HashMap<>();
	private       boolean                            disabled;
	private       boolean                            started;
	private final Map<UUID, Long>                    retryAt  = new HashMap<>();

	K9Controller(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CopRadio radio, NpcMarkManager marks, DownedTargetFilter downed, ToIntFunction<Player> levelOf,
	             LongSupplier clock, Function<Location, Optional<NPC>> dogNpcs, BiFunction<NPC, Location, K9Dog> dogOf) {
		this.plugin     = plugin;
		this.provider   = provider;
		this.copManager = copManager;
		this.radio      = radio;
		this.spawns     = spawns;
		this.marks      = marks;
		this.downed     = downed;
		this.levelOf    = levelOf;
		this.clock      = clock;
		this.dogNpcs    = dogNpcs;
		this.dogOf      = dogOf;
	}

	K9Controller(JavaPlugin plugin, Supplier<CopConfigProvider> provider, CopManager copManager, CopSpawnManager spawns,
	             CopRadio radio, NpcMarkManager marks, DownedTargetFilter downed, ToIntFunction<Player> levelOf,
	             LongSupplier clock, Function<Location, Optional<NPC>> dogNpcs) {
		this(plugin, provider, copManager, spawns, radio, marks, downed, levelOf, clock, dogNpcs,
		     (npc, at) -> new K9Dog(plugin, npc, at, provider.get(), provider.get().getK9Settings(), marks));
	}

	private K9Settings settings() {
		return provider.get().getK9Settings();
	}

	public void tick(Player target, @Nullable CopGroup group) {
		UUID id = target.getUniqueId();
		if (group == null) {
			K9Unit u = units.remove(id);
			if (u != null) u.dog().destroy(marks::removeMark);
			return;
		}
		K9Settings s = settings();
		if (!s.enabled() || disabled) return;
		K9Unit unit = units.get(id);
		if (unit != null) {
			unit.dog().tick();
			unit.dog().refreshBody();
			return;
		}
		long now = clock.getAsLong();
		if (dogChase.get(id) == group || now < retryAt.getOrDefault(id, 0L)) return;
		if (levelOf.applyAsInt(target) < s.minLevel() || target.isInsideVehicle()) return;
		CopNpc handler = null;
		for (CopNpc cop : group.getCops()) {
			if (!cop.isValid()) continue;
			if (cop.getCurrentState() != CopState.PURSUING && cop.getCurrentState() != CopState.COMBAT) continue;
			if (cop.getRole() != null && (cop.getRole().medic() || cop.getRole().commander())) continue;
			if (spawns.watched(cop.getEntity().getLocation())) continue;
			handler = cop;
			break;
		}
		if (handler == null) return;
		Location at = handler.getEntity().getLocation();
		Optional<NPC> made = dogNpcs.apply(at);
		if (made.isEmpty()) {
			log.warn("K9: no wolf body, K9 is off for this run");
			disabled = true;
			return;
		}
		NPC npc = made.get();
		npc.spawn(at);
		if (!npc.isSpawned()) {
			npc.destroy();
			retryAt.put(id, now + 5_000L);
			return;
		}
		K9Dog dog = dogOf.apply(npc, at);
		dog.setTargetFilter(downed);
		units.put(id, new K9Unit(group, handler, dog, now));
		dogChase.put(id, group);
		retryAt.remove(id);
		log.debug("K9 {} state=heel handler={} dog={} at={},{},{}", target.getName(), handler.getNpc().getId(),
		          npc.getId(), at.getBlockX(), at.getBlockY(), at.getBlockZ());
	}

	public void second() {
		long now = clock.getAsLong();
		if (!settings().enabled()) return;
		dogChase.entrySet().removeIf(e -> copManager.groupOf(e.getKey()) != e.getValue());
		for (Player p : plugin.getServer().getOnlinePlayers()) {
			if (copManager.groupOf(p.getUniqueId()) == null) continue;
			trails.computeIfAbsent(p.getUniqueId(), k -> new ScentTrail(settings().scentSeconds()))
			      .sample(p.getLocation(), p.isInWater(), now);
		}
	}

	public void start() {
		if (started) return;
		started = true;
		plugin.getServer().getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
	}

	public void endAll() {
		for (K9Unit u : new ArrayList<>(units.values())) u.dog().destroy(marks::removeMark);
		units.clear();
		trails.clear();
		dogChase.clear();
		retryAt.clear();
	}

	public @Nullable K9Unit unitOfDog(Entity entity) {
		for (K9Unit u : units.values()) {
			if (u.dog().getEntity() == entity) return u;
		}
		return null;
	}

	public boolean isDog(Entity entity) {
		return unitOfDog(entity) != null;
	}

	public boolean isActive(UUID targetId) {
		return units.containsKey(targetId);
	}

	@Nullable K9Unit unitFor(UUID targetId) {
		return units.get(targetId);
	}

	int scentSize(UUID targetId) {
		ScentTrail t = trails.get(targetId);
		return t == null ? 0 : t.size();
	}

	public void onDogHit(K9Unit unit, Player attacker) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void onDogDeath(K9Unit unit, @Nullable Player killer) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
