package org.luckyraven.gangland.copsncrooks.integration.detainment;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventory;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.item.contract.UniqueItemRegistry;
import org.luckyraven.gangland.item.unique.UniqueItem;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.yaml.snakeyaml.external.biz.base64Coder.Base64Coder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@CustomLog
public final class GanglandSeizedInventoryService implements SeizedInventoryService {

	private final IRepository<SeizedInventory> repository;
	private final UniqueItemRegistry           uniqueItems;
	private final Map<UUID, SeizedInventory>   cache = new ConcurrentHashMap<>();
	// Removed rows: Keystone does not order delete(x) after an in-flight async upsert of x, so the row can come back.
	// Each is deleted again on the next sweep (T-1283).
	private final Map<UUID, SeizedInventory>   tombstones = new ConcurrentHashMap<>();
	// T-1282: the release pipeline defers the overflow of a restore until the player stands at the exit.
	private final Set<UUID>                    deferred   = ConcurrentHashMap.newKeySet();
	private final Map<UUID, List<ItemStack>>   stashed    = new ConcurrentHashMap<>();

	public GanglandSeizedInventoryService(IRepository<SeizedInventory> repository, UniqueItemRegistry uniqueItems) {
		this.repository  = repository;
		this.uniqueItems = uniqueItems;
		for (SeizedInventory seized : repository.loadAll()) {
			cache.put(seized.getPlayerId(), seized);
		}
		// Cache is the source of truth; the auto-save sweep re-writes every entry each tick which is idempotent.
		repository.setDataSupplier(this::sweep);
	}

	private Collection<SeizedInventory> sweep() {
		for (Map.Entry<UUID, SeizedInventory> tomb : tombstones.entrySet()) {
			if (cache.containsKey(tomb.getKey())) {
				tombstones.remove(tomb.getKey());
				continue;
			}
			try {
				repository.delete(tomb.getValue());
				tombstones.remove(tomb.getKey());
			} catch (RuntimeException e) {
				log.warn("Seized row of {} could not be re-deleted, retrying on the next sweep: {}",
				         tomb.getKey(), e.getMessage());
			}
		}
		return cache.values();
	}

	private void remove(SeizedInventory seized) {
		try {
			repository.delete(seized);
		} catch (RuntimeException e) {
			log.warn("Seized row of {} could not be deleted, retrying on the next sweep: {}",
			         seized.getPlayerId(), e.getMessage());
		}
		tombstones.put(seized.getPlayerId(), seized);
	}

	@SuppressWarnings("unused")
	public static Player onlinePlayer(UUID playerId) {
		return playerId == null ? null : Bukkit.getPlayer(playerId);
	}

	private static String serialize(ItemStack[] main, ItemStack[] armour, ItemStack offhand) throws Exception {
		try (ByteArrayOutputStream out = new ByteArrayOutputStream();
		     BukkitObjectOutputStream writer = new BukkitObjectOutputStream(out)) {
			writer.writeInt(main.length);
			for (ItemStack item : main) writer.writeObject(item);

			writer.writeInt(armour.length);
			for (ItemStack item : armour) writer.writeObject(item);

			writer.writeObject(offhand);
			writer.flush();
			return Base64Coder.encodeLines(out.toByteArray());
		}
	}

	/**
	 * Decodes the blob without touching the player. Kept separate from {@link #applyInventory} so a corrupt or
	 * version-mismatched payload fails <em>before</em> the cache entry and the database row are dropped.
	 */
	private static Snapshot deserialize(String serialized) throws Exception {
		byte[] bytes = Base64Coder.decodeLines(serialized);
		try (ByteArrayInputStream in = new ByteArrayInputStream(bytes);
		     BukkitObjectInputStream reader = new BukkitObjectInputStream(in)) {
			int         mainSize = reader.readInt();
			ItemStack[] main     = new ItemStack[mainSize];
			for (int i = 0; i < mainSize; i++) main[i] = (ItemStack) reader.readObject();

			int         armourSize = reader.readInt();
			ItemStack[] armour     = new ItemStack[armourSize];
			for (int i = 0; i < armourSize; i++) armour[i] = (ItemStack) reader.readObject();

			ItemStack offhand = (ItemStack) reader.readObject();

			return new Snapshot(main, armour, offhand);
		}
	}

	private static void applyInventory(Player player, Snapshot snapshot) {
		PlayerInventory inventory = player.getInventory();
		inventory.setContents(snapshot.main());
		inventory.setArmorContents(snapshot.armour());
		inventory.setItemInOffHand(snapshot.offhand());
	}

	/**
	 * Whether the restored inventory already holds the registered unique item {@code stack} is. Identity, not
	 * {@code isSimilar}: since Keystone 2.0.0 an old (NBTAPI root) and a new copy of one item are not similar, and the
	 * conversion may move nothing (phase H23, T-24). A stack that is no registered unique item is never a duplicate, and
	 * neither is an {@code Allow_Duplicates} item (a second gasoline can or loot key is the player's to keep).
	 */
	private boolean holdsSameUniqueItem(PlayerInventory inventory, ItemStack stack) {
		UniqueItem item = UniqueItem.identify(uniqueItems, stack);
		if (item == null || item.isAllowDuplicates()) return false;

		for (ItemStack held : inventory.getContents()) {
			if (item.matches(held)) return true;
		}
		return false;
	}

