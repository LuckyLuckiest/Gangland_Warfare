package org.luckyraven.gangland.gadget.config;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.gadget.car.CarModels;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.gangland.gadget.car.npc.GadgetNpcCars;
import org.luckyraven.gangland.gadget.car.access.CarAccessPolicy;
import org.luckyraven.gangland.gadget.car.access.GanglandCarGangs;
import org.luckyraven.gangland.gadget.car.config.CarAddon;
import org.luckyraven.gangland.gadget.car.garage.Garage;
import org.luckyraven.gangland.gadget.car.garage.GarageMechanics;
import org.luckyraven.gangland.gadget.car.garage.GarageMenu;
import org.luckyraven.gangland.gadget.car.garage.GarageRegistry;
import org.luckyraven.gangland.gadget.car.message.CarMessageContract;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.gadget.car.message.TyreMessages;
import org.luckyraven.gangland.gadget.car.theft.HotwireMessages;
import org.luckyraven.gangland.gadget.car.theft.HotwireService;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.item.unique.UniqueItemUtil;
import org.luckyraven.gangland.gadget.contract.GanglandCarMessages;
import org.luckyraven.gangland.gadget.item.CarConverter;
import org.luckyraven.gangland.gadget.item.CarItemRefresher;
import org.luckyraven.gangland.gadget.item.CarItemSerializer;
import org.luckyraven.gangland.gadget.grapple.GrappleService;
import org.luckyraven.gangland.gadget.grapple.config.GrappleAddon;
import org.luckyraven.gangland.gadget.item.GadgetItemPredicates;
import org.luckyraven.gangland.gadget.item.GrappleConverter;
import org.luckyraven.gangland.gadget.item.GrappleItemSerializer;
import org.luckyraven.gangland.gadget.item.JetpackConverter;
import org.luckyraven.gangland.gadget.item.JetpackItemRefresher;
import org.luckyraven.gangland.gadget.item.JetpackItemSerializer;
import org.luckyraven.gangland.gadget.jetpack.JetpackService;
import org.luckyraven.gangland.gadget.jetpack.config.JetpackAddon;
import org.luckyraven.gangland.gadget.listener.car.CarDamageState;
import org.luckyraven.gangland.gadget.listener.car.CarRayTargets;
import org.luckyraven.gangland.gadget.listener.car.CarWeaponDamageListener;
import org.luckyraven.gangland.gadget.sign.CarSaleCheck;
import org.luckyraven.gangland.gadget.sign.CarSignContribution;
import org.luckyraven.gangland.gadget.sign.CarSignViewProvider;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.item.ItemKind;
import org.luckyraven.keystone.item.ItemConverterRegistry;
import org.luckyraven.keystone.item.ItemRefresherRegistry;
import org.luckyraven.keystone.item.ItemSerializerRegistry;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;

/**
 * CONFIG-phase wiring for the gadget module: the {@code carMessageContract}, {@code carAccessPolicy},
 * {@code carService} and {@code jetpackService} beans moved out of the core's (former
 * {@code CopsAndGadgetsConfig}, now deleted) {@code GadgetConfig}, copied verbatim. Also registers the car item
 * converter/serializer/refresher into the core's existing {@link ItemConverterRegistry} / {@link
 * ItemSerializerRegistry} / {@link ItemRefresherRegistry} beans — the registry parameters on those three bean
 * methods are the {@code BeanGraph} ordering edges, so this module's beans run after the core's registry beans in
 * the same CONFIG phase. The serializer relies on {@link ItemSerializerRegistry}'s stable priority sort (this
 * module registers at the default priority) to outrank the core's {@code MATERIAL} catch-all, which registers at
 * {@link ItemSerializerRegistry#CATCH_ALL_PRIORITY}. Finally, {@code carSignContribution} and
 * {@code carSignViewProvider} are how the {@code car-buy}/{@code car-sell} signs and the {@code view} sign's car
 * branch reach {@code SignManager} — one {@code @Bean} per concrete contribution type, mirroring
 * {@code MailModuleConfig}, so {@code SignContributions.from(container)} actually sees them.
 */
@CustomLog
@Configuration
public class GadgetModuleConfig {

	private final JavaPlugin plugin;

	public GadgetModuleConfig(JavaPlugin plugin) {
		this.plugin = plugin;
	}

	private boolean isJetpackFuelSink(ItemStack stack) {
		return GadgetItemPredicates.JETPACK.test(stack);
	}

	@Bean
	public CarMessageContract carMessageContract() {
		return new GanglandCarMessages();
	}

	/**
	 * Shared mutable state crossing the {@code CarDamageListener}/{@code CarWeaponDamageListener} split (WS7 G5,
	 * B6) — constructed once here and injected into both listeners.
	 */
	@Bean
	public CarDamageState carDamageState() {
		return new CarDamageState();
	}

