package dev.cellguard.app.data.net

import dev.cellguard.app.core.model.NetInfo
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Routes network events to the two consumers they must reach.
 *
 * Invalidation and verification have opposite requirements. Every event must
 * invalidate the current proof, immediately and without being dropped: a
 * Wi-Fi → cellular → Wi-Fi burst during a slow root command would otherwise
 * leave the state of the intermediate network unaccounted for. Verification, on
 * the other hand, is slow and must not run once per event: only the newest
 * network is worth verifying, and conflating there is what keeps a burst of
 * events from queueing root commands.
 *
 * Conflating *before* invalidating does both wrong: it drops the intermediate
 * invalidations and delays the one it keeps. Here the invalidation runs on its
 * own collector, and the events are handed to a conflating verifier through a
 * state that always keeps the newest value.
 */
class NetworkEventPipeline(
    private val invalidate: suspend (NetInfo) -> Unit,
    private val verify: suspend (NetInfo) -> Unit,
) {
    private val latest = MutableStateFlow<NetInfo?>(null)

    /** Runs until [source] completes. */
    suspend fun collect(source: Flow<NetInfo>): Unit = coroutineScope {
        launch {
            source.collect { info ->
                // A failing callback must not end a subscription that has to
                // outlive the whole process.
                runCatching { invalidate(info) }
                latest.value = info
            }
        }
        launch {
            latest.filterNotNull().conflate().collect { info -> verify(info) }
        }
    }
}
