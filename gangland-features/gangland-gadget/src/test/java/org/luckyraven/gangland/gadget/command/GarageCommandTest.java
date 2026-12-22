package org.luckyraven.gangland.gadget.command;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.command.data.InformationManager;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.gadget.car.garage.Garage;
import org.luckyraven.gangland.gadget.car.garage.GarageMechanics;
import org.luckyraven.gangland.gadget.car.garage.GarageMenu;
import org.luckyraven.gangland.gadget.car.garage.GarageRegistry;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.message.MessageProvider;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Garages G3: the admin commands under {@code /glw garage}, through the real argument tree and the shipped texts. */
@DisplayName("/glw garage")
class GarageCommandTest {

	private final Player          admin     = mock(Player.class);
	private final World           world     = mock(World.class);
	private final World           nether    = mock(World.class);
	private final GarageMechanics mechanics = mock(GarageMechanics.class);
	private final GarageMenu      menu      = mock(GarageMenu.class);
	private final Set<String>     granted   = new HashSet<>();

	private BukkitStatics            bukkit;
	private MockedStatic<NpcSupport> citizens;
	private GarageRegistry garages;
	private GarageCommand  command;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() throws Exception {
		bukkit   = BukkitStatics.install();
		citizens = mockStatic(NpcSupport.class);
		citizens.when(NpcSupport::available).thenReturn(true);
		InformationManager information = mock(InformationManager.class);
		when(information.getCommands()).thenReturn(Map.of());
		Command.setInformationManager(information);

		// see GiveCommandNumberMessageTest: the core messages substitute the money symbol
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		field.set(null, "$");
		MessageProvider provider = mock(MessageProvider.class);
		when(provider.getString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
		Messages.init(provider);

		YamlConfiguration shipped = new YamlConfiguration();
		try (Reader reader = new InputStreamReader(getClass().getResourceAsStream("/gadget/gadget_messages.yml"),
		                                           StandardCharsets.UTF_8)) {
			shipped.load(reader);
		}
		FileHandler file = mock(FileHandler.class);
		when(file.getFileConfiguration()).thenReturn(shipped);

		when(world.getName()).thenReturn("world");
		when(nether.getName()).thenReturn("nether");
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);
		when(admin.getName()).thenReturn("Admin");
		when(admin.getUniqueId()).thenReturn(UUID.randomUUID());
		granted.add("gangland.command.garage");
		for (String word : List.of("pos1", "pos2", "create", "mechanic", "remove", "list", "tp"))
			granted.add("gangland.command.garage." + word);
		when(admin.hasPermission(anyString())).thenAnswer(call -> granted.contains(call.<String>getArgument(0)));
		when(mechanics.place(any())).thenReturn(true);

		garages = new GarageRegistry(mock(IRepository.class));
		command = new GarageCommand(mock(JavaPlugin.class), garages, mechanics, menu, new GarageMessages(file));
		command.initializeArguments();
	}

	@AfterEach
	void tearDown() {
		Command.setInformationManager(null);
		citizens.close();
		bukkit.close();
	}

	/** Runs {@code /glw garage <words>} and returns the last answer without color codes. */
	private String run(String... words) {
		String[] args = new String[words.length + 1];
		args[0] = "garage";
		System.arraycopy(words, 0, args, 1, words.length);
		clearInvocations(admin);
		command.runExecute("glw", admin, args);
		ArgumentCaptor<String> answer = ArgumentCaptor.forClass(String.class);
		verify(admin, atLeastOnce()).sendMessage(answer.capture());
		return answer.getValue().replaceAll("\u00a7.", "");
	}

	private void standAt(World in, double x, double y, double z) {
		when(admin.getLocation()).thenReturn(new Location(in, x, y, z, 90f, 10f));
	}

	private void corners() {
		standAt(world, 0.5, 64, 0.5);
		run("pos1");
		standAt(world, 8.5, 64, 8.5);
		run("pos2");
	}