	/**
	 * GD-06: mount, refuel and pickup are gated on the placer's UUID. The gang half of the rule comes from the
	 * always-present {@link GangMembership} holder (WS5 G2 S1) — {@code MemberManager} lives in the gang module,
	 * which gadget cannot see — hence the contract.
	 */
	@Bean
	public CarAccessPolicy carAccessPolicy(GangMembership membership, PermissionManager permissionManager) {
		permissionManager.addPermission(CarAccessPolicy.BYPASS_PERMISSION);

		return new CarAccessPolicy(new GanglandCarGangs(membership));
	}

	@Bean
	public CarService carService(CarAddon carAddon,
	                             RepositoryRegistry repositoryRegistry,
	                             FuelService fuelService,
	                             GadgetPhysicsConfig gadgetPhysicsConfig,
	                             TyreMessages tyreMessages,
	                             GarageMessages garageMessages) {
		carAddon.setColorLine(garageMessages::colorLine);
		carAddon.setFlatTyreLine(garageMessages::flatTyreLine);
		IRepository<ParkedCar> parkedCarRepository = repositoryRegistry.getRepository(ParkedCar.class);
		CarService carService = new CarService(carAddon, new VehicleRegistry(), plugin, parkedCarRepository,
		                                       fuelService, gadgetPhysicsConfig);
		carService.setWreckedLine(tyreMessages::carWrecked);
		carService.reloadParkedVehicles();
		return carService;
	}

	/**
	 * The car models (0.24.0): one per car whose {@code Model} is set, drawn on its minecart. With Bartizan 0.6.3 its
	 * zones answer bullets through {@link CarRayTargets}, registered and unregistered with this bean's lifecycle;
	 * without it a car is hit through its minecart as before and tyres cannot be shot.
	 */
	@Bean
	public CarModels carModels(CarService carService, ModelService modelService, CarDamageState carDamageState,
	                           CarAddon carAddon, FileManager fileManager,
	                           GadgetPhysicsConfig gadgetPhysicsConfig) {
		// ModelsFile, which loads modelService, reads this same handler
		CarModels carModels = new CarModels(plugin, carService, modelService, carAddon,
		                                    () -> fileManager.getFile("models").getParsedDocument());
		carModels.start();
		installRayTargets(carService, carModels, carDamageState, gadgetPhysicsConfig);
		return carModels;
	}

	@Bean
	public GarageRegistry garageRegistry(RepositoryRegistry repositoryRegistry) {
		return new GarageRegistry(repositoryRegistry.getRepository(Garage.class));
	}

	@Bean
	public GarageMechanics garageMechanics(GarageRegistry garageRegistry, GadgetPhysicsConfig gadgetPhysicsConfig) {
		return new GarageMechanics(plugin, garageRegistry, gadgetPhysicsConfig);
	}

	@Bean
	public GarageMenu garageMenu(GarageMessages garageMessages, InventoryService inventoryService,
	                             CarService carService, CarModels carModels, CarAccessPolicy carAccessPolicy,
	                             GarageRegistry garageRegistry, GadgetPhysicsConfig gadgetPhysicsConfig,
	                             @Qualifier("online") UserManager<Player> userManager) {
		return new GarageMenu(garageMessages, inventoryService, carService, carModels, carAccessPolicy,
		                      garageRegistry, gadgetPhysicsConfig, userManager);
	}

	/** Bartizan 0.6.3 only; this class names no Bartizan type in a field or a signature. */
	private void installRayTargets(CarService carService, CarModels carModels, CarDamageState carDamageState,
	                               GadgetPhysicsConfig gadgetPhysicsConfig) {
		try {
			Class.forName("org.luckyraven.bartizan.api.raytrace.RayTargetProvider");
		} catch (ClassNotFoundException | LinkageError exception) {
			log.info("Shootable car zones are off: Bartizan 0.6.3 or newer was not found");
			return;
		}
		CarRayTargets.install(plugin, carService, carModels, new CarWeaponDamageListener(carService, carDamageState),
		                      gadgetPhysicsConfig);
	}

	/**
	 * The gadget module's {@link NpcCars} offer: a {@link GadgetNpcCars} adapter over {@link CarService}, so NPC
	 * cars spawn, seat, steer and park through the gadget's own car code. The adapter also offers remove, which
	 * removes a transient car and never one a player rides.
	 */
	@Bean
	public NpcCars npcCars(CarService carService) {
		return new GadgetNpcCars(carService);
	}

