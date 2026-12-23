package org.luckyraven.gangland.copsncrooks.config;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.raytrace.RayTargetProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperBody;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperController;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.FlightChopperBody;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings.Part;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.flight.FlightBody;
import org.luckyraven.keystone.flight.FlightInput;
import org.luckyraven.keystone.flight.FlightPart;
import org.luckyraven.keystone.flight.FlightPilot;
import org.luckyraven.keystone.flight.FlightProfile;
import org.luckyraven.keystone.flight.FlightService;
import org.luckyraven.keystone.flight.FlightState;
import org.luckyraven.keystone.flight.HoverPilot;
import org.luckyraven.keystone.logging.Logger;
import org.luckyraven.keystone.model.ModelHit;
import org.luckyraven.keystone.model.ModelInstance;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.result.Result;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ChopperModuleConfig} (0.23.0 chopper-bind, P-CH-1/P-CH-2/P-CH-7/P-BODY-3): the parts built from the module
 * settings, the launcher over keystone-flight's {@link FlightService}, the hooks that put the {@link ChopperController}
 * on the cop AI tick, the shutdown path and the air-unit source. The Bukkit item factory is a Mockito mock whose
 * {@link ItemMeta} remembers the custom model data (TESTING.md: no new test dependencies); the flight service is a
 * mock (final class, inline mock maker).
 */
@DisplayName("ChopperModuleConfig")
class ChopperModuleConfigTest {

	private BukkitStatics                         bukkit;
	private org.apache.logging.log4j.core.Logger  logger;
	private Level                                 savedLevel;
	private AbstractAppender                      capture;
	private final List<String>                    warnings = new ArrayList<>();
	private final JavaPlugin                      plugin   = mock(JavaPlugin.class);
	private final DependencyContainer             container = mock(DependencyContainer.class);
	private final FlightService                   flight    = mock(FlightService.class);
	private final World                           world     = mock(World.class);

	@BeforeAll
	static void bootstrapBukkitRegistry() {
		BukkitRegistryFixture.install();
	}

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		ItemFactory factory = mock(ItemFactory.class);
		when(factory.getItemMeta(any(Material.class))).thenAnswer(invocation -> newMeta());
		when(factory.getItemMeta(Material.AIR)).thenReturn(null); // real Bukkit: air has no meta
		when(factory.isApplicable(any(ItemMeta.class), any(Material.class))).thenReturn(true);
		when(factory.asMetaFor(any(ItemMeta.class), any(Material.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(factory.updateMaterial(any(ItemMeta.class), any(Material.class))).thenAnswer(invocation -> invocation.getArgument(1));
		bukkit.statics().when(Bukkit::getItemFactory).thenReturn(factory);
		bukkit.statics().when(Bukkit::getBukkitVersion).thenReturn("1.16.5-R0.1-SNAPSHOT");
		bukkit.statics().when(Bukkit::getVersion).thenReturn("git-Spigot-abc-def (MC: 1.16.5)");

		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(ChopperModuleConfig.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("chopper-config-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				if (event.getLevel() == Level.WARN) {
					warnings.add(event.getMessage().getFormattedMessage());
				}
			}
		};
		capture.start();
		Configurator.setLevel(logger.getName(), Level.DEBUG);
		logger.addAppender(capture);
	}

	@AfterEach
	void tearDown() {
		logger.removeAppender(capture);
		Configurator.setLevel(logger.getName(), savedLevel);
		bukkit.close();
	}

	/** A meta that remembers the custom model data (the one setter the chopper parts use). */
	private static ItemMeta newMeta() {
		ItemMeta   meta = mock(ItemMeta.class);
		Integer[]  cmd  = {null};
		when(meta.clone()).thenReturn(meta);
		doAnswer(invocation -> {
			cmd[0] = invocation.getArgument(0);
			return null;
		}).when(meta).setCustomModelData(any());
		when(meta.hasCustomModelData()).thenAnswer(invocation -> cmd[0] != null);
		when(meta.getCustomModelData()).thenAnswer(invocation -> cmd[0] == null ? 0 : cmd[0]);
		return meta;
	}

	/** A model service that is unavailable (below 1.19.4): every chopper keeps its Parts. */
	private final ModelService models = mock(ModelService.class);

	private static ModelService service(boolean available, String... known) {
		ModelService service = mock(ModelService.class);
		when(service.available()).thenReturn(available);
		for (String id : known) {
			when(service.has(id)).thenReturn(true);
		}
		return service;
	}

	private static ChopperSettings withModel(@Nullable String model, List<Part> parts) {
		return new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, 15, 96.0, 30, 8, parts, model);
	}

	/** The launcher as the first helicopter of the settings calls it. */
	private static BiFunction<Location, Supplier<Location>, Optional<ChopperBody>> launcher(
			FlightService flight, ModelService models, Supplier<ChopperSettings> settings) {
		ChopperController.Launcher launcher = ChopperModuleConfig.launcher(flight, models, settings);
		return (centre, anchor) -> launcher.launch(settings.get().type(1), centre, anchor);
	}

	/** The model of the first helicopter of the settings. */
	private static Optional<String> modelOf(ChopperSettings settings, ModelService models, Set<String> warned) {
		return ChopperModuleConfig.modelOf(settings.type(1), settings, models, warned);
	}

