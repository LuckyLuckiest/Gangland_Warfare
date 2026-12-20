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

		new FurnitureRemoveCommand(plugin, tree, parent, service)
				.getAction().accept(null, player, new String[]{"furniture", "remove"});

		verify(service).removeNearest(eq(here), anyDouble());
		assertEquals("removed sofa", sentOnce());
	}

	@Test
	@DisplayName("remove with nothing near says so")
	void remove_nothingNear() {
		when(service.removeNearest(any(), anyDouble())).thenReturn(Optional.empty());

		new FurnitureRemoveCommand(plugin, tree, parent, service)
				.getAction().accept(null, player, new String[]{"furniture", "remove"});

		assertEquals("nothing near", sentOnce());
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
				Messages.FURNITURE_PLACE_FAILED, Messages.FURNITURE_NOTHING_NEAR);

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