	/**
	 * T-KR2 (review B2, moved by B-1): installs the jetpack-refuel sink predicate onto the shared {@link FuelService}
	 * so {@code FuelRefuelListener}'s container-to-sink click transfers fuel from a container (e.g. gasoline) into a
	 * worn jetpack again. Since WS7 (G3), this is a pure {@link GadgetItemPredicates#JETPACK} NBT-tag check — no
	 * Bartizan/{@code ServicesManager} lookup involved any more.
	 * Done here rather than in a {@code @PostConstruct} on the {@code @Configuration} constructor: every
	 * {@code @Configuration} is instantiated before any bean phase runs, when only
	 * {@code GanglandContext}/{@code DependencyContainer}/{@code JavaPlugin}/{@code ModuleLoader} are in the container —
	 * a {@code FuelService} constructor parameter there throws {@code IllegalStateException} on bootstrap.
	 */
	@Bean
	public JetpackService jetpackService(FuelService fuelService, GadgetPhysicsConfig gadgetPhysicsConfig,
	                                     JetpackAddon jetpackAddon, GrappleService grappleService) {
		fuelService.setFuelSinkPredicate(this::isJetpackFuelSink);
		return new JetpackService(fuelService, plugin, gadgetPhysicsConfig, jetpackAddon, grappleService);
	}

	@Bean
	public GrappleService grappleService() {
		return new GrappleService(plugin);
	}

	@Bean
	public HotwireService hotwireService(CarAccessPolicy carAccessPolicy, CrimeService crimeService,
	                                     GadgetPhysicsConfig gadgetPhysicsConfig, HotwireMessages hotwireMessages,
	                                     CarModels carModels) {
		HotwireService hotwire = new HotwireService(plugin, carAccessPolicy, crimeService, gadgetPhysicsConfig,
		                                            hotwireMessages, UniqueItemUtil::getUniqueItemKey);
		hotwire.setDistance(carModels::distance);
		return hotwire;
	}

	@Bean
	public CarConverter carConverter(CarAddon carAddon, ItemConverterRegistry itemConverterRegistry) {
		CarConverter converter = new CarConverter(carAddon);
		itemConverterRegistry.register(ItemKind.CAR, converter);
		return converter;
	}

	@Bean
	public CarItemSerializer carItemSerializer(ItemSerializerRegistry itemSerializerRegistry) {
		CarItemSerializer serializer = new CarItemSerializer();
		itemSerializerRegistry.register(GadgetItemPredicates.CAR, serializer);
		return serializer;
	}

	@Bean
	public CarItemRefresher carItemRefresher(CarAddon carAddon, ItemRefresherRegistry itemRefresherRegistry) {
		CarItemRefresher refresher = new CarItemRefresher(carAddon);
		itemRefresherRegistry.register(refresher);
		return refresher;
	}

	@Bean
	public JetpackConverter jetpackConverter(JetpackAddon jetpackAddon, ItemConverterRegistry itemConverterRegistry) {
		JetpackConverter converter = new JetpackConverter(jetpackAddon);
		itemConverterRegistry.register(ItemKind.JETPACK, converter);
		return converter;
	}

	@Bean
	public JetpackItemSerializer jetpackItemSerializer(ItemSerializerRegistry itemSerializerRegistry) {
		JetpackItemSerializer serializer = new JetpackItemSerializer();
		// Priority 20: above Bartizan's wearable serializer (priority 0) so a Bartizan-tagged jetpack (WS7-D4's
		// conditional "wearable" NBT tag) is always claimed by gadget's own serializer first, never Bartizan's —
		// closes the WS7-D4 review's Important-3 finding on the gadget side.
		itemSerializerRegistry.register(GadgetItemPredicates.JETPACK, serializer, 20);
		return serializer;
	}

	@Bean
	public JetpackItemRefresher jetpackItemRefresher(JetpackAddon jetpackAddon,
	                                                 ItemRefresherRegistry itemRefresherRegistry) {
		JetpackItemRefresher refresher = new JetpackItemRefresher(jetpackAddon);
		// Priority 20: above Bartizan's wearable refresher (priority 10) — same reason as the serializer above.
		itemRefresherRegistry.register(refresher, 20);
		return refresher;
	}

	@Bean
	public GrappleConverter grappleConverter(GrappleAddon grappleAddon, ItemConverterRegistry itemConverterRegistry) {
		GrappleConverter converter = new GrappleConverter(grappleAddon);
		itemConverterRegistry.register(ItemKind.GRAPPLE, converter);
		return converter;
	}

	@Bean
	public GrappleItemSerializer grappleItemSerializer(ItemSerializerRegistry itemSerializerRegistry) {
		GrappleItemSerializer serializer = new GrappleItemSerializer();
		itemSerializerRegistry.register(GadgetItemPredicates.GRAPPLE, serializer);
		return serializer;
	}

	@Bean
	public CarSignContribution carSignContribution(@Qualifier("online") UserManager<Player> userManager,
	                                               CarAddon carAddon, GarageMessages garageMessages) {
		return new CarSignContribution(userManager, carAddon, garageMessages);
	}

	/** Asked by the core's own sell signs, which know a car only by its type. */
	@Bean
	public CarSaleCheck carSaleCheck(CarAddon carAddon, GarageMessages garageMessages) {
		return new CarSaleCheck(carAddon, garageMessages);
	}

	@Bean
	public CarSignViewProvider carSignViewProvider(InventoryService inventoryService, CarAddon carAddon) {
		return new CarSignViewProvider(plugin, inventoryService, carAddon);
	}
}
