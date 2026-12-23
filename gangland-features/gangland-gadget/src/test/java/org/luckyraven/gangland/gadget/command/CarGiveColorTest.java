package org.luckyraven.gangland.gadget.command;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarModels;
import org.luckyraven.gangland.gadget.car.PaletteColor;
import org.luckyraven.gangland.gadget.car.config.CarAddon;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.message.MessageProvider;
import org.luckyraven.keystone.testkit.RecordingNbtAccessor;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Garages G1: {@code /glw car give <name> [amount] [color]}. */
@DisplayName("CarGiveCommand - a car already in a palette color")
class CarGiveColorTest {

	private final RecordingNbtAccessor nbt       = new RecordingNbtAccessor();
	private final CarModels            models    = mock(CarModels.class);
	private final Player               player    = mock(Player.class);
	private final PlayerInventory      inventory = mock(PlayerInventory.class);
	@SuppressWarnings("unchecked")
	private final User<Player>         user      = mock(User.class);
	private final Car                  cruiser   = Car.builder().carId("cruiser").displayName("Cruiser")
	                                                  .itemMaterial(Material.MINECART).build();

	private Argument color;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() throws Exception {
		BukkitRegistryFixture.install();
		PluginManager pluginManager = mock(PluginManager.class);
		when(pluginManager.getPermissions()).thenReturn(Set.of());
		when(Bukkit.getServer().getPluginManager()).thenReturn(pluginManager);
		NbtBridge.install(nbt);

		// see GiveCommandNumberMessageTest: the core messages substitute the money symbol
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		field.set(null, "$");
		MessageProvider provider = mock(MessageProvider.class);
		when(provider.getString(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
		Messages.init(provider);

		when(player.getName()).thenReturn("Admin");
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.addItem(any(ItemStack[].class))).thenReturn(new HashMap<>());
		UserManager<Player> users = mock(UserManager.class);
		when(users.getUser(player)).thenReturn(user);
		CarAddon types = mock(CarAddon.class);
		when(types.getCar("cruiser")).thenReturn(cruiser);
		GadgetPhysicsConfig settings = mock(GadgetPhysicsConfig.class);
		when(settings.getGaragePalette())
				.thenReturn(Map.of("sky", new PaletteColor("sky", "light blue", Material.LIGHT_BLUE_CONCRETE, null)));
		GarageMessages messages = mock(GarageMessages.class);
		when(messages.unknownColor("mauve")).thenReturn("no such color");
		when(messages.notPaintable("cruiser")).thenReturn("not paintable");

		JavaPlugin     plugin = mock(JavaPlugin.class);
		Tree<Argument> tree   = new Tree<>();
		Argument       parent = new Argument(plugin, "car", tree);
		tree.add(parent.getNode());
		Argument give = new CarGiveCommand(plugin, tree, parent, users, types, settings, models, messages);
		// give -> name -> amount -> color
		color = child(child(child(give)));
	}

	@AfterEach
	void tearDown() {
		NbtBridge.reset();
	}

	private static Argument child(Argument argument) {
		return argument.getNode().getChildren().get(0).getData();
	}

	private void give(String car, String amount, String id) {
		color.getAction().accept(null, player, new String[]{"car", "give", car, amount, id});
	}

	private ItemStack[] given() {
		ArgumentCaptor<ItemStack[]> items = ArgumentCaptor.forClass(ItemStack[].class);
		verify(inventory).addItem(items.capture());
		return items.getValue();
	}

	@Test
	@DisplayName("the body is painted and the color's word is on the item")
	void paintsTheBody() {
		when(models.paintSlots(cruiser)).thenReturn(new LinkedHashSet<>(List.of("Doors", "Body")));

		give("cruiser", "2", "sky");

		assertEquals(2, given().length);
		assertEquals("Body=LIGHT_BLUE_CONCRETE", nbt.values.get("car_paint"));
		assertEquals("light blue", nbt.values.get("car_color_name"));
	}

	@Test
	@DisplayName("a model without a Body slot is painted on its first one")
	void paintsTheFirstSlot() {
		when(models.paintSlots(cruiser)).thenReturn(new LinkedHashSet<>(List.of("Hull", "Trim")));
		give("cruiser", "1", "sky");
		assertEquals("Hull=LIGHT_BLUE_CONCRETE", nbt.values.get("car_paint"));
	}

	@Test
	@DisplayName("an unknown color and a car that cannot be painted give nothing and say so")
	void refuses() {
		when(models.paintSlots(cruiser)).thenReturn(Set.of());

		give("cruiser", "1", "mauve");
		verify(user).sendMessage("no such color");
		give("cruiser", "1", "sky");
		verify(user).sendMessage("not paintable");

		verify(inventory, never()).addItem(any(ItemStack[].class));
		assertNull(nbt.values.get("car_paint"));
	}

	@Test
	@DisplayName("tab completion offers the palette ids")
	void completesThePalette() {
		assertEquals(List.of("sky"), ((OptionalArgument) color).getArgumentString(player));
	}
}
