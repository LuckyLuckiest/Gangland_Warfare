package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Reads stacks that an older server version saved without losing what Bukkit has no name for.
 * <p>
 * Such data (the tags NBTAPI wrote before Keystone 2.0.0, the content of a shulker box, a head's profile) is saved as raw
 * NBT under {@code internal}, and Bukkit never upgrades it. A server since 1.20.5 finds little in the NBT of an older one:
 * a gun is a plain shovel, every stack in a box counts 1. Here the server upgrades that NBT itself. The only public way in
 * on Spigot is a structure file, so the item goes through one, inside a chest.
 */
final class SavedStackInput extends BukkitObjectInputStream {

	/** 1.20.5: an item keeps its data in components, no longer in one NBT root. */
	private static final int COMPONENTS = 3837;

	private static final String   INTERNAL = "internal";
	/** What of the upgraded item replaces the saved value. The rest is saved by name and read by Bukkit itself. */
	private static final String[] UPGRADED = {INTERNAL, "custom", "skull-owner"};

	private static final int END = 0, BYTE = 1, INT = 3, STRING = 8, LIST = 9, COMPOUND = 10;

	// Raw NBT, one char per byte: the type, the length of the name in two bytes, the name.
	private static final String ROOT         = "\n\0\0";
	private static final String BLOCK_DATA   = ROOT + "\n\0\016BlockEntityTag";
	/** CraftBukkit's own name in 1.16.5 for what the game calls SkullOwner. */
	private static final String HEAD_PROFILE = "\n\0\014SkullProfile";
	private static final String HEAD_OWNER   = "\n\0\012SkullOwner";

	private final BlockLoader loader;

	SavedStackInput(InputStream in) throws IOException {
		this(in, SavedStackInput::load);
	}

	SavedStackInput(InputStream in, BlockLoader loader) throws IOException {
		super(in);
		this.loader = loader;
	}

	@Override
	protected Object resolveObject(Object object) throws IOException {
		Map<String, Object> stack = content(object);
		if (stack == null) return super.resolveObject(object);
		// A meta comes before the stack it belongs to, and only the stack knows which version saved both.
		if ("ItemMeta".equals(stack.get(ConfigurationSerialization.SERIALIZED_TYPE_KEY))) return object;

		Map<String, Object> meta = content(stack.get("meta"));
		if (meta == null) return super.resolveObject(object);

		int current = Bukkit.getUnsafe().getDataVersion();
		if (current >= COMPONENTS && stack.get("v") instanceof Integer version && version < current &&
		    meta.get(INTERNAL) instanceof String internal) {
			meta = upgrade(version, String.valueOf(stack.get("type")), meta, internal);
		}

		Map<String, Object> resolved = new LinkedHashMap<>(stack);
		resolved.put("meta", build(meta));
		return build(resolved);
	}

	/** What Bukkit's own stream does with the map of a saved object. */
	private static Object build(Map<String, Object> saved) throws IOException {
		try {
			return Objects.requireNonNull(ConfigurationSerialization.deserializeObject(saved));
		} catch (RuntimeException | LinkageError e) {
			throw new IOException("Failed to deserialize object", e);
		}
	}

	private Map<String, Object> upgrade(int version, String type, Map<String, Object> meta, String internal)
			throws IOException {
		ItemMeta current;
		try {
			String nbt = unpack(internal);
			current = version < COMPONENTS ? asItem(version, type, nbt) : asBlock(version, type, nbt);
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException("The data of a saved " + type + " could not be upgraded from version " + version, e);
		}
		if (current == null) return meta;

		Map<String, Object> upgraded = current.serialize();
		Map<String, Object> result   = new LinkedHashMap<>(meta);
		result.remove(INTERNAL);
		for (String key : UPGRADED) {
			if (upgraded.get(key) != null) result.put(key, upgraded.get(key));
		}
		return result;
	}

	private ItemMeta asItem(int version, String type, String nbt) throws Exception {
		if (!nbt.startsWith(ROOT)) throw new IOException("The data of a saved " + type + " is not NBT");
		byte[] tag = bytes(nbt.substring(ROOT.length()).replace(HEAD_PROFILE, HEAD_OWNER));

		BlockState chest = loader.load(structure(version, "minecraft:chest", out -> {
			string(out, "id", "minecraft:chest");
			listOfOne(out, "Items");
			name(out, BYTE, "Slot");
			out.writeByte(0);
			string(out, "id", id(type));
			name(out, BYTE, "Count");
			out.writeByte(1);
			name(out, COMPOUND, "tag");
			out.write(tag);
			out.writeByte(END);
			out.writeByte(END);
		}));
		ItemStack item = ((Container) chest).getSnapshotInventory().getItem(0);
		if (item == null) throw new IOException("The server does not know a saved " + type);
		return item.getItemMeta();
	}

	/** Since 1.20.5 only the data of a block still ages under {@code internal}: an item inside a box saves its name there. */
	@Nullable
	private ItemMeta asBlock(int version, String type, String nbt) throws Exception {
		Material material = Material.getMaterial(type);
		if (material == null || !nbt.startsWith(BLOCK_DATA)) return null;
		if (!(Bukkit.getItemFactory().getItemMeta(material) instanceof BlockStateMeta meta)) return null;

		// without the end of the root, which holds nothing else
		byte[] data = bytes(nbt.substring(BLOCK_DATA.length(), nbt.length() - 1));
		meta.setBlockState(loader.load(structure(version, id(type), out -> out.write(data))));
		return meta;
	}

	/** Bukkit 1.17.1 and newer, by reflection: the compile floor is 1.16.5. */
	private static BlockState load(byte[] structure) throws Exception {
		Object manager = Bukkit.class.getMethod("getStructureManager").invoke(null);
		Object loaded = Class.forName("org.bukkit.structure.StructureManager")
		                     .getMethod("loadStructure", InputStream.class)
		                     .invoke(manager, new ByteArrayInputStream(structure));
		List<?> palettes = (List<?>) Class.forName("org.bukkit.structure.Structure")
		                                  .getMethod("getPalettes")
		                                  .invoke(loaded);
		List<?> blocks = (List<?>) Class.forName("org.bukkit.structure.Palette")
		                                .getMethod("getBlocks")
		                                .invoke(palettes.get(0));
		return (BlockState) blocks.get(0);
	}

	/** What a {@code Wrapper}, the form in which Bukkit streams its own objects, holds; {@code null} for anything else. */
	@Nullable
	@SuppressWarnings("unchecked")
	private static Map<String, Object> content(@Nullable Object object) throws IOException {
		if (object == null || !object.getClass().getName().equals("org.bukkit.util.io.Wrapper")) return null;
		try {
			Field map = object.getClass().getDeclaredField("map");
			map.setAccessible(true);
			return (Map<String, Object>) map.get(object);
		} catch (ReflectiveOperationException e) {
			throw new IOException(e);
		}
	}

	/** A structure of one block. {@code data} writes the block's NBT, its end included. */
	private static byte[] structure(int version, String block, Data data) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
			name(out, COMPOUND, "");
			name(out, INT, "DataVersion");
			out.writeInt(version);
			position(out, "size", 1);
			listOfOne(out, "palette");
			string(out, "Name", block);
			out.writeByte(END);
			listOfOne(out, "blocks");
			name(out, INT, "state");
			out.writeInt(0);
			position(out, "pos", 0);
			name(out, COMPOUND, "nbt");
			data.write(out);
			out.writeByte(END);
			name(out, LIST, "entities");
			out.writeByte(END);
			out.writeInt(0);
			out.writeByte(END);
		}
		return bytes.toByteArray();
	}

	private static void name(DataOutputStream out, int type, String name) throws IOException {
		out.writeByte(type);
		out.writeUTF(name);
	}

	private static void string(DataOutputStream out, String name, String value) throws IOException {
		name(out, STRING, name);
		out.writeUTF(value);
	}

	/** Opens a list that holds one compound. */
	private static void listOfOne(DataOutputStream out, String name) throws IOException {
		name(out, LIST, name);
		out.writeByte(COMPOUND);
		out.writeInt(1);
	}

	private static void position(DataOutputStream out, String name, int value) throws IOException {
		name(out, LIST, name);
		out.writeByte(INT);
		out.writeInt(3);
		for (int axis = 0; axis < 3; axis++) out.writeInt(value);
	}

	private static String id(String type) {
		return "minecraft:" + type.toLowerCase(Locale.ROOT);
	}

	private static String unpack(String internal) throws IOException {
		try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(internal)))) {
			return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
		}
	}

	private static byte[] bytes(String nbt) {
		return nbt.getBytes(StandardCharsets.ISO_8859_1);
	}

	/** Turns a structure file of one block into that block, upgraded to the running version. */
	interface BlockLoader {

		BlockState load(byte[] structure) throws Exception;
	}

	private interface Data {

		void write(DataOutputStream out) throws IOException;
	}
}
