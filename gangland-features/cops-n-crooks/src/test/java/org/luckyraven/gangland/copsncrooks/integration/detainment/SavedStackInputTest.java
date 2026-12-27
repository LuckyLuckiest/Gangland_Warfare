package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.UnsafeValues;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.ShulkerBox;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.configuration.serialization.SerializableAs;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A stack saved before 1.20.5 keeps everything Bukkit has no name for (NBTAPI tags, the content of a shulker box) under
 * {@code internal}, and a newer server reads next to nothing of it. The server side is stubbed here: what it answers was
 * measured on real servers (documentation/features/jail-detainment.md).
 */
@DisplayName("SavedStackInput — stacks that an older server version saved")
class SavedStackInputTest {

	private static final int V1_16_5  = 2586;
	private static final int V1_20_4  = 3700;
	private static final int V1_20_6  = 3839;
	private static final int V1_21_11 = 4671;

	/** Stand for the server's own classes and keep what they were built from. */
	@SerializableAs("org.bukkit.inventory.ItemStack")
	public static final class Stack extends Recorded {
		public Stack(Map<String, Object> content) {
			super(content);
		}
	}

	@SerializableAs("ItemMeta")
	public static final class Meta extends Recorded {
		public Meta(Map<String, Object> content) {
			super(content);
		}
	}

	public abstract static class Recorded implements ConfigurationSerializable {
		final Map<String, Object> content;

		Recorded(Map<String, Object> content) {
			this.content = content;
		}

		@Override
		public Map<String, Object> serialize() {
			return content;
		}
	}

	private final UnsafeValues unsafe     = mock(UnsafeValues.class);
	private final ItemFactory  factory    = mock(ItemFactory.class);
	private final List<byte[]> structures = new ArrayList<>();

	private MockedStatic<Bukkit> bukkit;

	@BeforeEach
	void setUp() {
		ConfigurationSerialization.registerClass(Stack.class, "org.bukkit.inventory.ItemStack");
		ConfigurationSerialization.registerClass(Meta.class, "ItemMeta");
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(Bukkit::getUnsafe).thenReturn(unsafe);
		bukkit.when(Bukkit::getItemFactory).thenReturn(factory);
		when(unsafe.getDataVersion()).thenReturn(V1_21_11);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
		ConfigurationSerialization.unregisterClass("ItemMeta");
		ConfigurationSerialization.registerClass(ItemStack.class);
	}

	@Test
	@DisplayName("an old gun keeps its tags: the server upgrades them and they land in the custom root")
	@SuppressWarnings("unchecked")
	void oldGun_tagsAreUpgraded() throws Exception {
		byte[] saved = saved(V1_20_4, "WOODEN_SHOVEL", Map.of("display-name", "Pistol",
		                                                      "internal", root(out -> text(out, "weapon", "pistol"))));

		Map<String, Object> meta = metaOf(read(saved, chestWith(Map.of("custom", "UPGRADED"))));

		assertEquals("UPGRADED", meta.get("custom"));
		assertEquals("Pistol", meta.get("display-name"), "what Bukkit reads by itself stays as it was saved");
		assertFalse(meta.containsKey("internal"), "the old root would be read a second time");

		Map<String, Object> structure = structure();
		assertEquals(V1_20_4, structure.get("DataVersion"), "the server upgrades from the version that saved the stack");
		Map<String, Object> chest = (Map<String, Object>) block(structure).get("nbt");
		Map<String, Object> item  = ((List<Map<String, Object>>) chest.get("Items")).get(0);
		assertEquals("minecraft:wooden_shovel", item.get("id"));
		assertEquals(Map.of("weapon", "pistol"), item.get("tag"));
	}

	@Test
	@DisplayName("a shulker box saved before 1.20.5 gets its upgraded content")
	void oldBox_contentIsUpgraded() throws Exception {
		byte[] saved = saved(V1_20_4, "SHULKER_BOX", Map.of("internal", root(out -> {
			tag(out, 10, "BlockEntityTag");
			text(out, "id", "minecraft:shulker_box");
			out.writeByte(0);
		})));

		Map<String, Object> meta = metaOf(read(saved, chestWith(Map.of("internal", "NEW CONTENT"))));

		assertEquals("NEW CONTENT", meta.get("internal"));
	}

