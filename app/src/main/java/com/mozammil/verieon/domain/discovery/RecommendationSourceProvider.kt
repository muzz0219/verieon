package com.mozammil.verieon.domain.discovery

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recommendation-source connection check (fix/content-settings,
 * 1 Dec 2026 — Echo Content #201).
 *
 * The Spotify branch of the recommendation source reads the Spotify
 * connection owned by the integrations-hub track
 * (`AccountRepository.hasSpotifyTokens()`). That code does not exist
 * in stage-4 yet, so this branch always reports "not connected" and
 * recommendations fall back to YouTube — honestly, with the
 * Settings row saying so. The merge wires the real check here, in
 * this one place, instead of every caller inventing its own.
 */
@Singleton
class RecommendationSourceProvider @Inject constructor() {

    /** True only when a Spotify account is actually connected. */
    suspend fun isSpotifyConnected(): Boolean = false
}
