package org.luckyraven.gangland.command.sub.furniture;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.ModelsFile;
import org.luckyraven.gangland.support.FakeMessageProvider;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.model.furniture.Furniture;
import org.luckyraven.keystone.model.furniture.FurnitureService;
import org.luckyraven.keystone.result.Result;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Furniture commands: Gangland only wires Keystone's FurnitureService")
class FurnitureCommandTest {

	@TempDir
	Path tempDir;

	private JavaPlugin       plugin;
	private Tree<Argument>   tree;
	private Argument         parent;
	private FurnitureService service;
	private ModelsFile       modelsFile;
	private Player           player;
	private Location         spot;

	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();
		when(Bukkit.getServer().getPluginManager()).thenReturn(mock(PluginManager.class));
		SettingsFixture.initializeMinimal(tempDir);
		Messages.init(new FakeMessageProvider()
				.withString("Commands.Prefix", "").withString("Errors.Prefix", "")
				.withString("Commands.Furniture.Placed", "placed %model%")
				.withString("Commands.Furniture.Removed", "removed %model%")
				.withString("Errors.Furniture.Unknown_Model", "unknown %model%")
				.withString("Errors.Furniture.Look_At_Block", "look at a block")
				.withString("Errors.Furniture.Unsupported", "not supported here")
				.withString("Errors.Furniture.Place_Failed", "could not place %model%")
				.withString("Errors.Furniture.Nothing_Near", "nothing near"));

		plugin     = mock(JavaPlugin.class);
		tree       = new Tree<>();
		parent     = new Argument(plugin, "furniture", tree);
		tree.add(parent.getNode());
		service    = mock(FurnitureService.class);
		modelsFile = mock(ModelsFile.class);
		models     = mock(org.luckyraven.keystone.model.ModelService.class);
		player     = mock(Player.class);
		spot       = new Location(mock(World.class), 10.5, 64, -3.5);

