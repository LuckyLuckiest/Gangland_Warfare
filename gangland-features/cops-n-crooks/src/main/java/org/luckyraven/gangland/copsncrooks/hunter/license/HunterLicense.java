package org.luckyraven.gangland.copsncrooks.hunter.license;

import java.util.UUID;

/**
 * One bounty hunter licence (0.22.0, P-LIC-1): who holds it and the epoch millisecond it runs out. Persisted in
 * {@code hunter_license}.
 *
 * @since 0.22.0
 */
public record HunterLicense(UUID playerId, long expiresAt) {
}
