package dev.cellguard.app.data.net

import dev.cellguard.app.core.model.NetInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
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
 *
 * An invalidation that fails is not a detail: the previous proof is still on
 * screen and still believed. The event is therefore *not* handed to the verifier
 * (a verification would publish a state the invalidated proof never allowed),
 * the failure is published, and the pipeline keeps running so the next event can
 * try again.
 */
class NetworkEventPipeline(
    private val invalidate: suspend (NetInfo) -> Unit,
    private val verify: suspend (NetInfo) -> Unit,
    private val onInvalidationFailed: suspend (NetInfo, Throwable) -> Unit = { _, _ -> },
    private val onVerificationFailed: suspend (NetInfo, Throwable) -> Unit = { _, _ -> },
) {
    private val latest = MutableStateFlow<NetInfo?>(null)

    /** Runs until [source] completes. */
    suspend fun collect(source: Flow<NetInfo>): Unit = coroutineScope {
        launch {
            source.collect { info ->
                try {
                    invalidate(info)
                } catch (cancelled: CancellationException) {
                    // Only a teardown is propagated: a cancellation raised inside
                    // the invalidation itself (a nested timeout) is a failed
                    // invalidation, and swallowing a teardown would keep a
                    // cancelled scope alive.
                    if (!currentCoroutineContext().isActive) throw cancelled
                    onInvalidationFailed(info, cancelled)
                    return@collect
                } catch (failed: Throwable) {
                    onInvalidationFailed(info, failed)
                    return@collect
                }
                latest.value = info
            }
        }
        launch {
            latest.filterNotNull().conflate().collect { info ->
                try {
                    verify(info)
                } catch (cancelled: CancellationException) {
                    if (!currentCoroutineContext().isActive) throw cancelled
                    onVerificationFailed(info, cancelled)
                } catch (failed: Throwable) {
                    // A dead verifier must not end the subscription: the next
                    // network change is the only chance to recover.
                    onVerificationFailed(info, failed)
                }
            }
        }
    }
}