	@Test
	@DisplayName("a head from 1.16.5 keeps its owner: the profile goes in under the name the server knows")
	@SuppressWarnings("unchecked")
	void oldHead_ownerIsUpgraded() throws Exception {
		byte[] saved = saved(V1_16_5, "PLAYER_HEAD", Map.of("internal", root(out -> {
			tag(out, 10, "SkullProfile");
			text(out, "Name", "Searge");
			out.writeByte(0);
		})));

		Map<String, Object> meta = metaOf(read(saved, chestWith(Map.of("skull-owner", "Searge"))));

		assertEquals("Searge", meta.get("skull-owner"));
		Map<String, Object> chest = (Map<String, Object>) block(structure()).get("nbt");
		Map<String, Object> item  = ((List<Map<String, Object>>) chest.get("Items")).get(0);
		assertEquals(Map.of("SkullOwner", Map.of("Name", "Searge")), item.get("tag"));
	}

	@Test
	@DisplayName("a shulker box saved since 1.20.5 is upgraded as the block it is")
	void newerBox_contentIsUpgraded() throws Exception {
		BlockStateMeta current = mock(BlockStateMeta.class);
		ShulkerBox     box     = mock(ShulkerBox.class);
		when(factory.getItemMeta(Material.SHULKER_BOX)).thenReturn(current);
		when(current.serialize()).thenReturn(Map.of("internal", "NEW CONTENT"));
		byte[] saved = saved(V1_20_6, "SHULKER_BOX", Map.of("display-name", "Box", "custom", "OWN TAGS", "internal",
		                                                    root(out -> {
			                                                    tag(out, 10, "BlockEntityTag");
			                                                    text(out, "id", "minecraft:shulker_box");
			                                                    out.writeByte(0);
		                                                    })));

		Map<String, Object> meta = metaOf(read(saved, box));

		verify(current).setBlockState(box);
		assertEquals("NEW CONTENT", meta.get("internal"));
		assertEquals("OWN TAGS", meta.get("custom"));
		assertEquals("Box", meta.get("display-name"));
		Map<String, Object> structure = structure();
		assertEquals(V1_20_6, structure.get("DataVersion"));
		assertEquals(List.of(Map.of("Name", "minecraft:shulker_box")), structure.get("palette"));
		assertEquals(Map.of("id", "minecraft:shulker_box"), block(structure).get("nbt"));
	}

	@Test
	@DisplayName("other data saved since 1.20.5 is still read by the server itself and stays untouched")
	void newerEntityData_isLeftAlone() throws Exception {
		String internal = root(out -> {
			tag(out, 10, "EntityTag");
			out.writeByte(0);
		});

		Map<String, Object> meta = metaOf(read(saved(V1_20_6, "ARMOR_STAND", Map.of("internal", internal)), null));

		assertEquals(internal, meta.get("internal"));
		assertTrue(structures.isEmpty());
	}

	@ParameterizedTest(name = "saved by {0}, read by {1}")
	@DisplayName("nothing changes on the version that saved the stack, nor below 1.20.5, which still reads the old root")
	@CsvSource({"4671, 4671", "3700, 3700", "2586, 3700"})
	void readableByTheServer_isLeftAlone(int savedBy, int readBy) throws Exception {
		when(unsafe.getDataVersion()).thenReturn(readBy);
		String internal = root(out -> text(out, "weapon", "pistol"));

		Map<String, Object> meta = metaOf(read(saved(savedBy, "WOODEN_SHOVEL", Map.of("internal", internal)), null));

		assertEquals(internal, meta.get("internal"));
		assertFalse(meta.containsKey("custom"));
		assertTrue(structures.isEmpty());
	}