	@Test
	@DisplayName("two corners at the admin's feet and a name make a garage")
	void create() {
		standAt(world, 0.5, 64, 0.5);
		assertEquals("Garage corner 1 set at 0, 64, 0.", run("pos1"));
		standAt(world, 8.5, 65, 8.5);
		assertEquals("Garage corner 2 set at 8, 65, 8.", run("pos2"));

		assertTrue(run("create", "Downtown").startsWith("Garage 'Downtown' created."));

		Garage garage = garages.get("Downtown");
		assertEquals(63, garage.box().minY());
		assertEquals(69, garage.box().maxY());
		assertEquals("Set both corners first: /glw garage pos1 and /glw garage pos2.", run("create", "Docks"),
		             "a second garage needs its own corners");
	}

	@Test
	@DisplayName("a missing corner, corners in two worlds and a taken name create nothing")
	void createRefused() {
		standAt(world, 0, 64, 0);
		run("pos1");
		assertTrue(run("create", "Downtown").startsWith("Set both corners first"));

		standAt(nether, 5, 64, 5);
		run("pos2");
		assertEquals("The two corners are in different worlds.", run("create", "Downtown"));
		assertTrue(garages.all().isEmpty());

		corners();
		run("create", "Downtown");
		corners();
		assertEquals("There is already a garage named 'Downtown'.", run("create", "dOWNtown"));
		assertEquals(1, garages.all().size());
	}

	@Test
	@DisplayName("the mechanic stands where the admin stands, facing as he faces")
	void mechanic() {
		corners();
		run("create", "Downtown");
		standAt(world, 4.5, 64, 4.5);

		assertEquals("The mechanic of 'Downtown' stands here now.", run("mechanic", "downtown"));

		assertEquals(new Garage.Spot(4.5, 64, 4.5, 90f), garages.get("Downtown").mechanic());
		verify(mechanics).place(garages.get("Downtown"));
	}

	@Test
	@DisplayName("a spot outside the area or an unknown garage changes nothing")
	void mechanicRefused() {
		corners();
		run("create", "Downtown");
		standAt(world, 20, 64, 4);

		assertEquals("Stand inside the garage 'Downtown' to place its mechanic.", run("mechanic", "Downtown"));
		assertEquals("There is no garage named 'Docks'.", run("mechanic", "Docks"));

		assertNull(garages.get("Downtown").mechanic());
		verifyNoInteractions(mechanics);
	}

	@Test
	@DisplayName("without Citizens the spot is saved and the admin is told")
	void mechanicWithoutCitizens() {
		when(mechanics.place(any())).thenReturn(false);
		corners();
		run("create", "Downtown");
		standAt(world, 4.5, 64, 4.5);

		assertTrue(run("mechanic", "Downtown").contains("Citizens is not installed"));

		assertEquals(4.5, garages.get("Downtown").mechanic().x());
	}

	@Test
	@DisplayName("remove takes the garage and its mechanic away")
	void remove() {
		corners();
		run("create", "Downtown");
		Garage garage = garages.get("Downtown");

		assertEquals("There is no garage named 'Docks'.", run("remove", "Docks"));
		assertEquals("Garage 'Downtown' removed.", run("remove", "DOWNTOWN"));

		assertTrue(garages.all().isEmpty());
		verify(mechanics).remove(garage);
	}

	@Test
	@DisplayName("list names each garage, its place and whether it has a mechanic")
	void list() {
		assertEquals("There are no garages.", run("list"));
		corners();
		run("create", "Downtown");

		assertEquals("Downtown in world at 4, 64, 4 (no mechanic)", run("list"));

		standAt(world, 4.5, 64, 4.5);
		run("mechanic", "Downtown");
		assertEquals("Downtown in world at 4, 64, 4", run("list"));
	}

