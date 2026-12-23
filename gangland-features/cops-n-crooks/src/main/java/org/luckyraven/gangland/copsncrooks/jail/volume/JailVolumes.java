package org.luckyraven.gangland.copsncrooks.jail.volume;

import org.bukkit.Location;
import org.luckyraven.gangland.copsncrooks.place.AdminRegion;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The cell block, quarry and yard of each jail, kept as admin regions named {@code jail-<id>-<part>} tagged
 * {@code jail_<part>} in the existing {@code cop_region} table.
 *
 * @since 0.22.0
 */
public class JailVolumes {

	/** A part of a jail. */
	public enum Part {
		CELLS,
		QUARRY,
		YARD;

		/** {@code cells}, {@code quarry} or {@code yard}. */
		public String lower() {
			return name().toLowerCase(Locale.ROOT);
		}

		/** The region tag: {@code jail_cells}, {@code jail_quarry} or {@code jail_yard}. */
		public String tag() {
			return "jail_" + lower();
		}

		/** The region name: {@code jail-<id>-<part>}. */
		public String regionName(int jailId) {
			return "jail-" + jailId + "-" + lower();
		}
	}

	private static final String RESTRICTED_TAG    = "restricted";
	private static final String RESTRICTED_SUFFIX = "-restricted";

	private final AdminRegionRegistry regions;

	public JailVolumes(AdminRegionRegistry regions) {
		this.regions = regions;
	}

	/** {@code at} lies inside the {@code part} of jail {@code jailId}; false for a null world or no such volume. */
	public boolean contains(int jailId, Part part, Location at) {
		AdminRegion region = find(jailId, part);
		if (region == null || at.getWorld() == null) return false;
		if (!region.getWorld().equals(at.getWorld().getName())) return false;
		return region.toPlace().contains(at);
	}

	/** The parts of {@code jailId} that have a volume, in {@link Part} order. */
	public List<Part> list(int jailId) {
		List<Part> parts = new ArrayList<>();
		for (Part part : Part.values()) if (find(jailId, part) != null) parts.add(part);
		return parts;
	}

	/**
	 * Stores the cuboid between the corners as the {@code part} of {@code jailId}, replacing the old one. The cell
	 * block also gets a {@code restricted} companion region named {@code jail-<id>-cells-restricted}, so storming it
	 * is trespass ({@code AdminRegionRegistry.create} takes one tag per region).
	 *
	 * @throws IllegalArgumentException when a corner has no world or the corners are in different worlds
	 */
	public AdminRegion save(int jailId, Part part, Location corner1, Location corner2) {
		if (corner1.getWorld() == null || corner2.getWorld() == null ||
		    !corner1.getWorld().equals(corner2.getWorld()))
			throw new IllegalArgumentException("both corners must be in the same world");

		String name = part.regionName(jailId);
		removeNamed(name);
		if (part == Part.CELLS) removeNamed(name + RESTRICTED_SUFFIX);

		AdminRegion region = regions.create(name, corner1, corner2, part.tag());
		if (part == Part.CELLS) regions.create(name + RESTRICTED_SUFFIX, corner1, corner2, RESTRICTED_TAG);
		return region;
	}

	/**
	 * Removes every volume of {@code jailId}: the cells, quarry and yard and the {@code -restricted} companion of the
	 * cells.
	 *
	 * @return how many regions were removed
	 */
	public int removeAll(int jailId) {
		int removed = 0;
		for (Part part : Part.values()) removed += removeNamed(part.regionName(jailId));
		removed += removeNamed(Part.CELLS.regionName(jailId) + RESTRICTED_SUFFIX);
		return removed;
	}

	private AdminRegion find(int jailId, Part part) {
		String name = part.regionName(jailId);
		for (AdminRegion region : regions.withTag(part.tag())) if (region.getName().equals(name)) return region;
		return null;
	}

	private int removeNamed(String name) {
		int removed = 0;
		for (AdminRegion region : regions.all()) {
			if (!region.getName().equals(name)) continue;
			regions.remove(region.getId());
			removed++;
		}
		return removed;
	}
}
