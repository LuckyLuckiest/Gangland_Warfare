package org.luckyraven.gangland.copsncrooks.jail.volume;

import org.bukkit.Location;
import org.luckyraven.gangland.copsncrooks.place.AdminRegion;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;

import java.util.List;

/**
 * The cell block, quarry and yard of each jail, kept as admin regions named {@code jail-<id>-<part>} tagged
 * {@code jail_<part>} in the existing {@code cop_region} table (TDD skeleton, cnc22 jail).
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
			throw new UnsupportedOperationException("TDD stub");
		}

		/** The region tag: {@code jail_cells}, {@code jail_quarry} or {@code jail_yard}. */
		public String tag() {
			throw new UnsupportedOperationException("TDD stub");
		}

		/** The region name: {@code jail-<id>-<part>}. */
		public String regionName(int jailId) {
			throw new UnsupportedOperationException("TDD stub");
		}
	}

	private final AdminRegionRegistry regions;

	public JailVolumes(AdminRegionRegistry regions) {
		this.regions = regions;
	}

	/** {@code at} lies inside the {@code part} of jail {@code jailId}; false for a null world or no such volume. */
	public boolean contains(int jailId, Part part, Location at) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The parts of {@code jailId} that have a volume, in {@link Part} order. */
	public List<Part> list(int jailId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * Stores the cuboid between the corners as the {@code part} of {@code jailId}, replacing the old one. The cell
	 * block also gets a {@code restricted} companion region named {@code jail-<id>-cells-restricted}, so storming it
	 * is trespass ({@code AdminRegionRegistry.create} takes one tag per region).
	 *
	 * @throws IllegalArgumentException when a corner has no world or the corners are in different worlds
	 */
	public AdminRegion save(int jailId, Part part, Location corner1, Location corner2) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