	private void convert(ItemStack[] stacks) {
		for (ItemStack stack : stacks) UniqueItem.convert(uniqueItems, stack);
	}

	@Override
	public Result snapshot(Player player) {
		UUID   id   = player.getUniqueId();
		String name = player.getName();
		if (cache.containsKey(id)) {
			log.error("Seized inventory of {} is still held from an earlier arrest; a new snapshot was refused", name);
			log.debug("SEIZE {} result=held", name);
			return Result.HELD;
		}

		PlayerInventory inventory = player.getInventory();
		ItemStack[]     main      = inventory.getContents();
		ItemStack[]     armour    = inventory.getArmorContents();
		ItemStack       offhand   = inventory.getItemInOffHand();

		String serialized;
		try {
			serialized = serialize(main, armour, offhand);
		} catch (Exception e) {
			log.error("Failed to serialize inventory for {}: {}", player.getName(), e.getMessage());
			log.debug("SEIZE {} result=failed", name);
			return Result.FAILED;
		}

		SeizedInventory entry = new SeizedInventory(id, serialized, System.currentTimeMillis());
		cache.put(id, entry);
		tombstones.remove(id);
		repository.save(entry);
		log.debug("SEIZE {} result=stored", name);
		return Result.STORED;
	}

	@Override
	public boolean restore(Player player) {
		SeizedInventory seized = cache.get(player.getUniqueId());
		String          name   = player.getName();
		if (seized == null) {
			log.debug("RESTORE {} result=none kept=0 dropped=0", name);
			return false;
		}

		// Decode first: a ClassNotFoundException or a serialization-version mismatch must leave the cache entry and
		// the database row intact so the items can still be recovered on a later attempt.
		Snapshot snapshot;
		try {
			snapshot = deserialize(seized.getSerializedContents());
		} catch (Exception e) {
			log.error("Failed to restore seized inventory for {} (kept for retry): {}",
			          name, e.getMessage());
			log.debug("RESTORE {} result=failed kept=0 dropped=0", name);
			return false;
		}

		// Read before the apply: whatever the player holds now was gained in jail. getContents() already covers the
		// armour and the offhand on a real server, so they are not read again.
		PlayerInventory  inventory = player.getInventory();
		List<ItemStack> kept      = new ArrayList<>();
		for (ItemStack stack : inventory.getContents()) {
			if (stack != null && stack.getType() != Material.AIR) kept.add(stack);
		}

		// Convert before the stacks go in, so the result does not rely on getContents() writing through.
		convert(snapshot.main());
		convert(snapshot.armour());
		UniqueItem.convert(uniqueItems, snapshot.offhand());
		applyInventory(player, snapshot);

		int keptCount    = 0;
		int droppedCount = 0;
		for (ItemStack stack : kept) {
			if (holdsSameUniqueItem(inventory, stack)) continue;

			UniqueItem.convert(uniqueItems, stack);
			keptCount++;
			for (ItemStack rest : inventory.addItem(stack.clone()).values()) {
				if (deferred.contains(player.getUniqueId())) {
					stashed.computeIfAbsent(player.getUniqueId(), k -> new ArrayList<>()).add(rest);
					continue;
				}
				if (drop(player, rest)) droppedCount++;
			}
		}
		player.updateInventory();

		cache.remove(player.getUniqueId());
		remove(seized);
		log.debug("RESTORE {} result=restored kept={} dropped={}", name, keptCount, droppedCount);
		return true;
	}

	private static boolean drop(Player player, ItemStack stack) {
		World world = player.getWorld();
		if (world == null) {
			log.warn("{} has no world: {} x{} could not be dropped", player.getName(), stack.getType(),
			         stack.getAmount());
			return false;
		}
		world.dropItemNaturally(player.getLocation(), stack);
		return true;
	}

	@Override
	public void deferOverflow(Player player) {
		deferred.add(player.getUniqueId());
	}

	@Override
	public void dropOverflow(Player player) {
		deferred.remove(player.getUniqueId());
		List<ItemStack> rest = stashed.remove(player.getUniqueId());
		if (rest == null) return;
		for (ItemStack stack : rest) {
			drop(player, stack);
		}
	}

	@Override
	public boolean has(UUID playerId) {
		return cache.containsKey(playerId);
	}

	@Override
	public void clear(UUID playerId) {
		SeizedInventory seized = cache.remove(playerId);
		if (seized != null) remove(seized);
	}

	/**
	 * Utility used by unit tests / admin tooling to coerce into the service without a player handle.
	 */
	@SuppressWarnings("unused")
	public SeizedInventory peek(UUID playerId) {
		return cache.get(playerId);
	}

	/** Decoded inventory contents, held between a successful deserialize and the write onto the player. */
	private record Snapshot(ItemStack[] main, ItemStack[] armour, ItemStack offhand) {
	}
}
