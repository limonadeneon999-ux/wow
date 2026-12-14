package dev.cellguard.app.di

import android.content.Context
import dev.cellguard.app.data.engine.EngineCoordinator
import dev.cellguard.app.data.engine.EngineRepository
import dev.cellguard.app.data.net.NetworkMonitor
import dev.cellguard.app.data.repo.AppRepository
import dev.cellguard.app.data.repo.JournalRepository
import dev.cellguard.app.data.repo.PackageMonitor
import dev.cellguard.app.data.repo.RulesRepository
import dev.cellguard.app.data.repo.SettingsRepository
import dev.cellguard.app.data.root.RootShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import dev.cellguard.app.data.net.NetworkEventPipeline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    val ownPackage: String = appContext.packageName
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val rootShell = RootShell()
    val engine = EngineRepository(appContext, rootShell)
    val appRepository = AppRepository(appContext)
    val rulesRepository = RulesRepository(appContext)
    val settingsRepository = SettingsRepository(appContext)
    val journalRepository = JournalRepository(appContext)
    val networkMonitor = NetworkMonitor(appContext)

    val coordinator = EngineCoordinator(
        engine = engine,
        rulesRepository = rulesRepository,
        journalRepository = journalRepository,
        networkMonitor = networkMonitor,
    )

    private val _packageEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emitted when apps are installed, removed or updated. */
    val packageEvents: SharedFlow<Unit> = _packageEvents.asSharedFlow()

    private val packageMonitor = PackageMonitor(appContext) {
        applicationScope.launch {
            _packageEvents.emit(Unit)
            resyncAfterPackageChange()
        }
    }

    fun start() {
        applicationScope.launch { journalRepository.load() }
        applicationScope.launch {
            // Every event invalidates the current proof immediately; only the
            // verification is conflated, so a root command in flight is never
            // cancelled and a burst of events never queues several of them.
            NetworkEventPipeline(
                invalidate = { info -> coordinator.onNetworkChanged(info) },
                verify = { info ->
                    if (info.subscriptionFailed) {
                        // The network is unknown: no state may be claimed, and
                        // pushing an interface list now would be a guess.
                        return@NetworkEventPipeline
                    }
                    // A network event may add or remove a cellular interface, even
                    // when the active network is Wi-Fi. One verification re-syncs
                    // the list, reads a fresh engine status and republishes the
                    // protection state from it: the old proof never survives.
                    coordinator.refresh(appRepository.load())
                },
                // A proof that could not be invalidated must not be verified: the
                // state goes to ERROR instead of being re-published as current.
                onInvalidationFailed = { _, _ -> coordinator.onNetworkProofLost() },
                onVerificationFailed = { _, _ -> coordinator.onVerificationFailed() },
            ).collect(networkMonitor.observe())
        }
        packageMonitor.start()
    }

    private suspend fun resyncAfterPackageChange() {
        val apps = appRepository.load()
        val status = coordinator.refresh(apps)
        if (!status.moduleInstalled) return
        val result = coordinator.reconcile(apps)
        coordinator.record(
            packageName = "engine",
            label = "Applications",
            action = "PACKAGES",
            detail = if (result.success) {
                "Changement de paquets détecté · ${result.status.blockedUidCount} UID synchronisés"
            } else {
                "Résynchronisation après changement de paquets impossible"
            },
            success = result.success,
        )
    }
}
