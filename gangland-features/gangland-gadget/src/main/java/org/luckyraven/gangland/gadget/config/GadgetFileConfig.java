package org.luckyraven.gangland.gadget.config;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.util.Placeholder;
import org.luckyraven.gangland.gadget.car.config.CarAddon;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.gadget.car.message.TyreMessages;
import org.luckyraven.gangland.gadget.car.theft.HotwireMessages;
import org.luckyraven.gangland.gadget.grapple.config.GrappleAddon;
import org.luckyraven.gangland.gadget.grapple.message.GrappleMessages;
import org.luckyraven.gangland.gadget.jetpack.config.JetpackAddon;
import org.luckyraven.gangland.gadget.jetpack.message.JetpackMessages;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.module.ModuleLoader;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.function.Consumer;

/**
 * FILE-phase wiring for the gadget module: the {@code carAddon} and {@code gadgetPhysicsConfig} beans moved out of
 * the core's {@code FileConfig}. Must stay {@code Phase.FILE} — {@link CarAddon} is a {@code FileInitializer}, and
 * only the FILE-phase hook runs {@code FileManager.initializeAll()} between beans so {@code cars.yml} is loaded
 * before the next FILE bean reads it.
 */
@CustomLog
@Configuration(phase = Phase.FILE)
public class GadgetFileConfig {

	private final JavaPlugin plugin;

	public GadgetFileConfig(JavaPlugin plugin) {
		this.plugin = plugin;
	}

	/**
	 * Per-item nodes ({@code gangland.cars.<id>} etc.) are open to everyone (T-825). Kept inside the module on purpose:
	 * the host-side open-permission helper is newer than Host_Api 2.2, and a missing class inside a bean body would abort
	 * the host (KS-MO-07). The reserved {@code bypass} id keeps the OP default of the admin node.
	 */
	private static Consumer<String> openRegistrar(PermissionManager permissionManager) {
		return node -> {
			PluginManager plugins = Bukkit.getServer() == null ? null : Bukkit.getPluginManager();
			String        full    = permissionManager.resolve(node);

			if (plugins != null && full != null && !full.endsWith(".bypass") && plugins.getPermission(full) == null) {
				plugins.addPermission(new Permission(full, PermissionDefault.TRUE));
			}

			permissionManager.addPermission(node);
		};
	}

	/** {@code carAddon} first: it registers cars.yml, which {@code Garage.Cars} is checked against. */
	@Bean
	public GadgetPhysicsConfig gadgetPhysicsConfig(FileManager fileManager, ModuleLoader moduleLoader,
	                                               CarAddon carAddon) {
		FileHandler handler = new FileHandler(plugin, "gadget_settings", "gadget", ".yml", moduleLoader.classLoader());
		fileManager.addFile(handler, true);

		GadgetSettings settings = new GadgetSettings(handler, fileManager);
		fileManager.registerInitializer(settings);
		return settings;
	}

	@Bean
	public CarAddon carAddon(PermissionManager permissionManager, FileManager fileManager,
	                         Placeholder placeholderService, ModuleLoader moduleLoader) {
		fileManager.addFile(new FileHandler(plugin, "cars", "items", ".yml", moduleLoader.classLoader()), true);

		CarAddon addon = new CarAddon(openRegistrar(permissionManager), fileManager, placeholderService);
		fileManager.registerInitializer(addon);
		return addon;
	}

	@Bean
	public JetpackAddon jetpackAddon(PermissionManager permissionManager, FileManager fileManager,
	                                 Placeholder placeholderService, ModuleLoader moduleLoader) {
		fileManager.addFile(new FileHandler(plugin, "jetpacks", "items", ".yml", moduleLoader.classLoader()), true);

		JetpackAddon addon = new JetpackAddon(openRegistrar(permissionManager), fileManager, placeholderService);
		fileManager.registerInitializer(addon);
		return addon;
	}

	@Bean
	public GrappleAddon grappleAddon(PermissionManager permissionManager, FileManager fileManager,
	                                 Placeholder placeholderService, ModuleLoader moduleLoader) {
		fileManager.addFile(new FileHandler(plugin, "grapples", "items", ".yml", moduleLoader.classLoader()), true);

		GrappleAddon addon = new GrappleAddon(openRegistrar(permissionManager), fileManager, placeholderService);
		fileManager.registerInitializer(addon);
		return addon;
	}

	/**
	 * WS7-G4 review I1: a module's own messages file is never the bare {@code messages} name — {@link FileManager}
	 * resolves purely by name (no per-module namespacing of its own), so a second module registering its own
	 * {@code messages.yml} would silently collide with gadget's. The precedent for every module: FileManager name
	 * {@code <module>_messages}, resource {@code <module>/<module>_messages.yml}.
	 */
	@Bean
	public JetpackMessages jetpackMessages(FileManager fileManager, ModuleLoader moduleLoader) {
		fileManager.addFile(new FileHandler(plugin, "gadget_messages", "gadget", ".yml", moduleLoader.classLoader()),
		                    true);

		JetpackMessages messages = new JetpackMessages(fileManager);
		fileManager.registerInitializer(messages);
		return messages;
	}

	/**
	 * Reads the same {@code gadget_messages.yml} the {@code jetpackMessages} bean above registers — the
	 * {@code jetpackMessages} parameter is unused except to force bean-graph ordering (feedback_bean_ordering_via
	 * _params) so that file's {@link FileHandler} is guaranteed registered before this constructor looks it up.
	 * Never calls {@code fileManager.addFile(...)} here — that would double-register the same file name.
	 */
	@Bean
	public GrappleMessages grappleMessages(FileManager fileManager, JetpackMessages jetpackMessages) {
		GrappleMessages messages = new GrappleMessages(fileManager);
		fileManager.registerInitializer(messages);
		return messages;
	}

	/**
	 * Reads the hotwire strings from the same {@code gadget_messages.yml} the {@code jetpackMessages} bean registers;
	 * the {@code jetpackMessages} parameter only fixes the bean order, as for {@link #grappleMessages}.
	 */
	@Bean
	public HotwireMessages hotwireMessages(FileManager fileManager, JetpackMessages jetpackMessages) {
		return new HotwireMessages(fileManager.getFile("gadget_messages"));
	}

	/**
	 * Flat-tyre strings from the same {@code gadget_messages.yml}; {@code jetpackMessages} is unused, kept for bean order.
	 */
	@Bean
	public TyreMessages tyreMessages(FileManager fileManager, JetpackMessages jetpackMessages) {
		return new TyreMessages(fileManager.getFile("gadget_messages"));
	}

	/**
	 * Car color strings from the same {@code gadget_messages.yml}; {@code jetpackMessages} is unused, kept for bean order.
	 */
	@Bean
	public GarageMessages garageMessages(FileManager fileManager, JetpackMessages jetpackMessages) {
		return new GarageMessages(fileManager.getFile("gadget_messages"));
	}
}
