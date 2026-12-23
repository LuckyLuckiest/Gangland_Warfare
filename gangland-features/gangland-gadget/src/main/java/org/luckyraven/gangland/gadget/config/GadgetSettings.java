package org.luckyraven.gangland.gadget.config;

import com.cryptomorin.xseries.XSound;
import lombok.CustomLog;
import lombok.Getter;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.file.configuration.MovedSetting;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.PaletteColor;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileInitializer;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.sound.SoundEffect;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@link GadgetPhysicsConfig} backed by the module's own {@code gadget/gadget_settings.yml} (settings ownership,
 * 0.15.1). Values are parsed once per load/reload in {@link #initialize()}; a customised {@code settings.yml}
 * {@code Gadgets.*} value still wins for one release through {@link MovedSetting}.
 */
@CustomLog
public class GadgetSettings implements GadgetPhysicsConfig, FileInitializer {

	private static final SoundEffect DAMAGED_SOUND = new SoundEffect(SoundEffect.SoundType.VANILLA,
	                                                                 "ENTITY_ZOMBIE_ATTACK_IRON_DOOR", 0.6f, 0.7f);
	private static final SoundEffect BURST_SOUND   = new SoundEffect(SoundEffect.SoundType.VANILLA,
	                                                                 "ENTITY_FIREWORK_ROCKET_LARGE_BLAST", 1.5f, 1.2f);

	private static final List<String> CAR_PRICE_KEYS = List.of("Repaint", "Repair_Per_Point", "Tyre");

	private final FileHandler fileHandler;
	private final FileManager fileManager;

	@Getter
	private int    jetpackThrustRampTicks = 20;
	@Getter
	private double jetpackDescentAccel    = 0.022;
	@Getter
	private double jetpackMaxDescentSpeed = -0.5;
	@Getter
	private double jetpackHorizInfluence  = 0.03;
	@Getter
	private double jetpackMaxHorizSpeed   = 0.25;
	@Getter
	private double carReverseSpeedRatio   = 0.5;
	@Getter
	private double carHardBrakeMultiplier = 3.0;
	@Getter
	private int    carFuelConsumePerTick  = 1;
	@Getter
	private double npcCornerSpeed         = 0.3;
	@Getter
	private double npcCornerAngle         = 45.0;
	@Getter
	private int    carTyreShotsToBurst    = 2;
	@Getter
	private int    carTyreShotGapTicks    = 4;
	@Getter
	private int    carTyreLeakSeconds     = 60;
	@Getter
	private @Nullable SoundEffect carTyreDamagedSound = DAMAGED_SOUND;
	@Getter
	private @Nullable SoundEffect carTyreBurstSound   = BURST_SOUND;

	@Getter
	private int     carMoveIntervalTicks   = 4;
	@Getter
	private boolean hotwireEnabled         = true;
	@Getter
	private int     hotwireSeconds         = 6;
	@Getter
	private double  hotwireMaxDistance     = 3.0;
	@Getter
	private boolean hotwireConsumeLockpick = true;
	@Getter
	private String  hotwireLockpickItem    = "lockpick";
	@Getter
	private Map<String, PaletteColor> garagePalette = Map.of();
	@Getter
	private String garageMechanicName = "Mechanic";
	@Getter
	private double garageRepaintPrice = 500;
	@Getter
	private double garageRepairPrice  = 2;
	@Getter
	private double garageTyrePrice    = 150;
	@Getter
	private boolean garageRepaintEnabled = true;
	@Getter
	private boolean garageRepairEnabled  = true;
	@Getter
	private boolean garageTyresEnabled   = true;
	/** {@code Garage.Cars} by lower-cased car id, as cars.yml ids are matched. */
	private Map<String, CarPrices> garageCarPrices = Map.of();

	public GadgetSettings(FileHandler fileHandler, FileManager fileManager) {
		this.fileHandler = fileHandler;
		this.fileManager = fileManager;
	}

	@Override
	public FileHandler getFileHandler() {
		return fileHandler;
	}

	@Override
	public double getGarageRepaintPrice(String carId) {
		return Objects.requireNonNullElse(carPrices(carId).repaint(), garageRepaintPrice);
	}

	@Override
	public double getGarageRepairPrice(String carId) {
		return Objects.requireNonNullElse(carPrices(carId).repairPerPoint(), garageRepairPrice);
	}

	@Override
	public double getGarageTyrePrice(String carId) {
		return Objects.requireNonNullElse(carPrices(carId).tyre(), garageTyrePrice);
	}

	@Override
	public void initialize() {
		MovedSetting moved = MovedSetting.of(fileHandler, fileManager, "gadget");

		jetpackThrustRampTicks = moved.getInt("Gadgets.Jetpack.Thrust_Ramp_Ticks",
		                                      "Gadgets.Jetpack.Thrust_Ramp_Ticks", 20);
		jetpackDescentAccel    = moved.getDouble("Gadgets.Jetpack.Descent_Accel",
		                                         "Gadgets.Jetpack.Descent_Accel", 0.022);
		jetpackMaxDescentSpeed = moved.getDouble("Gadgets.Jetpack.Max_Descent_Speed",
		                                         "Gadgets.Jetpack.Max_Descent_Speed", -0.5);
		jetpackHorizInfluence  = moved.getDouble("Gadgets.Jetpack.Horiz_Influence",
		                                         "Gadgets.Jetpack.Horiz_Influence", 0.03);
		jetpackMaxHorizSpeed   = moved.getDouble("Gadgets.Jetpack.Max_Horiz_Speed",
		                                         "Gadgets.Jetpack.Max_Horiz_Speed", 0.25);

		carReverseSpeedRatio   = moved.getDouble("Gadgets.Car.Reverse_Speed_Ratio",
		                                         "Gadgets.Car.Reverse_Speed_Ratio", 0.5);
		carHardBrakeMultiplier = moved.getDouble("Gadgets.Car.Hard_Brake_Multiplier",
		                                         "Gadgets.Car.Hard_Brake_Multiplier", 3.0);
		carFuelConsumePerTick  = moved.getInt("Gadgets.Car.Fuel_Consume_Per_Tick",
		                                      "Gadgets.Car.Fuel_Consume_Per_Tick", 1);

		// 0.20.0 keys: no legacy settings.yml fallback, a file without them keeps the code defaults.
		FileConfiguration module = fileHandler.getFileConfiguration();
		carMoveIntervalTicks   = module.getInt("Car_Events.Move_Interval_Ticks", 4);
		hotwireEnabled         = module.getBoolean("Hotwire.Enable", true);
		hotwireSeconds         = module.getInt("Hotwire.Seconds", 6);
		hotwireMaxDistance     = module.getDouble("Hotwire.Max_Distance", 3.0);
		hotwireConsumeLockpick = module.getBoolean("Hotwire.Consume_Lockpick", true);
		hotwireLockpickItem    = module.getString("Hotwire.Lockpick_Item", "lockpick");
		garagePalette = readPalette(module.getConfigurationSection("Garage.Palette"));
		garageMechanicName = module.getString("Garage.Mechanic_Name", "Mechanic");
		garageRepaintPrice = price(module, "Garage.Repaint.Price", 500.0, 500);
		garageRepairPrice  = price(module, "Garage.Repair.Price_Per_Point", 2.0, 2);
		garageTyrePrice    = price(module, "Garage.Tyres.Price", 150.0, 150);
		garageRepaintEnabled = enabled(module, "Garage.Repaint.Enable");
		garageRepairEnabled  = enabled(module, "Garage.Repair.Enable");
		garageTyresEnabled   = enabled(module, "Garage.Tyres.Enable");
		garageCarPrices      = readCarPrices(module);
		carTyreShotsToBurst  = Math.max(1, module.getInt("Gadgets.Car.Tyres.Shots_To_Burst", 2));
		carTyreShotGapTicks  = Math.min(MAX_SHOT_GAP_TICKS, Math.max(1, module.getInt("Gadgets.Car.Tyres.Shot_Gap_Ticks", 4)));
		carTyreLeakSeconds   = Math.max(0, module.getInt("Gadgets.Car.Tyres.Leak_Seconds", 60));
		carTyreDamagedSound  = sound(module, "Gadgets.Car.Tyres.Damaged_Sound", DAMAGED_SOUND);
		carTyreBurstSound    = sound(module, "Gadgets.Car.Tyres.Burst_Sound", BURST_SOUND);
		// Police (NPC-driven) cars only; a speed of 0 or less turns the sharp-bend slow-down off.
		npcCornerSpeed = Math.max(0.0, module.getDouble("Gadgets.Car.Npc_Corner_Speed", 0.3));
		npcCornerAngle = Math.min(90.0, Math.max(10.0, module.getDouble("Gadgets.Car.Npc_Corner_Angle", 45.0)));
	}

	/**
	 * A {@code Sound}, {@code Volume} and {@code Pitch} block as in items/jetpacks.yml; null = silent. An empty name, also in
	 * place of the block, is silent on purpose; a name this server does not know is silent with a warning.
	 */
	private static @Nullable SoundEffect sound(ConfigurationSection section, String key, SoundEffect fallback) {
		Object value = section.get(key);
		if (value == null) return fallback;
		ConfigurationSection block = section.getConfigurationSection(key);
		String               name  = block == null ? value.toString() : block.getString("Sound", "");
		if (name.isBlank()) return null;
		if (XSound.of(name).filter(XSound::isSupported).isEmpty()) {
			log.warn("{} in gadget_settings.yml names no sound of this server: '{}' - it is silent.", key, name);
			return null;
		}
		return new SoundEffect(SoundEffect.SoundType.VANILLA, name,
		                       block == null ? 1.0f : (float) block.getDouble("Volume", 1.0),
		                       block == null ? 1.0f : (float) block.getDouble("Pitch", 1.0));
	}

	private CarPrices carPrices(String carId) {
		return garageCarPrices.getOrDefault(carId.toLowerCase(Locale.ROOT), CarPrices.SHARED);
	}

	private Map<String, CarPrices> readCarPrices(FileConfiguration module) {
		Object value = module.get("Garage.Cars");
		if (value == null) return Map.of();
		if (!(value instanceof ConfigurationSection section)) {
			log.warn("Garage.Cars in gadget_settings.yml is not a list of cars - every car pays the shared prices.");
			return Map.of();
		}

		// null only where no cars.yml is registered; then no id can be checked
		FileHandler cars  = fileManager.getFile("cars");
		Set<String> known = cars == null ? null : cars.getFileConfiguration()
		                                              .getKeys(false)
		                                              .stream()
		                                              .map(id -> id.toLowerCase(Locale.ROOT))
		                                              .collect(Collectors.toSet());

		Map<String, CarPrices> prices = new HashMap<>();
		for (String id : section.getKeys(false)) {
			String               path  = "Garage.Cars." + id;
			ConfigurationSection entry = section.getConfigurationSection(id);
			if (entry == null) {
				log.warn("{} in gadget_settings.yml has no Repaint, Repair_Per_Point or Tyre - the shared prices are used.",
				         path);
				continue;
			}
			if (known != null && !known.contains(id.toLowerCase(Locale.ROOT))) {
				log.warn("{} in gadget_settings.yml: items/cars.yml has no car '{}'.", path, id);
				continue;
			}
			for (String key : entry.getKeys(false)) {
				if (CAR_PRICE_KEYS.contains(key)) continue;
				log.warn("{}.{} in gadget_settings.yml is not one of {} - it is ignored.", path, key, CAR_PRICE_KEYS);
			}
			prices.put(id.toLowerCase(Locale.ROOT), new CarPrices(
					price(module, path + ".Repaint", null, "Garage.Repaint.Price"),
					price(module, path + ".Repair_Per_Point", null, "Garage.Repair.Price_Per_Point"),
					price(module, path + ".Tyre", null, "Garage.Tyres.Price")));
		}
		return prices;
	}

	/** On unless the file says false. */
	private static boolean enabled(ConfigurationSection section, String key) {
		Object value = section.get(key);
		if (value == null) return true;
		if (value instanceof Boolean flag) return flag;
		log.warn("{} in gadget_settings.yml is not true or false: '{}' - true is used.", key, value);
		return true;
	}

	/**
	 * A key that is not there is the fallback; one that is no price is too, with a warning that names what is used
	 * instead: {@code instead}.
	 */
	private static @Nullable Double price(ConfigurationSection section, String key, @Nullable Double fallback,
	                                      Object instead) {
		Object value = section.get(key);
		if (value == null) return fallback;
		if (value instanceof Number number && Double.isFinite(number.doubleValue()) && number.doubleValue() >= 0) {
			return number.doubleValue();
		}
		log.warn("{} in gadget_settings.yml is not a price: '{}' - {} is used.", key, value, instead);
		return fallback;
	}

	/** A file without the block (from before 0.24.0) has the sixteen concrete colors, as the shipped one does. */
	private static Map<String, PaletteColor> readPalette(@Nullable ConfigurationSection section) {
		Map<String, PaletteColor> palette = new LinkedHashMap<>();
		if (section == null) {
			for (DyeColor dye : DyeColor.values()) {
				String id = dye.name().toLowerCase(Locale.ROOT);
				palette.put(id, new PaletteColor(id, id.replace('_', ' '), Material.valueOf(dye.name() + "_CONCRETE"),
				                                 null));
			}
			return palette;
		}

		for (String id : section.getKeys(false)) {
			Material material = CarPaint.material(section.getString(id + ".Material"));
			if (material == null) {
				log.warn("Garage.Palette.{} has invalid Material '{}' - the color is left out.", id,
				         section.getString(id + ".Material"));
				continue;
			}
			palette.put(id, new PaletteColor(id, section.getString(id + ".Name", id), material,
			                                 price(section.getRoot(), "Garage.Palette." + id + ".Price", null,
			                                       "the repaint price")));
		}
		return palette;
	}

	/** One {@code Garage.Cars} entry; null = the shared price. */
	private record CarPrices(@Nullable Double repaint, @Nullable Double repairPerPoint, @Nullable Double tyre) {

		private static final CarPrices SHARED = new CarPrices(null, null, null);

	}

}
