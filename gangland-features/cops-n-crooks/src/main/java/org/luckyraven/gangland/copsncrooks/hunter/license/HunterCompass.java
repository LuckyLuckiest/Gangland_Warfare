package org.luckyraven.gangland.copsncrooks.hunter.license;

import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.item.ItemBuilder;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The tracking compass of a contract (0.22.0, P-LIC-3): a tagged compass whose target is the contract target's
 * {@link LastReported} spot, refreshed every {@code Compass_Update_Seconds}, never his live position. A one-period
 * synchronous timer also expires contracts; the compass goes when the contract ends.
 *
 * @since 0.22.0
 */
@CustomLog
public final class HunterCompass implements BeanLifecycle {

	/** The compass item: how it is made and how it is told from any other compass. */
	public interface Items {

		ItemStack create();

		boolean isCompass(ItemStack item);
	}

	private final JavaPlugin                    plugin;
	private final Supplier<HunterSettings.License> settings;
	private final Contracts                     contracts;
	private final LastReported                  lastReported;
	private final Function<UUID, Player>        onlinePlayers;
	private final HunterMessages                messages;
	private final Items                         items;
	private BukkitTask                          task;

	public HunterCompass(JavaPlugin plugin, Supplier<HunterSettings.License> settings, Contracts contracts,
	                     LastReported lastReported, Function<UUID, Player> onlinePlayers, HunterMessages messages,
	                     Items items) {
		this.plugin        = plugin;
		this.settings      = settings;
		this.contracts     = contracts;
		this.lastReported  = lastReported;
		this.onlinePlayers = onlinePlayers;
		this.messages      = messages;
		this.items         = items;
		contracts.addEndListener(this::onEnded);
	}

	/** The live compass item: an XMaterial.COMPASS named by the module's messages, tagged with a PDC marker. */
	public static Items live(JavaPlugin plugin, HunterMessages messages) {
		NamespacedKey key = new NamespacedKey(plugin, "hunter_compass");
		return new Items() {
			@Override
			public ItemStack create() {
				ItemStack material = XMaterial.COMPASS.parseItem();
				ItemBuilder builder = new ItemBuilder(material != null ? material : new ItemStack(Material.COMPASS));
				builder.setDisplayName(messages.format(HunterMessages.Key.CONTRACT_COMPASS_NAME, Map.of()));
				ItemStack stack = builder.build();
				ItemMeta meta = stack.getItemMeta();
				if (meta != null) {
					meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, 1);
					stack.setItemMeta(meta);
				}
				return stack;
			}

			@Override
			public boolean isCompass(ItemStack item) {
				if (item == null || !item.hasItemMeta()) {
					return false;
				}
				ItemMeta meta = item.getItemMeta();
				return meta != null && meta.getPersistentDataContainer().has(key, PersistentDataType.INTEGER);
			}
		};
	}

	/** Gives the hunter the tagged compass (once) and points it at the target's last reported spot, if any. */
	public void give(Player hunter) {
		boolean carries = false;
		for (ItemStack slot : hunter.getInventory().getContents()) {
			if (slot != null && items.isCompass(slot)) {
				carries = true;
				break;
			}
		}
		if (!carries) {
			for (ItemStack leftover : hunter.getInventory().addItem(items.create()).values()) {
				World world = hunter.getWorld();
				if (world != null) {
					world.dropItemNaturally(hunter.getLocation(), leftover);
				}
			}
		}
		for (Contracts.Contract contract : contracts.all()) {
			if (contract.hunter().equals(hunter.getUniqueId())) {
				point(contract);
			}
		}
	}

	/** Whether the item is a tagged contract compass (the one HunterCompass hands out), as opposed to any other compass. */
	public boolean isContractCompass(ItemStack item) {
		return items.isCompass(item);
	}

	/** Takes every tagged compass out of the hunter's inventory. */
	public void remove(Player hunter) {
		ItemStack[] contents = hunter.getInventory().getContents();
		for (int i = 0; i < contents.length; i++) {
			if (contents[i] != null && items.isCompass(contents[i])) {
				hunter.getInventory().setItem(i, null);
			}
		}
	}

	/** One timer period: expire contracts, then point every hunter's compass at his target's last reported spot. */
	public void tick() {
		contracts.expire();
		for (Contracts.Contract contract : contracts.all()) {
			point(contract);
		}
	}

	/** Points the hunter's compass at the target's last reported spot; never the live position. */
	private void point(Contracts.Contract contract) {
		Player hunter = onlinePlayers.apply(contract.hunter());
		if (hunter == null) {
			return;
		}
		LastReported.Entry entry = lastReported.get(contract.target());
		if (entry == null || entry.location().getWorld() == null) {
			return;
		}
		setLodestone(hunter, entry.location());
	}

	/** Writes the lodestone of every tagged compass the hunter carries (null clears it); never Player.setCompassTarget. */
	private void setLodestone(Player hunter, Location target) {
		ItemStack[] contents = hunter.getInventory().getContents();
		for (int i = 0; i < contents.length; i++) {
			ItemStack slot = contents[i];
			if (slot != null && items.isCompass(slot) && slot.getItemMeta() instanceof CompassMeta compassMeta) {
				compassMeta.setLodestone(target);
				compassMeta.setLodestoneTracked(false);
				slot.setItemMeta(compassMeta);
				hunter.getInventory().setItem(i, slot);
			}
		}
	}

	/** A contract ended: the compass goes; EXPIRED and the other endings say so, CAPTURED stays quiet. */
	private void onEnded(Contracts.Contract contract, Contracts.End reason) {
		Player hunter = onlinePlayers.apply(contract.hunter());
		if (hunter == null) {
			return;
		}
		setLodestone(hunter, null);
		remove(hunter);
		if (reason == Contracts.End.CAPTURED) {
			return;
		}
		HunterMessages.Key key = reason == Contracts.End.EXPIRED
		                         ? HunterMessages.Key.CONTRACT_EXPIRED
		                         : HunterMessages.Key.CONTRACT_ENDED;
		hunter.sendMessage(messages.format(key, Map.of("player", targetName(contract.target()))));
	}

	/** The target's name for the end line: online first, else the offline record, '?' when neither has one. */
	private String targetName(UUID id) {
		Player online = onlinePlayers.apply(id);
		String name = online != null ? online.getName() : Bukkit.getOfflinePlayer(id).getName();
		return name == null ? "?" : name;
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		onClear();
		long period = Math.max(1, settings.get().compassUpdateSeconds()) * 20L;
		task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, period, period);
	}

	@Override
	public void onClear() {
		if (task != null) {
			task.cancel();
			task = null;
		}
	}
}