	@Test
	@DisplayName("tp goes to the middle of the area; an unknown name or an unloaded world moves nobody")
	void teleport() {
		corners();
		run("create", "Downtown");

		assertEquals("There is no garage named 'Docks'.", run("tp", "Docks"));
		verify(admin, never()).teleport(any(Location.class));

		assertEquals("Teleported to the garage 'Downtown'.", run("tp", "downtown"));
		verify(admin).teleport(new Location(world, 4.5, 64, 4.5, 90f, 10f));

		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(null);
		assertEquals("The world 'world' of the garage 'Downtown' is not loaded.", run("tp", "Downtown"));
	}

	@Test
	@DisplayName("each command needs its own permission on top of gangland.command.garage")
	void permissions() {
		standAt(world, 0, 64, 0);
		granted.remove("gangland.command.garage.pos1");
		run("pos1");
		standAt(world, 5, 64, 5);
		run("pos2");
		assertTrue(run("create", "Downtown").startsWith("Set both corners first"), "pos1 was refused");
	}

	/** Runs {@code /glw garage open} as {@link #admin}, who may have no permission at all. */
	private void runOpen() {
		clearInvocations(admin, menu);
		command.runExecute("glw", admin, new String[]{"garage", "open"});
	}

	@Test
	@DisplayName("open is the menu of the garage the player stands in; with Citizens it needs its own permission only")
	void open() {
		corners();
		run("create", "Downtown");
		standAt(world, 4.5, 64, 4.5);
		granted.clear();

		runOpen();
		verify(menu, never()).open(any(), any());
		verify(admin).sendMessage(contains(Messages.COMMAND_NO_PERM.getPath()));

		granted.add("gangland.command.garage.open");
		runOpen();
		verify(menu).open(admin, garages.get("Downtown"));

		standAt(world, 40, 64, 4.5);
		runOpen();
		verify(menu, never()).open(any(), any());
		verify(admin).sendMessage(contains("Stand inside a garage first."));
	}

	@Test
	@DisplayName("without Citizens every player may open the menu, and only the menu")
	void openWithoutCitizens() {
		corners();
		run("create", "Downtown");
		standAt(world, 4.5, 64, 4.5);
		granted.clear();
		citizens.when(NpcSupport::available).thenReturn(false);

		runOpen();
		verify(menu).open(admin, garages.get("Downtown"));

		run("remove", "Downtown");
		assertEquals(1, garages.all().size());
	}

	@Test
	@DisplayName("a missing name asks for it, and the names are completed")
	void usageAndCompletion() {
		corners();
		run("create", "Downtown");
		for (String word : List.of("create", "mechanic", "remove", "tp")) run(word);

		Argument tp = command.getArgument().getNode().getChildren().stream().map(node -> node.getData())
		                     .filter(argument -> argument.toString().equals("tp")).findFirst().orElseThrow();
		assertEquals(List.of("Downtown"), tp.getNode().getChildren().get(0).getData().getArgumentString(admin));
	}

	@Test
	@DisplayName("commands.json has a help row for every sub-command")
	void helpRows() throws Exception {
		String json = new String(getClass().getResourceAsStream("/commands.json").readAllBytes(),
		                         StandardCharsets.UTF_8);
		assertTrue(json.contains("\"garage\": {"));
		assertTrue(json.contains("\"garage_help\": {"));
		command.getArgument().getNode().getChildren()
		       .forEach(node -> assertTrue(json.contains("\"garage_" + node.getData() + "\": {"), node.getData() + ""));
	}

	@Test
	@DisplayName("the shipped garage texts are the code defaults")
	void shippedTextsAreTheDefaults() throws Exception {
		YamlConfiguration shipped = new YamlConfiguration();
		try (Reader reader = new InputStreamReader(getClass().getResourceAsStream("/gadget/gadget_messages.yml"),
		                                           StandardCharsets.UTF_8)) {
			shipped.load(reader);
		}
		String source = Files.readString(Path.of(
				"src/main/java/org/luckyraven/gangland/gadget/car/message/GarageMessages.java"));
		for (String key : shipped.getKeys(false)) {
			if (key.startsWith("Garage_"))
				assertTrue(source.contains("\"" + key + "\", \"" + shipped.getString(key) + "\""), key);
		}
	}

}