	private static ChopperSettings.Type type(String id, @Nullable String model, double speed) {
		return new ChopperSettings.Type(id, model, 60.0, "Air Three", speed, 30.0, 8.0, 15.0, 24.0);
	}

	private static ChopperSettings withType(ChopperSettings.Type type) {
		return new ChopperSettings(true, 3, 5, 25.0, 12.0, 30.0, 48.0, 24.0, 100.0, 96.0, 30, 8,
		                           ChopperSettings.DEFAULT.parts(), null, type, null);
	}

	@Test
	@DisplayName("launcher: a type flies its own model, top speed, box, height and orbit; the other flight values stay the stock ones")
	void launcher_type() {
		ModelService service = service(true, "police_chopper", "scout_chopper");
		when(flight.spawn(any(), any(), eq(service), any(), any())).thenReturn(Optional.empty());
		List<List<?>> args = new ArrayList<>();

		try (MockedConstruction<HoverPilot> built = mockConstruction(HoverPilot.class,
		                                                             (pilot, context) -> args.add(new ArrayList<>(context.arguments())))) {
			launcher(flight, service, () -> withType(type("scout", "scout_chopper", 16.0))).apply(centre(), () -> null);
		}

		ArgumentCaptor<FlightProfile> profile = ArgumentCaptor.forClass(FlightProfile.class);
		verify(flight, times(1)).spawn(any(), profile.capture(), eq(service), eq("scout_chopper"), any());
		FlightProfile flown = profile.getValue();
		assertEquals(16.0, flown.maxForward());
		assertEquals(1.2, flown.halfWidth());
		assertEquals(0.9, flown.halfHeight());
		assertEquals(FlightProfile.helicopter(), flown.withMaxForward(12.0).withHalfWidth(1.5).withHalfHeight(1.0));
		assertEquals(List.of(30.0, 8.0, 15.0), args.get(0).subList(1, 4));
	}

	@Test
	@DisplayName("launcher: a type whose model is unknown flies the Parts in the stock box at its own speed, with one warning that names the type")
	void launcher_typeWithUnknownModel() {
		ModelService service = service(true, "police_chopper");
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.empty());
		BiFunction<Location, Supplier<Location>, Optional<ChopperBody>> launcher =
				launcher(flight, service, () -> withType(type("scout", "scout_chopper", 16.0)));

		launcher.apply(centre(), () -> null);
		launcher.apply(centre(), () -> null);