	@Test
	@DisplayName("a stack the server cannot upgrade fails the read, so the seizure is kept for a later attempt")
	void failedUpgrade_failsTheRead() throws Exception {
		byte[] saved = saved(V1_20_4, "WOODEN_SHOVEL", Map.of("internal", root(out -> text(out, "weapon", "pistol"))));

		Chest empty = mock(Chest.class);
		when(empty.getSnapshotInventory()).thenReturn(mock(Inventory.class));

		assertThrows(IOException.class, () -> read(saved, empty));
	}

	// ---- the server ----

	/** The chest a server loads from the structure, holding the upgraded item. */
	private static Chest chestWith(Map<String, Object> upgradedMeta) {
		Chest     chest     = mock(Chest.class);
		Inventory inventory = mock(Inventory.class);
		ItemStack item      = mock(ItemStack.class);
		ItemMeta  meta      = mock(ItemMeta.class);
		when(chest.getSnapshotInventory()).thenReturn(inventory);
		when(inventory.getItem(0)).thenReturn(item);
		when(item.getItemMeta()).thenReturn(meta);
		when(meta.serialize()).thenReturn(upgradedMeta);
		return chest;
	}

	private static byte[] saved(int version, String type, Map<String, Object> meta) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (BukkitObjectOutputStream out = new BukkitObjectOutputStream(bytes)) {
			out.writeObject(new Stack(Map.of("v", version, "type", type, "meta", new Meta(meta))));
		}
		return bytes.toByteArray();
	}

	private Stack read(byte[] saved, BlockState loaded) throws Exception {
		try (SavedStackInput in = new SavedStackInput(new ByteArrayInputStream(saved), structure -> {
			structures.add(structure);
			return loaded;
		})) {
			return (Stack) in.readObject();
		}
	}

	private static Map<String, Object> metaOf(Stack stack) {
		return ((Meta) stack.content.get("meta")).content;
	}

	// ---- NBT ----

	private interface Body {
		void write(DataOutputStream out) throws IOException;
	}

	/** An {@code internal} value: Base64 of a gzipped compound. */
	private static String root(Body body) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
			tag(out, 10, "");
			body.write(out);
			out.writeByte(0);
		}
		return Base64.getEncoder().encodeToString(bytes.toByteArray());
	}

	private static void tag(DataOutputStream out, int type, String name) throws IOException {
		out.writeByte(type);
		out.writeUTF(name);
	}

	private static void text(DataOutputStream out, String name, String value) throws IOException {
		tag(out, 8, name);
		out.writeUTF(value);
	}

	/** The one structure file that was handed to the server, read to its very end. */
	@SuppressWarnings("unchecked")
	private Map<String, Object> structure() throws IOException {
		assertEquals(1, structures.size());
		try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(structures.get(0))))) {
			assertEquals(10, in.readByte());
			in.readUTF();
			Map<String, Object> structure = (Map<String, Object>) payload(in, 10);
			assertEquals(-1, in.read(), "nothing may follow the root");
			return structure;
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> block(Map<String, Object> structure) {
		List<Map<String, Object>> blocks = (List<Map<String, Object>>) structure.get("blocks");
		assertEquals(1, blocks.size());
		return blocks.get(0);
	}

	private static Object payload(DataInputStream in, int type) throws IOException {
		switch (type) {
			case 0:
				return null;
			case 1:
				return in.readByte();
			case 3:
				return in.readInt();
			case 8:
				return in.readUTF();
			case 9: {
				int          element = in.readByte();
				int          size    = in.readInt();
				List<Object> list    = new ArrayList<>();
				for (int i = 0; i < size; i++) list.add(payload(in, element));
				return list;
			}
			case 10: {
				Map<String, Object> values = new HashMap<>();
				for (int next = in.readByte(); next != 0; next = in.readByte()) {
					String name = in.readUTF();
					values.put(name, payload(in, next));
				}
				return values;
			}
			default:
				throw new IOException("unexpected NBT type " + type);
		}
	}
}