		when(player.getLocation()).thenReturn(new Location(mock(World.class), 1, 64, 1, 100f, 0f));
	}

	private static Argument modelArgument(Argument command) {
		return command.getNode().getChildren().get(0).getData();
	}

	private void place(String model) {
		modelArgument(new FurniturePlaceCommand(plugin, tree, parent, service, modelsFile))
				.getAction().accept(null, player, new String[]{"furniture", "place", model});
	}

	private String sentOnce() {
		var captor = org.mockito.ArgumentCaptor.forClass(String.class);
		verify(player).sendMessage(captor.capture());
		return captor.getValue();
	}

	@Test
	@DisplayName("place with a block in view calls the service with the snapped spot and yaw, then says placed")
	void place_blockInView_callsService() {
		when(service.place(anyString(), any(), anyFloat()))
				.thenReturn(Result.ok(new Furniture(UUID.randomUUID(), "sofa", UUID.randomUUID(), 0, 0, 0, 0f)));

		try (var statics = mockStatic(FurnitureService.class)) {
			statics.when(() -> FurnitureService.spotLookedAt(player, 5)).thenReturn(Optional.of(spot));
			statics.when(() -> FurnitureService.facingYaw(100f)).thenReturn(270f);

			place("sofa");
		}

		verify(service).place("sofa", spot, 270f);
		assertEquals("placed sofa", sentOnce());
	}

	@Test
	@DisplayName("place with no block in view says look at a block and never calls place")
	void place_noBlock_doesNotPlace() {
		try (var statics = mockStatic(FurnitureService.class)) {
			statics.when(() -> FurnitureService.spotLookedAt(player, 5)).thenReturn(Optional.empty());

			place("sofa");
		}

		verify(service, never()).place(anyString(), any(), anyFloat());
		assertEquals("look at a block", sentOnce());
	}

	@Test
	@DisplayName("a failed place names its reason by the fault code")
	void place_failure_isNamedByCode() {
		assertEquals("unknown sofa", placeFailing("model.unknown"));
		assertEquals("not supported here", placeFailing("model.display.unavailable"));
		assertEquals("could not place sofa", placeFailing("model.spawn.failed"));
	}

	private String placeFailing(String code) {
		Player fresh = mock(Player.class);
		when(fresh.getLocation()).thenReturn(new Location(mock(World.class), 1, 64, 1, 100f, 0f));
		when(service.place(anyString(), any(), anyFloat()))
				.thenReturn(Result.fail(Fault.userError(code, "x")));

		try (var statics = mockStatic(FurnitureService.class)) {
			statics.when(() -> FurnitureService.spotLookedAt(fresh, 5)).thenReturn(Optional.of(spot));
			statics.when(() -> FurnitureService.facingYaw(anyFloat())).thenReturn(0f);

			modelArgument(new FurniturePlaceCommand(plugin, tree, parent, service, modelsFile))
					.getAction().accept(null, fresh, new String[]{"furniture", "place", "sofa"});
		}

		var captor = org.mockito.ArgumentCaptor.forClass(String.class);
		verify(fresh).sendMessage(captor.capture());
		return captor.getValue();
	}

	@Test
	@DisplayName("remove asks for the nearest piece within three blocks of the player")
	void remove_sendsRemovedOrNothingNear() {
		Location here = player.getLocation();
		when(service.removeNearest(here, 3))
				.thenReturn(Optional.of(new Furniture(UUID.randomUUID(), "sofa", UUID.randomUUID(), 0, 0, 0, 0f)));

		new FurnitureRemoveCommand(plugin, tree, parent, service, models)
				.getAction().accept(null, player, new String[]{"furniture", "remove"});

		verify(service).removeNearest(eq(here), anyDouble());
		assertEquals("removed sofa", sentOnce());
	}

	@Test
	@DisplayName("remove with nothing near says so")
	void remove_nothingNear() {
		when(service.removeNearest(any(), anyDouble())).thenReturn(Optional.empty());

		new FurnitureRemoveCommand(plugin, tree, parent, service, models)
				.getAction().accept(null, player, new String[]{"furniture", "remove"});

		assertEquals("nothing near", sentOnce());
	}

	// --- list and remove by id (owner ruling 21 Dec 2026: staff see every saved piece and remove any from anywhere) --

	private static final UUID LOADED = UUID.fromString("11111111-0000-0000-0000-000000000001");
	private static final UUID GONE   = UUID.fromString("22222222-0000-0000-0000-000000000002");

	private final Furniture drawn   = new Furniture(UUID.fromString("abcd1234-0000-0000-0000-000000000001"), "sofa",
	                                                LOADED, 10.5, 64, -3.5, 0f);
	private final Furniture missing = new Furniture(UUID.fromString("abcd5678-0000-0000-0000-000000000002"), "lamp",
	                                                LOADED, 1, 2, 3, 0f);
	private final Furniture away    = new Furniture(UUID.fromString("ffff0000-0000-0000-0000-000000000003"), "chair",
	                                                GONE, -7.2, 70, 8, 0f);
	private final Furniture waiting = new Furniture(UUID.fromString("eeee0000-0000-0000-0000-000000000004"), "table",
	                                                LOADED, 100, 65, 100, 0f);

	private org.luckyraven.keystone.model.ModelService models;

	private void stubPieces(Furniture... pieces) {
		when(service.all()).thenReturn(List.of(pieces));
		when(service.isDrawn(drawn.id())).thenReturn(true);
		when(models.has("sofa")).thenReturn(true);
		when(models.has("chair")).thenReturn(true);
		when(models.has("table")).thenReturn(true);
		when(models.has("lamp")).thenReturn(false);
	}

	private static World world(String name) {
		World world = mock(World.class);
		when(world.getName()).thenReturn(name);
		return world;
	}

	private void withWorlds(Runnable body) {
		World overworld = world("world");
		when(Bukkit.getWorld(LOADED)).thenReturn(overworld);
		when(Bukkit.getWorld(GONE)).thenReturn(null);
		body.run();
	}

	private List<String> sentAll(org.bukkit.command.CommandSender sender) {
		var captor = org.mockito.ArgumentCaptor.forClass(String.class);
		verify(sender, org.mockito.Mockito.atLeastOnce()).sendMessage(captor.capture());
		return captor.getAllValues();
	}

	private void initListMessages() {
		Messages.init(new FakeMessageProvider()
				.withString("Commands.Prefix", "").withString("Errors.Prefix", "")
				.withString("Commands.Furniture.Removed", "removed %model% in %world% at %x% %y% %z%")
				.withString("Commands.Furniture.List_Line", "%id% %model% %world% %x% %y% %z% %state%")
				.withString("Commands.Furniture.State.Drawn", "drawn")
				.withString("Commands.Furniture.State.Model_Missing", "model missing")
				.withString("Commands.Furniture.State.World_Not_Loaded", "world not loaded")
				.withString("Commands.Furniture.State.Not_Drawn", "not drawn")
				.withString("Errors.Furniture.List_Empty", "no furniture")
				.withString("Errors.Furniture.Id_Too_Short", "too short")
				.withString("Errors.Furniture.Id_Unknown", "unknown id %id%")
				.withString("Errors.Furniture.Id_Ambiguous", "ambiguous %id%")
				.withString("Errors.Permissions.Page_Out_Of_Range", "page %page% of %max%")
				.withString("Errors.Player.Not_Player", "players only"));
	}

	private Argument listPage() {
		return new FurnitureListCommand(plugin, tree, parent, service, models).getNode().getChildren().get(0).getData();
	}

	private void list(org.bukkit.command.CommandSender sender) {
		new FurnitureListCommand(plugin, tree, parent, service, models)
				.getAction().accept(null, sender, new String[]{"furniture", "list"});
	}

	private Argument removeById() {
		return new FurnitureRemoveCommand(plugin, tree, parent, service, models).getNode().getChildren().get(0).getData();
	}

	private void removeId(org.bukkit.command.CommandSender sender, String id) {
		removeById().getAction().accept(null, sender, new String[]{"furniture", "remove", id});
	}

	@Test
	@DisplayName("list shows every piece: short id, model, world or 'world not loaded', block coordinates and state")
	void list_linesAndStates() {
		initListMessages();
		stubPieces(drawn, missing, away, waiting);
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);

		withWorlds(() -> list(console));

		List<String> sent = sentAll(console);
		assertTrue(sent.contains("abcd1234 sofa world 10 64 -4 drawn"), sent::toString);
		assertTrue(sent.contains("abcd5678 lamp world 1 2 3 model missing"), sent::toString);
		assertTrue(sent.contains("ffff0000 chair world not loaded -8 70 8 world not loaded"), sent::toString);
		assertTrue(sent.contains("eeee0000 table world 100 65 100 not drawn"), sent::toString);
	}

	@Test
	@DisplayName("list pages seven lines at a time and refuses a page past the end")
	void list_pages() {
		initListMessages();
		Furniture[] many = new Furniture[9];
		for (int i = 0; i < many.length; i++)
			many[i] = new Furniture(UUID.randomUUID(), "sofa", LOADED, i, 64, 0, 0f);
		stubPieces(many);
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);
		var late    = mock(org.bukkit.command.ConsoleCommandSender.class);

		withWorlds(() -> {
			listPage().getAction().accept(null, console, new String[]{"furniture", "list", "2"});
			listPage().getAction().accept(null, late, new String[]{"furniture", "list", "3"});
		});

		long lines = sentAll(console).stream().filter(line -> line.endsWith("not drawn")).count();
		assertEquals(2, lines);
		assertEquals(List.of("page 3 of 2"), sentAll(late));
	}

	@Test
	@DisplayName("list with no saved piece says so")
	void list_empty() {
		initListMessages();
		stubPieces();
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);

		list(console);

		assertEquals(List.of("no furniture"), sentAll(console));
	}

	@Test
	@DisplayName("remove by full id removes that piece from anywhere and names model, world and coordinates")
	void remove_byFullId() {
		initListMessages();
		stubPieces(drawn, missing, away);
		when(service.remove(away.id())).thenReturn(Optional.of(away));
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);

		withWorlds(() -> removeId(console, away.id().toString().toUpperCase()));

		verify(service).remove(away.id());
		assertEquals(List.of("removed chair in world not loaded at -8 70 8"), sentAll(console));
	}

	@Test
	@DisplayName("remove by a unique prefix of four or more characters removes that piece")
	void remove_byUniquePrefix() {
		initListMessages();
		stubPieces(drawn, missing, away);
		when(service.remove(drawn.id())).thenReturn(Optional.of(drawn));

		withWorlds(() -> removeId(player, "abcd1"));

		verify(service).remove(drawn.id());
		assertEquals("removed sofa in world at 10 64 -4", sentOnce());
	}

	@Test
	@DisplayName("an ambiguous prefix removes nothing and lists the matches with their full ids")
	void remove_ambiguousPrefix() {
		initListMessages();
		stubPieces(drawn, missing, away);
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);

		withWorlds(() -> removeId(console, "abcd"));

		verify(service, never()).remove(any(UUID.class));
		List<String> sent = sentAll(console);
		assertEquals("ambiguous abcd", sent.get(0));
		assertTrue(sent.contains(drawn.id() + " sofa world 10 64 -4 drawn"), sent::toString);
		assertTrue(sent.contains(missing.id() + " lamp world 1 2 3 model missing"), sent::toString);
		assertEquals(3, sent.size());
	}

	@Test
	@DisplayName("an id no piece has says so and removes nothing")
	void remove_unknownId() {
		initListMessages();
		stubPieces(drawn);
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);

		removeId(console, "9999");

		verify(service, never()).remove(any(UUID.class));
		assertEquals(List.of("unknown id 9999"), sentAll(console));
	}

	@Test
	@DisplayName("a prefix shorter than four characters is refused")
	void remove_shortPrefixRefused() {
		initListMessages();
		stubPieces(drawn);
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);

		removeId(console, "abc");

		verify(service, never()).remove(any(UUID.class));
		assertEquals(List.of("too short"), sentAll(console));
	}

	@Test
	@DisplayName("remove's id completes to the short ids of the saved pieces")
	void remove_tabCompletion_listsShortIds() {
		stubPieces(drawn, away);

		assertEquals(List.of("abcd1234", "ffff0000"), removeById().getArgumentString(player));
	}

	@Test
	@DisplayName("the console may run furniture; place and the nearest remove still answer players only")
	void console_allowedButPlayerVerbsRefuse() {
		initListMessages();
		var console = mock(org.bukkit.command.ConsoleCommandSender.class);
		var manager = new org.luckyraven.gangland.command.data.InformationManager();
		manager.processCommands();
		org.luckyraven.gangland.command.Command.setInformationManager(manager);
		stubPieces();

		var command = new FurnitureCommand(plugin, service, modelsFile, models);

		assertTrue(!command.isUser(), "the furniture command must not be players-only");

		new FurnitureRemoveCommand(plugin, tree, parent, service, models)
				.getAction().accept(null, console, new String[]{"furniture", "remove"});
		modelArgument(new FurniturePlaceCommand(plugin, tree, parent, service, modelsFile))
				.getAction().accept(null, console, new String[]{"furniture", "place", "sofa"});

		assertEquals(List.of("players only", "players only"), sentAll(console));
		verify(service, never()).removeNearest(any(), anyDouble());
	}

	@Test
	@DisplayName("tab completion of place lists the ids of models.yml")
	void place_tabCompletion_listsModelIds() {
		when(modelsFile.ids()).thenReturn(Set.of("sofa"));

		Argument model = modelArgument(new FurniturePlaceCommand(plugin, tree, parent, service, modelsFile));

		assertEquals(List.of("sofa"), model.getArgumentString(player));
	}

	@Test
	@DisplayName("every furniture message resolves in both bundled languages")
	void messages_resolveInEnAndEs() throws java.io.IOException {
		List<Messages> added = List.of(Messages.FURNITURE_PLACED, Messages.FURNITURE_REMOVED,
				Messages.FURNITURE_UNKNOWN_MODEL, Messages.FURNITURE_LOOK_AT_BLOCK, Messages.FURNITURE_UNSUPPORTED,
				Messages.FURNITURE_PLACE_FAILED, Messages.FURNITURE_NOTHING_NEAR, Messages.FURNITURE_LIST_LINE,
				Messages.FURNITURE_STATE_DRAWN, Messages.FURNITURE_STATE_MODEL_MISSING,
				Messages.FURNITURE_STATE_WORLD_NOT_LOADED, Messages.FURNITURE_STATE_NOT_DRAWN,
				Messages.FURNITURE_LIST_EMPTY, Messages.FURNITURE_ID_TOO_SHORT, Messages.FURNITURE_ID_UNKNOWN,
				Messages.FURNITURE_ID_AMBIGUOUS);

		for (String file : List.of("/message/message_en.yml", "/message/message_es.yml")) {
			YamlConfiguration yaml;
			try (Reader reader = new InputStreamReader(FurnitureCommandTest.class.getResourceAsStream(file),
			                                           StandardCharsets.UTF_8)) {
				yaml = YamlConfiguration.loadConfiguration(reader);
			}
			for (Messages message : added) {
				assertTrue(yaml.isString(message.getPath()), file + " lacks " + message.getPath());
			}
		}
	}
}
