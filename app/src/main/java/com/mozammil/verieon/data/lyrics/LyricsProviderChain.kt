package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.model.LyricsData
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select

/**
 * The fetch chain (Echo §3.7 / §9.9 items 236–237): walk the
 * enabled providers in the user's priority order; the first
 * provider returning lyrics wins and the result is cached by the
 * repository. A provider that misses or fails is skipped — a miss
 * is never an error for the user.
 *
 * Fetch-faster (Echo #237): all enabled providers are queried in
 * parallel and whichever answers first wins, ignoring priority.
 *
 * Outcome rules: `Result.success(non-null)` = lyrics found.
 * `Result.success(null)` = at least one provider answered and
 * none had lyrics (NotFound). `Result.failure` = *every*
 * enabled provider failed (network down, services refusing) —
 * so the UI can tell "could not reach the lyrics services" apart
 * from "no lyrics exist for this song". With no providers enabled
 * at all the result is success(null) with no network touched.
 */
class LyricsProviderChain(
    private val providers: List<LyricsProvider>,
    private val preferencesStore: PreferencesStore,
) {
    suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val enabled = runCatching { preferencesStore.lyricsProvidersEnabled.first() }
            .getOrNull() ?: LyricsProviders.ALL.associate { it.id to it.defaultEnabled }
        val order = runCatching { preferencesStore.lyricsProviderOrder.first() }
            .getOrNull()?.let { LyricsProviders.parseOrder(it) }
            ?: LyricsProviders.DEFAULT_ORDER
        val fetchFaster = runCatching { preferencesStore.lyricsFetchFaster.first() }
            .getOrNull() ?: false
        val byId = providers.associateBy { it.id }
        val active = order.mapNotNull { byId[it] }.filter { enabled[it.id] != false } +
            providers.filter { it.id !in order && enabled[it.id] != false }
        if (active.isEmpty()) return Result.success(null)
        return if (fetchFaster) fetchParallel(active, request) else fetchSequential(active, request)
    }

    private suspend fun fetchSequential(
        active: List<LyricsProvider>,
        request: LyricsRequest,
    ): Result<LyricsData?> {
        var lastFailure: Throwable? = null
        var anyAnswered = false
        for (provider in active) {
            val result = runCatching { provider.fetch(request) }.getOrElse { Result.failure(it) }
            result.onSuccess { data ->
                anyAnswered = true
                if (data != null) return Result.success(data)
            }.onFailure { error ->
                lastFailure = error
            }
        }
        return if (anyAnswered) {
            Result.success(null)
        } else {
            Result.failure(lastFailure ?: IllegalStateException("Lyrics providers failed."))
        }
    }

    private suspend fun fetchParallel(
        active: List<LyricsProvider>,
        request: LyricsRequest,
    ): Result<LyricsData?> = coroutineScope {
        val deferred = active.map { provider ->
            async {
                runCatching { provider.fetch(request) }.getOrElse { Result.failure(it) }
            }
        }
        val remaining = deferred.toMutableList()
        var anyAnswered = false
        var lastFailure: Throwable? = null
        while (remaining.isNotEmpty()) {
            // Race the still-running providers; the completed
            // deferred comes back with its value, so exactly the
            // provider that answered is removed — a hit from a
            // provider that finished in the same instant is never
            // dropped unread.
            val (done, finished) = select<Pair<Deferred<Result<LyricsData?>>, Result<LyricsData?>>> {
                remaining.forEach { d ->
                    d.onAwait { d to it }
                }
            }
            remaining.remove(done)
            finished.onSuccess { data ->
                anyAnswered = true
                if (data != null) {
                    remaining.forEach { it.cancel() }
                    return@coroutineScope Result.success(data)
                }
            }.onFailure { error ->
                lastFailure = error
            }
        }
        if (anyAnswered) {
            Result.success(null)
        } else {
            Result.failure(lastFailure ?: IllegalStateException("Lyrics providers failed."))
        }
    }
}