		verify(flight, times(2)).spawn(any(), eq(FlightProfile.helicopter().withMaxForward(16.0)), anyList(), any());
		assertEquals(1, warnings.size(), warnings.toString());
		assertTrue(warnings.get(0).contains("scout") && warnings.get(0).contains("scout_chopper"), warnings.get(0));
	}

	@Test
	@DisplayName("profile: a type with a server's own model, whose size Keystone does not tell, keeps the stock box")
	void profile_customModel_stockBox() {
		assertEquals(FlightProfile.helicopter(), ChopperModuleConfig.profile(type("own", "sofa", 12.0), "sofa"));
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {"police_chopper", "heavy_chopper", "scout_chopper"})
	@DisplayName("profile: the box of a type holds the Cabin zone of its shipped model crosswise and, to 0.03 blocks, in height; rotors and tail may reach out")
	void profile_boxHoldsTheCabinCrosswiseAndInHeight(String model) {
		java.io.File file = new java.io.File("../../gangland-impl/src/main/resources/models.yml");
		assertTrue(file.isFile(), "run from the module directory: " + file.getAbsolutePath());
		org.bukkit.configuration.ConfigurationSection cabin =
				org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file)
				                                               .getConfigurationSection("Models." + model + ".Zones.Cabin");
		assertNotNull(cabin, model);

		FlightProfile flown = ChopperModuleConfig.profile(type("t", model, 12.0), model);

		double right = Math.abs(cabin.getDouble("Right")) + cabin.getDouble("Width") / 2;
		double up    = Math.abs(cabin.getDouble("Up")) + cabin.getDouble("Height") / 2;
		assertTrue(right <= flown.halfWidth(), model + " cabin reaches " + right + " sideways out of " + flown);
		// the cabins of police_chopper (1.025) and scout_chopper (0.925) reach 0.025 over their box
		assertTrue(up <= flown.halfHeight() + 0.03, model + " cabin reaches " + up + " in height out of " + flown);
	}

	@Test
	@DisplayName("profile: the first helicopter of the shipped cops.yml flies the profile of a cops.yml without types, its 1.5 / 1.0 box included")
	void profile_shippedPatrol_isTheProfileWithoutTypes() throws Exception {
		ChopperSettings.Type patrol = shipped().type(1);
		assertEquals("patrol", patrol.id());

		FlightProfile flown = ChopperModuleConfig.profile(patrol, patrol.model());

		assertEquals(ChopperModuleConfig.profile(ChopperSettings.DEFAULT.type(1), "police_chopper"), flown);
		assertEquals(1.5, flown.halfWidth());
		assertEquals(1.0, flown.halfHeight());
	}

	@Test
	@DisplayName("profile: the heavy box is 2.8 / 1.5")
	void profile_heavyBox() {
		assertEquals(FlightProfile.helicopter().withHalfWidth(2.8).withHalfHeight(1.5),
		             ChopperModuleConfig.profile(type("heavy", "heavy_chopper", 12.0), "heavy_chopper"));
	}

	@Test
	@DisplayName("modelOf: a set and known id is that model, whatever the Parts")
	void modelOf_known() {
		assertEquals(Optional.of("sofa"), modelOf(withModel("sofa", List.of()),
		                                                              service(true, "sofa"), new HashSet<>()));
	}

	@Test
	@DisplayName("modelOf: an empty Model is the Parts, with no warning")
	void modelOf_emptyKey() {
		ModelService service = service(true, "police_chopper");
		assertTrue(modelOf(withModel("", ChopperSettings.DEFAULT.parts()), service, new HashSet<>())
		                              .isEmpty());
		assertEquals(0, warnings.size());
	}

	@Test
	@DisplayName("modelOf: an unknown id is the Parts and warns once over two calls")
	void modelOf_unknownWarnsOnce() {
		ModelService service = service(true);
		Set<String>  warned  = new HashSet<>();
		assertTrue(modelOf(withModel("typo", List.of()), service, warned).isEmpty());
		assertTrue(modelOf(withModel("typo", List.of()), service, warned).isEmpty());
		assertEquals(1, warnings.size());
	}

	@Test
	@DisplayName("modelOf: an absent key with the shipped Parts is police_chopper")
	void modelOf_absentDefaultParts() {
		assertEquals(Optional.of("police_chopper"),
		             modelOf(withModel(null, ChopperSettings.DEFAULT.parts()),
		                                         service(true, "police_chopper"), new HashSet<>()));
	}

	@Test
	@DisplayName("modelOf: an absent key with customised Parts is the Parts")
	void modelOf_absentCustomParts() {
		assertTrue(modelOf(withModel(null, List.of(part("STONE", 0, 0.0, 0.0, false))),
		                                       service(true, "police_chopper"), new HashSet<>()).isEmpty());
	}

	@Test
	@DisplayName("modelOf: an absent key and a missing police_chopper is the Parts, with no warning")
	void modelOf_absentModelMissing() {
		assertTrue(modelOf(withModel(null, ChopperSettings.DEFAULT.parts()), service(true),
		                                       new HashSet<>()).isEmpty());
		assertEquals(0, warnings.size());
	}

	@Test
	@DisplayName("modelOf: an unavailable service is always the Parts")
	void modelOf_unavailable() {
		assertTrue(modelOf(withModel("sofa", List.of()), service(false, "sofa"), new HashSet<>())
		                              .isEmpty());
	}

	@Test
	@DisplayName("launcher: a model calls the model overload of spawn, and the body has no part model data")
	void launcher_model() {
		FlightBody body = mock(FlightBody.class);
		when(body.id()).thenReturn(UUID.randomUUID());
		when(body.model()).thenReturn(Optional.of(mock(ModelInstance.class)));
		ModelService service = service(true, "sofa");
		when(flight.spawn(any(), any(), eq(service), eq("sofa"), any())).thenReturn(Optional.of(body));

		ChopperBody made = launcher(flight, service, () -> withModel("sofa", List.of()))
		                                      .apply(centre(), () -> null).orElseThrow();

		verify(flight, times(1)).spawn(any(), any(), eq(service), eq("sofa"), any());
		verify(flight, never()).spawn(any(), any(), anyList(), any());
		assertTrue(made.partModelData().isEmpty());
	}

	@Test
	@DisplayName("launcher: a model with no types configured flies the stock helicopter profile, its 1.5 / 1.0 box included")
	void launcher_modelWithoutTypes_stockProfile() {
		ModelService service = service(true, "police_chopper");
		when(flight.spawn(any(), any(), eq(service), any(), any())).thenReturn(Optional.empty());

		launcher(flight, service, () -> ChopperSettings.DEFAULT).apply(centre(), () -> null);

		verify(flight, times(1)).spawn(any(), eq(FlightProfile.helicopter()), eq(service), eq("police_chopper"), any());
	}

	/** A body the launcher really flew (not a mocked one), its centre at 20 / 70 / 0 in open air, drawn by {@code drawn}. */
	private ChopperBody flown(String model, ModelInstance drawn) {
		Block air = mock(Block.class);
		when(air.isPassable()).thenReturn(true);
		when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
		when(world.getMaxHeight()).thenReturn(256);
		when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
		ModelService service = service(true, model);
		when(service.spawn(eq(model), any(Location.class))).thenReturn(Result.ok(drawn));
		// never ticked, so the body stays where it was put
		doReturn(mock(BukkitTask.class)).when(bukkit.scheduler())
		                                .runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong());

		return launcher(new FlightService(plugin), service, () -> withType(type("t", model, 12.0)))
				.apply(new Location(world, 20, 70, 0), () -> null).orElseThrow();
	}

	/** Where a shot due east from x 0 at the given height and side meets the helicopter. */
	private OptionalDouble shot(ChopperBody chopper, double y, double z) {
		return chopper.rayHit(new Location(world, 0, y, z), new Vector(1, 0, 0), 96.0);
	}

	private static void zoneAt(ModelInstance drawn, double distance) {
		when(drawn.rayHit(any(Location.class), any(Vector.class), eq(96.0)))
				.thenReturn(Optional.of(new ModelHit("Tail", distance)));
	}

	@Test
	@DisplayName("rayHit: police_chopper is hit on the stock 1.5 / 1.0 box and on its zones, the nearer of the two")
	void rayHit_patrol_stockBox() {
		ModelInstance drawn   = mock(ModelInstance.class);
		ChopperBody   chopper = flown("police_chopper", drawn);

		assertEquals(18.5, shot(chopper, 70.9, 1.4).orElseThrow(), 1e-6);
		assertTrue(shot(chopper, 70, 1.6).isEmpty(), "beside the box");
		assertTrue(shot(chopper, 71.1, 0).isEmpty(), "over the box");
		assertEquals(0.0, chopper.rayHit(new Location(world, 20, 70, 0), new Vector(1, 0, 0), 96.0).orElseThrow(), 1e-6);
		assertTrue(chopper.rayHit(new Location(mock(World.class), 0, 70, 0), new Vector(1, 0, 0), 96.0).isEmpty(),
		           "another world");

		zoneAt(drawn, 19.0);
		assertEquals(OptionalDouble.of(19.0), shot(chopper, 70, 4.0), "a zone 4 blocks beside the cabin");
		zoneAt(drawn, 17.0);
		assertEquals(17.0, shot(chopper, 70.9, 1.4).orElseThrow(), 1e-6);
	}

	@Test
	@DisplayName("rayHit: scout_chopper is hit on its own smaller box: a shot beside or over it, inside the stock box, is a miss")
	void rayHit_scout_ownBox() {
		ChopperBody chopper = flown("scout_chopper", mock(ModelInstance.class));

		assertTrue(shot(chopper, 70, 1.4).isEmpty(), "beside");
		assertTrue(shot(chopper, 70.95, 0).isEmpty(), "over");
		assertEquals(18.8, shot(chopper, 70, 1.1).orElseThrow(), 1e-6);
	}

	@Test
	@DisplayName("rayHit: heavy_chopper is hit on its own larger box, outside the stock box and every zone")
	void rayHit_heavy_ownBox() {
		ChopperBody chopper = flown("heavy_chopper", mock(ModelInstance.class));

		assertEquals(17.2, shot(chopper, 70, 2.5).orElseThrow(), 1e-6);
		assertEquals(17.2, shot(chopper, 71.4, 0).orElseThrow(), 1e-6);
		assertTrue(shot(chopper, 70, 2.9).isEmpty(), "beside");
	}

	private static ChopperSettings settings(double above, double radius, double seconds, List<Part> parts) {
		return new ChopperSettings(true, 3, 5, above, radius, seconds, 48.0, 24.0, 15, 96.0, 30, 8, parts);
	}

	private static ChopperSettings settings(List<Part> parts) {
		return settings(25.0, 12.0, 30.0, parts);
	}

	private static Part part(String material, int cmd, double up, double forward, boolean small) {
		return new Part(material, cmd, 0.0, up, forward, small);
	}

	private static int modelData(FlightPart part) {
		ItemMeta meta = part.item().getItemMeta();
		return meta != null && meta.hasCustomModelData() ? meta.getCustomModelData() : 0;
	}

	private Location centre() {
		return new Location(world, 100, 95, 100);
	}

	private ChopperModuleConfig config() {
		return new ChopperModuleConfig(plugin, container);
	}

	private List<FlightPart> spawnedParts(ArgumentCaptor<List<FlightPart>> captor) {
		return captor.getValue();
	}

	// ------------------------------------------------------------------ shape and beans

	@Test
	@DisplayName("shape: @Configuration with the (JavaPlugin, DependencyContainer) constructor and one bean per type")
	void shape() throws NoSuchMethodException {
		assertTrue(ChopperModuleConfig.class.isAnnotationPresent(Configuration.class));
		assertNotNull(ChopperModuleConfig.class.getConstructor(JavaPlugin.class, DependencyContainer.class));
		assertEquals(1L, Arrays.stream(ChopperModuleConfig.class.getDeclaredMethods())
		                       .filter(m -> m.isAnnotationPresent(Bean.class))
		                       .filter(m -> m.getReturnType() == FlightService.class).count());
		assertEquals(1L, Arrays.stream(ChopperModuleConfig.class.getDeclaredMethods())
		                       .filter(m -> m.isAnnotationPresent(Bean.class))
		                       .filter(m -> m.getReturnType() == ChopperController.class).count());
		assertEquals(1L, Arrays.stream(ChopperModuleConfig.class.getDeclaredMethods())
		                       .filter(m -> m.isAnnotationPresent(PostConstruct.class)).count());
	}

	@Test
	@DisplayName("flightService_isLifecycleBean: the FlightService bean is a BeanLifecycle (onClear on /glw reload, onShutdown on disable, P-BODY-3)")
	void flightService_isLifecycleBean() {
		FlightService service = config().flightService();

		assertInstanceOf(BeanLifecycle.class, service);
	}

	@Test
	@DisplayName("flightService registers its damage protection once, owned by the plugin")
	void flightService_registersProtectionOnce() {
		config().flightService();

		verify(bukkit.pluginManager(), times(1)).registerEvents(any(Listener.class), eq(plugin));
	}

	@Test
	@DisplayName("the controller bean is built from the module's beans")
	@SuppressWarnings("unchecked")
	void chopperControllerBean_isBuilt() {
		ChopperController controller = config().chopperController(mock(CopLoader.class), mock(CopManager.class),
		                                                           mock(CopRadio.class), mock(ChaseArcs.class),
		                                                           mock(CrimeService.class), mock(WantedMessages.class),
		                                                           mock(UserManager.class), flight, models);

		assertNotNull(controller);
	}

	@Test
	@DisplayName("settingsOf: the loaded chopper settings; DEFAULT with no provider loaded or no chopper section")
	void settingsOf_fallsBackToDefault() {
		CopLoader        loader   = mock(CopLoader.class);
		CopConfigProvider provider = mock(CopConfigProvider.class);
		ChopperSettings  custom   = settings(40.0, 0.0, 30.0, List.of());

		when(loader.getLoadedProvider()).thenReturn(null);
		assertSame(ChopperSettings.DEFAULT, ChopperModuleConfig.settingsOf(loader));

		when(loader.getLoadedProvider()).thenReturn(provider);
		when(provider.getChopperSettings()).thenReturn(null);
		assertSame(ChopperSettings.DEFAULT, ChopperModuleConfig.settingsOf(loader));

		when(provider.getChopperSettings()).thenReturn(custom);
		assertSame(custom, ChopperModuleConfig.settingsOf(loader));
	}

	// ------------------------------------------------------------------ parts

	@Test
	@DisplayName("partsFromSettings: the 3 default parts -> 3 FlightParts with materials, offsets and the small flag")
	void partsFromSettings() {
		List<FlightPart> parts = ChopperModuleConfig.parts(ChopperSettings.DEFAULT);

		assertEquals(3, parts.size());
		assertEquals(Material.GRAY_CONCRETE, parts.get(0).item().getType());
		assertEquals(Material.GRAY_CONCRETE, parts.get(1).item().getType());
		assertEquals(Material.IRON_TRAPDOOR, parts.get(2).item().getType());
		assertEquals(0.0, parts.get(0).up(), 1e-9);
		assertEquals(0.2, parts.get(1).up(), 1e-9);
		assertEquals(-1.4, parts.get(1).forward(), 1e-9);
		assertEquals(0.9, parts.get(2).up(), 1e-9);
		assertFalse(parts.get(0).small());
		assertTrue(parts.get(1).small());
		assertFalse(parts.get(2).small());
	}

	@Test
	@DisplayName("partsFromSettings: an unknown material skips that part with exactly one warning naming it")
	void unknownMaterialSkippedWithOneWarning() {
		List<FlightPart> parts = ChopperModuleConfig.parts(settings(List.of(
				part("GRAY_CONCRETE", 0, 0.0, 0.0, false), part("NOT_A_MATERIAL", 0, 0.2, -1.4, true),
				part("IRON_TRAPDOOR", 0, 0.9, 0.0, false))));

		assertEquals(2, parts.size());
		assertEquals(Material.GRAY_CONCRETE, parts.get(0).item().getType());
		assertEquals(Material.IRON_TRAPDOOR, parts.get(1).item().getType());
		assertEquals(1, warnings.size());
		assertTrue(warnings.get(0).contains("NOT_A_MATERIAL"), warnings.get(0));
	}

	@Test
	@DisplayName("partsAreItemStacksWithCustomModelData: cmd 1001 sets it on the meta, cmd 0 sets none (A9)")
	void partsAreItemStacksWithCustomModelData() {
		List<FlightPart> parts = ChopperModuleConfig.parts(settings(List.of(
				new Part("IRON_TRAPDOOR", 1001, 0.4, 0.9, -0.3, false), part("GRAY_CONCRETE", 0, 0.0, 0.0, false))));

		ItemMeta withModel = parts.get(0).item().getItemMeta();
		assertTrue(withModel.hasCustomModelData());
		assertEquals(1001, withModel.getCustomModelData());
		assertEquals(0.4, parts.get(0).right(), 1e-9);
		assertEquals(0.9, parts.get(0).up(), 1e-9);
		assertEquals(-0.3, parts.get(0).forward(), 1e-9);
		assertFalse(parts.get(1).item().getItemMeta().hasCustomModelData());
	}

	@Test
	@DisplayName("an empty parts list is one hitbox-only part (null item at the pivot) so the chopper stays shootable")
	void emptyParts_isHitboxOnly() {
		List<FlightPart> parts = ChopperModuleConfig.parts(settings(List.of()));

		assertEquals(1, parts.size());
		assertNull(parts.get(0).item());
		assertEquals(0.0, parts.get(0).right(), 1e-9);
		assertEquals(0.0, parts.get(0).up(), 1e-9);
		assertEquals(0.0, parts.get(0).forward(), 1e-9);
		assertFalse(parts.get(0).small());
	}

	@Test
	@DisplayName("every part unknown: hitbox-only single part, one warning per unknown part")
	void allPartsUnknown_isHitboxOnly() {
		List<FlightPart> parts = ChopperModuleConfig.parts(settings(List.of(
				part("NOPE_ONE", 0, 0.0, 0.0, false), part("NOPE_TWO", 0, 0.0, 0.0, false))));

		assertEquals(1, parts.size());
		assertNull(parts.get(0).item());
		assertEquals(2, warnings.size());
	}

	@Test
	@DisplayName("a lower-case material name resolves like the cops.yml loaders do (XMaterial, case-insensitive)")
	void lowerCaseMaterial_resolves() {
		List<FlightPart> parts = ChopperModuleConfig.parts(settings(List.of(part("iron_trapdoor", 0, 0.9, 0.0, false))));

		assertEquals(1, parts.size());
		assertEquals(Material.IRON_TRAPDOOR, parts.get(0).item().getType());
		assertTrue(warnings.isEmpty());
	}

	// ------------------------------------------------------------------ launcher

	@Test
	@DisplayName("launcherUsesHoverPilotAndHelicopter: spawn(centre, helicopter(), parts, HoverPilot) and the body is a FlightChopperBody")
	@SuppressWarnings("unchecked")
	void launcherUsesHoverPilotAndHelicopter() {
		FlightBody body = mock(FlightBody.class);
		UUID       id   = UUID.randomUUID();
		when(body.id()).thenReturn(id);
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.of(body));
		BiFunction<Location, Supplier<Location>, Optional<ChopperBody>> launcher =
				launcher(flight, models, () -> ChopperSettings.DEFAULT);
		Location centre = centre();

		Optional<ChopperBody> made = launcher.apply(centre, () -> null);

		ArgumentCaptor<Location>         at     = ArgumentCaptor.forClass(Location.class);
		ArgumentCaptor<FlightProfile>    profile = ArgumentCaptor.forClass(FlightProfile.class);
		ArgumentCaptor<List<FlightPart>> parts  = ArgumentCaptor.forClass(List.class);
		ArgumentCaptor<FlightPilot>      pilot  = ArgumentCaptor.forClass(FlightPilot.class);
		verify(flight, times(1)).spawn(at.capture(), profile.capture(), parts.capture(), pilot.capture());
		assertSame(centre, at.getValue());
		assertEquals(FlightProfile.helicopter(), profile.getValue());
		assertEquals(3, spawnedParts(parts).size());
		assertInstanceOf(HoverPilot.class, pilot.getValue());
		assertTrue(made.isPresent());
		assertInstanceOf(FlightChopperBody.class, made.get());
		assertEquals(id, made.get().id());
	}

	@Test
	@DisplayName("a spawn that returns empty (unloaded chunk, blocked box) is an empty launch: the controller retries next tick")
	void launcher_emptySpawn() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.empty());

		assertTrue(launcher(flight, models, () -> ChopperSettings.DEFAULT).apply(centre(), () -> null).isEmpty());
		assertTrue(warnings.isEmpty(), "a plain retry logs nothing: " + warnings);
	}

	@Test
	@DisplayName("launcher_hoverPilotArgs: the HoverPilot gets (anchors, Above, Orbit_Radius, Orbit_Seconds) in that order")
	@SuppressWarnings("unchecked")
	void launcher_hoverPilotArgs() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.of(mock(FlightBody.class)));
		Supplier<Location> anchors = () -> null;
		List<List<?>>      args    = new ArrayList<>();

		try (MockedConstruction<HoverPilot> built = mockConstruction(HoverPilot.class,
		                                                             (pilot, context) -> args.add(new ArrayList<>(context.arguments())))) {
			launcher(flight, models, () -> settings(25.0, 12.0, 45.0, List.of())).apply(centre(), anchors);
		}

		assertEquals(1, args.size());
		assertSame(anchors, args.get(0).get(0));
		assertEquals(List.of(25.0, 12.0, 45.0), args.get(0).subList(1, 4));
	}

	@Test
	@DisplayName("a part outside the box (IllegalArgumentException from spawn) is an empty launch and one warning however often it retries")
	void launcher_spawnThrows() {
		when(flight.spawn(any(), any(), any(), any())).thenThrow(new IllegalArgumentException("part outside the box"));
		BiFunction<Location, Supplier<Location>, Optional<ChopperBody>> launcher =
				launcher(flight, models, () -> ChopperSettings.DEFAULT);

		assertTrue(launcher.apply(centre(), () -> null).isEmpty());
		assertTrue(launcher.apply(centre(), () -> null).isEmpty());

		assertEquals(1, warnings.size());
	}

	@Test
	@DisplayName("judge-fix r1: an unknown material warns once per launcher however often the launch retries (P-CH-10)")
	void launcher_unknownMaterialWarnsOnce() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.empty());
		ChopperSettings configured = settings(List.of(part("NOT_A_MATERIAL", 0, 0.0, 0.0, false)));
		BiFunction<Location, Supplier<Location>, Optional<ChopperBody>> launcher =
				launcher(flight, models, () -> configured);

		launcher.apply(centre(), () -> null);
		launcher.apply(centre(), () -> null);
		launcher.apply(centre(), () -> null);

		assertEquals(1, warnings.size(), warnings.toString());
	}

	@Test
	@DisplayName("judge-fix r1: an AIR part with Custom_Model_Data > 0 is skipped as unknown, never an NPE")
	void airPartWithModelData_isSkipped() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.of(mock(FlightBody.class)));
		ChopperSettings configured = settings(List.of(new Part("AIR", 7, 0.0, 0.0, 0.0, false)));

		assertDoesNotThrow(() -> launcher(flight, models, () -> configured).apply(centre(), () -> null));
	}

	@Test
	@DisplayName("settings are read on every launch (reload-safe): the second launch sees the new parts")
	@SuppressWarnings("unchecked")
	void launcher_readsSettingsPerLaunch() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.of(mock(FlightBody.class)));
		AtomicReference<ChopperSettings> current = new AtomicReference<>(ChopperSettings.DEFAULT);
		BiFunction<Location, Supplier<Location>, Optional<ChopperBody>> launcher =
				launcher(flight, models, current::get);

		launcher.apply(centre(), () -> null);
		current.set(settings(List.of(part("IRON_TRAPDOOR", 0, 0.9, 0.0, false))));
		launcher.apply(centre(), () -> null);

		ArgumentCaptor<List<FlightPart>> parts = ArgumentCaptor.forClass(List.class);
		verify(flight, times(2)).spawn(any(), any(), parts.capture(), any());
		assertEquals(3, parts.getAllValues().get(0).size());
		assertEquals(1, parts.getAllValues().get(1).size());
	}

	@Test
	@DisplayName("partModelData_fromBuiltItems: parts with cmd 1001, 0, 0 -> the body reports [1001, 0, 0] (launch debug line, cnc23-CH-11)")
	@SuppressWarnings("unchecked")
	void partModelData_fromBuiltItems() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.of(mock(FlightBody.class)));
		ChopperSettings configured = settings(List.of(part("IRON_TRAPDOOR", 1001, 0.9, 0.0, false),
		                                             part("GRAY_CONCRETE", 0, 0.0, 0.0, false),
		                                             part("GRAY_CONCRETE", 0, 0.2, -1.4, true)));

		ChopperBody body = launcher(flight, models, () -> configured).apply(centre(), () -> null).orElseThrow();

		assertEquals(List.of(1001, 0, 0), body.partModelData());
		ArgumentCaptor<List<FlightPart>> parts = ArgumentCaptor.forClass(List.class);
		verify(flight).spawn(any(), any(), parts.capture(), any());
		assertEquals(1001, modelData(parts.getValue().get(0)));
	}

	@Test
	@DisplayName("a hitbox-only chopper reports model data [0]")
	@SuppressWarnings("unchecked")
	void partModelData_hitboxOnly() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.of(mock(FlightBody.class)));

		ChopperBody body = launcher(flight, models, () -> settings(List.of())).apply(centre(), () -> null).orElseThrow();

		assertEquals(List.of(0), body.partModelData());
	}

	@Test
	@DisplayName("the pilot holds `Above` over the anchor and orbits at `Orbit_Radius` (no orbit when the radius is 0)")
	@SuppressWarnings("unchecked")
	void launcher_pilotFollowsSettings() {
		when(flight.spawn(any(), any(), any(), any())).thenReturn(Optional.of(mock(FlightBody.class)));
		Location                        anchor  = new Location(world, 10, 70, 10);
		AtomicInteger                   reads   = new AtomicInteger();
		Supplier<Location>              anchors = () -> {
			reads.incrementAndGet();
			return anchor;
		};
		FlightProfile                   profile = FlightProfile.helicopter();
		ArgumentCaptor<FlightPilot>     pilot   = ArgumentCaptor.forClass(FlightPilot.class);

		// above 25, orbit radius 12: on station (y = anchor + 25) the vertical input is zero, the orbit still drives it
		launcher(flight, models, () -> settings(25.0, 12.0, 30.0, List.of())).apply(centre(), anchors);
		verify(flight, times(1)).spawn(any(), any(), any(), pilot.capture());
		FlightInput orbiting = pilot.getValue().sample(new FlightState(10, 95, 10, 0, 0, 0, 0, 0, 0, 0, 0), profile);
		assertTrue(reads.get() >= 1, "the controller's anchor supplier feeds the pilot");
		assertEquals(0.0, orbiting.vertical(), 1e-9);
		assertTrue(Math.abs(orbiting.forward()) + Math.abs(orbiting.strafe()) > 0.0);

		// above 40, no orbit: climbs to anchor + 40 and holds the column
		launcher(flight, models, () -> settings(40.0, 0.0, 30.0, List.of())).apply(centre(), anchors);
		verify(flight, times(2)).spawn(any(), any(), any(), pilot.capture());
		FlightInput holding = pilot.getValue().sample(new FlightState(10, 95, 10, 0, 0, 0, 0, 0, 0, 0, 0), profile);
		assertTrue(holding.vertical() > 0.0);
		assertEquals(0.0, holding.forward(), 1e-9);
		assertEquals(0.0, holding.strafe(), 1e-9);
	}

	// ------------------------------------------------------------------ hooks

	@Test
	@DisplayName("installsHooksOnce: one AI tick hook, one shutdown hook, one air-unit source, start() once, each calling the controller")
	@SuppressWarnings({"unchecked", "rawtypes"})
	void installsHooksOnce() {
		CopManager        manager    = mock(CopManager.class);
		ChopperController controller = mock(ChopperController.class);
		when(container.getInstance(CopManager.class)).thenReturn(manager);
		when(container.getInstance(ChopperController.class)).thenReturn(controller);
		UUID           playerId = UUID.randomUUID();
		List<Location> air      = List.of(centre());
		when(controller.locationsOf(playerId)).thenReturn(air);

		config().installChopper();

		ArgumentCaptor<BiConsumer> tick = ArgumentCaptor.forClass(BiConsumer.class);
		verify(manager, times(1)).addAiTickHook(tick.capture());
		Player   player = mock(Player.class);
		CopGroup group  = mock(CopGroup.class);
		tick.getValue().accept(player, group);
		verify(controller).tick(player, group);

		ArgumentCaptor<Runnable> shutdown = ArgumentCaptor.forClass(Runnable.class);
		verify(manager, times(1)).addShutdownHook(shutdown.capture());
		verify(controller, never()).endAll();
		shutdown.getValue().run();
		verify(controller, times(1)).endAll();

		ArgumentCaptor<Function> source = ArgumentCaptor.forClass(Function.class);
		verify(manager, times(1)).addAirUnitSource(source.capture());
		assertSame(air, source.getValue().apply(playerId));

		verify(controller, times(1)).start();
	}

	@Test
	@DisplayName("shutdown_removesEveryBody: the shutdown hook is endAll (every body removed on /glw reload and disable), nothing else removes bodies twice")
	@SuppressWarnings({"unchecked", "rawtypes"})
	void shutdown_removesEveryBody() {
		CopManager        manager    = mock(CopManager.class);
		ChopperController controller = mock(ChopperController.class);
		when(container.getInstance(CopManager.class)).thenReturn(manager);
		when(container.getInstance(ChopperController.class)).thenReturn(controller);
		ChopperModuleConfig config = config();
		config.installChopper();
		ArgumentCaptor<Runnable> shutdown = ArgumentCaptor.forClass(Runnable.class);
		verify(manager).addShutdownHook(shutdown.capture());

		shutdown.getValue().run();
		shutdown.getValue().run();

		verify(controller, times(2)).endAll();
		verify(controller, never()).standDown(any());
	}

	@Test
	@DisplayName("rayTargets_followTheControllerLifecycle: one provider after install and after a reload, none after a shutdown")
	void rayTargets_followTheControllerLifecycle() {
		Set<Object> registered = new HashSet<>();
		doAnswer(a -> registered.add(a.getArgument(1))).when(bukkit.servicesManager())
				.register(eq(RayTargetProvider.class), any(), eq(plugin), any(ServicePriority.class));
		doAnswer(a -> registered.remove(a.getArgument(1))).when(bukkit.servicesManager())
				.unregister(eq(RayTargetProvider.class), any());
		when(plugin.getServer()).thenReturn(bukkit.server());

		ChopperController controller = new ChopperController(plugin, () -> null, mock(CopManager.class), null, null,
		                                                     null, null, player -> 0, () -> 0L,
		                                                     (type, centre, anchor) -> Optional.empty());
		when(container.getInstance(CopManager.class)).thenReturn(mock(CopManager.class));
		when(container.getInstance(ChopperController.class)).thenReturn(controller);

		config().installChopper();
		assertEquals(1, registered.size());
		assertTrue(controller.rayTargetsRegistered());

		BeanLifecycle bean = assertInstanceOf(BeanLifecycle.class, controller,
		                                      "the provider follows the controller bean's lifecycle");
		bean.onPreClear();
		bean.onClear();
		bean.onInitialize(false);
		assertEquals(1, registered.size(), "one provider after a reload");
		assertTrue(controller.rayTargetsRegistered());

		bean.onShutdown();
		assertTrue(registered.isEmpty(), "no provider after a disable");
		assertFalse(controller.rayTargetsRegistered());
	}

	/** The chopper settings of the shipped cops.yml. */
	private ChopperSettings shipped() throws Exception {
		String yaml;
		try (java.io.InputStream in = java.util.Objects.requireNonNull(
				getClass().getClassLoader().getResourceAsStream("copsncrooks/cops.yml"))) {
			yaml = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
		org.luckyraven.keystone.persistence.config.ConfigReport report = new org.luckyraven.keystone.persistence.config.ConfigReport();
		org.luckyraven.keystone.persistence.config.ConfigDocument document = new org.luckyraven.keystone.persistence.config.ConfigParser()
				.parse(java.nio.file.Path.of("cops.yml"), new java.io.StringReader(yaml), report);
		CopConfigProvider provider = new org.luckyraven.gangland.copsncrooks.npc.police.config.YamlCopConfigProvider(
				org.luckyraven.keystone.persistence.config.NodeReader.of(document.root(), report), report, null, null);
		return provider.getChopperSettings();
	}

	@Test
	@DisplayName("modelOf: the shipped cops.yml resolves to police_chopper")
	void modelOf_bundledCopsYml() throws Exception {
		ChopperSettings settings = shipped();

		assertEquals(Optional.of("police_chopper"),
		             modelOf(settings, service(true, "police_chopper"), new HashSet<>()));
		assertEquals(Optional.of("heavy_chopper"),
		             ChopperModuleConfig.modelOf(settings.type(2), settings, service(true, "heavy_chopper"),
		                                         new HashSet<>()));
	}
}
