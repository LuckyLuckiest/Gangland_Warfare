package org.luckyraven.gangland.gadget.car.config;

import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.util.Placeholder;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileInitializer;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

@CustomLog
public class CarAddon extends CarManager implements FileInitializer {

	private final Consumer<String> permissionRegistrar;
	private final FileHandler      fileHandler;

	/**
	 * Placeholder resolver injected by the impl side; threaded into every parsed {@link Car} via the builder so its
	 * display name and lore resolve {@code %gangland_*%} tokens at item-build time.
	 */
	@Nullable
	private final Placeholder placeholder;

	/** The color line of every car item; empty = none. The module configuration sets it. */
	private Supplier<String> colorLine = () -> "";

	/** The line of a car item with a flat tyre; empty = none. The module configuration sets it. */
	private Supplier<String> flatTyreLine = () -> "";

	public CarAddon(Consumer<String> permissionRegistrar, FileManager fileManager,
	                @Nullable Placeholder placeholder) {
		this.permissionRegistrar = permissionRegistrar;
		this.placeholder         = placeholder;

		try {
			String fileName = "cars";

			fileManager.checkFileLoaded(fileName);

			this.fileHandler = Objects.requireNonNull(fileManager.getFile(fileName));
		} catch (IOException exception) {
			throw new PluginException(exception);
		}
	}

	/** The lore line for a car item's color, {@code %color%} in it; read each time an item is built. */
	public void setColorLine(Supplier<String> colorLine) {
		this.colorLine = colorLine;
	}

	/** The lore line of a car item with a flat tyre; read each time an item is built. */
	public void setFlatTyreLine(Supplier<String> flatTyreLine) {
		this.flatTyreLine = flatTyreLine;
	}

	@Override
	public FileHandler getFileHandler() {
		return fileHandler;
	}

	@Override
	public void initialize() {
		loadCars(fileHandler.getFileConfiguration());
	}

	private void loadCars(FileConfiguration config) {
		List<String> loaded = new ArrayList<>();

		for (String key : config.getKeys(false)) {
			ConfigurationSection section = config.getConfigurationSection(key);
			if (section == null) continue;

			String materialString = section.getString("Material");
			String displayName    = section.getString("Display_Name");

			if (materialString == null || displayName == null) {
				log.warn("Car '{}' is missing Material or Display_Name - skipped.", key);
				continue;
			}

			Material material = XMaterial.matchXMaterial(materialString).map(XMaterial::get).orElse(null);

			if (material == null) {
				log.warn("Car '{}' has invalid Material '{}' - skipped.", key, materialString);
				continue;
			}

			int          customModelData = section.getInt("Custom_Model_Data", 0);
			String       model           = section.getString("Model");
			String       colorName       = section.getString("Color_Name");
			List<String> lore            = section.getStringList("Lore");

			// Vehicle section
			ConfigurationSection vehicleSection = section.getConfigurationSection("Vehicle");

			double maxSpeed     = 0.8;
			double acceleration = 0.04;
			double deceleration = 0.02;
			double turnSpeed    = 4.0;
			double maxHealth    = 100.0;
			double flatTyreSpeed = 0.5;

			if (vehicleSection != null) {
				maxSpeed     = vehicleSection.getDouble("Max_Speed", 0.8);
				acceleration = vehicleSection.getDouble("Acceleration", 0.04);
				deceleration = vehicleSection.getDouble("Deceleration", 0.02);
				turnSpeed    = vehicleSection.getDouble("Turn_Speed", 4.0);
				maxHealth    = vehicleSection.getDouble("Max_Health", 100.0);
				double flat = vehicleSection.getDouble("Flat_Tyre_Speed", 0.5);
				// .nan and .inf are not a speed: the default, else NaN passes the clamp
				flatTyreSpeed = Math.max(0.05, Math.min(0.95, Double.isFinite(flat) ? flat : 0.5));
			}

			// Fuel section
			ConfigurationSection fuelSection = section.getConfigurationSection("Fuel");

			boolean fuelEnabled = false;
			String  fuelKey     = "";
			int     maxFuel     = 0;

			if (fuelSection != null) {
				fuelEnabled = fuelSection.getBoolean("Enabled", false);
				fuelKey     = fuelSection.getString("Fuel_Key", "");
				maxFuel     = fuelSection.getInt("Max_Fuel", 0);
			}

			// Repair section
			ConfigurationSection repairSection = section.getConfigurationSection("Repair");

			int maxDurability = 500;

			if (repairSection != null) {
				maxDurability = repairSection.getInt("Max_Durability", 500);
			}

			Car car = Car.builder()
			             .carId(key)
			             .displayName(displayName)
			             .itemMaterial(material)
			             .customModelData(customModelData)
			             .lore(lore.isEmpty() ? null : lore)
			             .maxSpeed(maxSpeed)
			             .acceleration(acceleration)
			             .deceleration(deceleration)
			             .turnSpeed(turnSpeed)
			             .maxHealth(maxHealth)
			             .fuelEnabled(fuelEnabled)
			             .fuelKey(fuelKey)
			             .maxFuel(maxFuel)
			             .maxDurability(maxDurability)
			             .model(model == null || model.isBlank() ? null : model)
			             .paint(readPaint(key, section))
			             .colorName(colorName == null || colorName.isBlank() ? null : colorName)
			             .flatTyreSpeed(flatTyreSpeed)
			             .colorLine(() -> colorLine.get())
			             .flatTyreLine(() -> flatTyreLine.get())
			             .placeholder(placeholder)
			             .build();

			register(key, car);
			permissionRegistrar.accept(car.getPermission());
			loaded.add(key);
		}

		log.debug("Loaded the following cars:");
		log.debug(loaded);
	}

	/** The car's {@code Paint} map; a value that is no item is one warning and its slot is left out. */
	private static Map<String, Material> readPaint(String car, ConfigurationSection section) {
		ConfigurationSection paintSection = section.getConfigurationSection("Paint");
		if (paintSection == null) {
			if (section.isSet("Paint")) {
				log.warn("Car '{}' has a Paint that is not a map of paint slots to materials - ignored.", car);
			}
			return Map.of();
		}

		Map<String, Material> paint = new LinkedHashMap<>();
		for (String slot : paintSection.getKeys(false)) {
			String name = paintSection.getString(slot);
			// matchXMaterial throws on an empty name
			Material material = name == null || name.isBlank() ? null
			                    : XMaterial.matchXMaterial(name).map(XMaterial::get).orElse(null);
			// the rule keystone-model has for a part's material
			if (material == null || !material.isItem() || material.isLegacy() || material.isAir()) {
				log.warn("Car '{}' has invalid material '{}' at Paint.{} - the model keeps its own there.", car, name, slot);
				continue;
			}
			paint.put(slot, material);
		}
		return Collections.unmodifiableMap(paint);
	}
}
