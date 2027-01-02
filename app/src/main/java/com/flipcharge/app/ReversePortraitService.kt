package com.flipcharge.app

import android.app.*
import android.content.*
import android.content.pm.ActivityInfo
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.*
import android.provider.Settings
import android.view.*

// Process-local custody of exactly one overlay, including a failed add or
// removal. Keep the original manager and View, not a service callback
// or method reference. Their original Android context may remain reachable
// only while the exact window still needs verified cleanup.
private class OwnedRotationWindow(val view: View, val manager: WindowManager)
private val processOverlayWindows = OverlayProcessOwnership<OwnedRotationWindow>()

class ReversePortraitService : Service() {

    private lateinit var prefs: AppPreferences
    private lateinit var healthStore: RuntimeHealthStore
    private lateinit var windowManager: WindowManager
    private lateinit var orientationEngine: RotationOrientationEngine

    private val foregroundTracker = ForegroundAppTracker()
    private val appliedOrientation = OverlayOrientationState()

    private lateinit var overlayOwner: OverlayProcessOwnership.Owner
    private var overlayHandle: OwnedRotationWindow? = null
    private val overlayView: View? get() = overlayHandle?.view
    private var overlayParams: WindowManager.LayoutParams? = null
    private var overlayRemovalUnconfirmed = false
    private val permissionRecovery = OverlayPermissionRecovery()

    private var powerReceiverRegistered = false
    private var screenReceiverRegistered = false
    private var foregroundStarted = false
    private var appMonitorRunning = false
    private var suppressedByExcludedApp = false
    private var screenOn = true

    private val handler = Handler(Looper.getMainLooper())

    private lateinit var overlayPermissionWatch: OverlayPermissionWatch
    private var watchedAppOps: AppOpsManager? = null
    private var permissionFallbackScheduled = false

    private val permissionSignalRunnable = Runnable {
        if (ownsCurrentGeneration()) overlayPermissionWatch.onSignal()
    }

    private val permissionListener = AppOpsManager.OnOpChangedListener { op, changedPackage ->
        if (overlayPermissionWatch.acceptsSignal(op, changedPackage)) {
            handler.post(permissionSignalRunnable)
        }
    }

    private val permissionFallbackRunnable = object : Runnable {
        override fun run() {
            permissionFallbackScheduled = false
            if (ownsCurrentGeneration() && overlayPermissionWatch.needsFallback(
                    watchedAppOps != null, screenOn, prefs.readState().active,
                )
            ) {
                overlayPermissionWatch.poll()
                updatePermissionFallback(prefs.readState())
            }
        }
    }

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!ownsCurrentGeneration()) return
            checkForegroundApp()
            if (appMonitorRunning && ownsCurrentGeneration()) {
                handler.postDelayed(this, APP_MONITOR_INTERVAL_MS)
            }
        }
    }

    private val preferenceListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            applyCurrentState()
        }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!ownsCurrentGeneration()) return
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    prefs.updateChargingState(true)
                    applyCurrentState()
                }

                Intent.ACTION_POWER_DISCONNECTED -> {
                    prefs.updateChargingState(false)
                    applyCurrentState()
                }
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!ownsCurrentGeneration()) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    applyCurrentState()
                }

                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    stopPermissionFallback()
                    orientationEngine.stop()
                    stopAppMonitor()
                    suppressedByExcludedApp = false
                    writeHealthAndRefreshNotification(healthStore.read().afterScreenOff())
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        prefs = AppPreferences(this)
        healthStore = RuntimeHealthStore(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        overlayOwner = processOverlayWindows.begin()
        screenOn = getSystemService(android.os.PowerManager::class.java)?.isInteractive ?: true

        orientationEngine = RotationOrientationEngine(this) { orientation ->
            if (
                ownsCurrentGeneration() &&
                screenOn &&
                prefs.readState().effectiveMode == ActiveRotationMode.PERMANENT_AUTO &&
                !suppressedByExcludedApp
            ) {
                val attached = showOrUpdateOverlay(orientation)
                if (!ownsCurrentGeneration()) {
                    false
                } else {
                    if (!attached && !Settings.canDrawOverlays(this)) {
                        // Revoked permission is terminal until normal reconciliation
                        // after the owner re-grants it; don't retry a known denial.
                        applyCurrentState()
                    } else {
                        writeHealthAndRefreshNotification(
                            if (attached) RuntimeHealth.ACTIVE_AUTO else RuntimeHealth.OVERLAY_ERROR,
                        )
                    }
                    attached
                }
            } else false
        }

        healthStore.write(RuntimeHealth.STARTING)
        createNotificationChannel()
        startForegroundInternal()
        registerOverlayPermissionWatch()
        prefs.addListener(preferenceListener)
        registerScreenReceiver()
        ChargingStateDetector.syncIntoPreferences(this)
        applyCurrentState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!ownsCurrentGeneration()) return START_NOT_STICKY
        if (intent?.action == RotationController.ACTION_STOP_ALL) {
            RotationController.stopAll(this)
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        ChargingStateDetector.syncIntoPreferences(this)
        applyCurrentState()

        return if (prefs.readState().serviceNeeded) {
            START_STICKY
        } else {
            START_NOT_STICKY
        }
    }

    private fun ownsCurrentGeneration(): Boolean =
        ::overlayOwner.isInitialized && processOverlayWindows.isCurrent(overlayOwner)

    private fun applyCurrentState() {
        if (!ownsCurrentGeneration()) return
        registerPowerReceiverIfNeeded()

        val state = prefs.readState()
        updatePermissionFallback(state)

        // A service restart must not lose unresolved predecessor custody.
        // Cleanup uses that exact old View and its original WindowManager.
        if (!processOverlayWindows.clearPredecessor(overlayOwner, ::removeWindowSafely)) {
            if (!ownsCurrentGeneration()) return
            orientationEngine.stop()
            stopAppMonitor()
            foregroundTracker.reset()
            suppressedByExcludedApp = false
            permissionRecovery.cancel()
            healthStore.write(RuntimeHealth.OVERLAY_ERROR)
            updateNotification()
            RotationController.notifyStateChanged(this)
            if (!state.serviceNeeded) stopSelf()
            return
        }
        if (!ownsCurrentGeneration()) return

        if (!state.serviceNeeded) {
            permissionRecovery.cancel()
            orientationEngine.stop()
            stopAppMonitor()
            suppressedByExcludedApp = false
            foregroundTracker.reset()
            val removed = removeOverlay()
            if (!ownsCurrentGeneration()) return
            healthStore.write(if (removed) RuntimeHealth.IDLE else RuntimeHealth.OVERLAY_ERROR)
            RotationController.notifyStateChanged(this)
            stopSelf()
            return
        }

        if (state.active && !Settings.canDrawOverlays(this)) {
            permissionRecovery.cancel()
            orientationEngine.stop()
            stopAppMonitor()
            suppressedByExcludedApp = false
            val removed = removeOverlay()
            if (!ownsCurrentGeneration()) return
            healthStore.write(
                if (removed) RuntimeHealth.MISSING_OVERLAY_PERMISSION else RuntimeHealth.OVERLAY_ERROR,
            )
            updateNotification()
            RotationController.notifyStateChanged(this)
            return
        }

        updateAppMonitorState(state)

        if (suppressedByExcludedApp) {
            permissionRecovery.cancel()
            orientationEngine.stop()
            val removed = removeOverlay()
            if (!ownsCurrentGeneration()) return
            healthStore.write(
                if (removed) RuntimeHealth.SUSPENDED_APP_EXCEPTION else RuntimeHealth.OVERLAY_ERROR,
            )
            updateNotification()
            RotationController.notifyStateChanged(this)
            return
        }

        when (state.effectiveMode) {
            ActiveRotationMode.OFF -> {
                permissionRecovery.cancel()
                orientationEngine.stop()
                val removed = removeOverlay()
                if (!ownsCurrentGeneration()) return
                healthStore.write(
                    if (!removed) {
                        RuntimeHealth.OVERLAY_ERROR
                    } else if (state.autoChargeEnabled) {
                        RuntimeHealth.WAITING_CHARGER
                    } else {
                        RuntimeHealth.IDLE
                    },
                )
            }

            ActiveRotationMode.FORCE_REVERSE_PORTRAIT -> {
                orientationEngine.stop()

                val attached = showOrUpdateOverlay(
                    ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
                )
                if (!ownsCurrentGeneration()) return

                healthStore.write(
                    if (!attached) {
                        RuntimeHealth.OVERLAY_ERROR
                    } else if (state.source == ActivationSource.CHARGING) {
                        RuntimeHealth.ACTIVE_CHARGING
                    } else {
                        RuntimeHealth.ACTIVE_MANUAL
                    },
                )
            }

            ActiveRotationMode.PERMANENT_AUTO -> {
                if (!screenOn) {
                    // Preserve #42 suspension and defer any permission
                    // recovery to the next eligible screen-on request.
                    orientationEngine.stop()
                    healthStore.write(
                        if (overlayRemovalUnconfirmed) RuntimeHealth.OVERLAY_ERROR
                        else RuntimeHealth.SUSPENDED_SCREEN_OFF,
                    )
                } else {
                    val attached = showOrUpdateOverlay(
                        orientationEngine.lastOrientationOrDefault(),
                    )
                    if (!ownsCurrentGeneration()) return

                    if (!orientationEngine.start()) {
                        permissionRecovery.cancel()
                        val removed = removeOverlay()
                        if (!ownsCurrentGeneration()) return
                        healthStore.write(
                            if (removed) RuntimeHealth.SENSOR_UNAVAILABLE else RuntimeHealth.OVERLAY_ERROR,
                        )
                    } else if (!attached) {
                        orientationEngine.resetLastApplied()
                        healthStore.write(RuntimeHealth.OVERLAY_ERROR)
                    } else {
                        healthStore.write(RuntimeHealth.ACTIVE_AUTO)
                    }
                }
            }
        }

        if (!ownsCurrentGeneration()) return
        updateNotification()
        RotationController.notifyStateChanged(this)
    }

    private fun showOrUpdateOverlay(requestedOrientation: Int): Boolean {
        if (!ownsCurrentGeneration() ||
            !processOverlayWindows.clearPredecessor(overlayOwner, ::removeWindowSafely) ||
            !ownsCurrentGeneration()
        ) return false
        if (!Settings.canDrawOverlays(this)) {
            permissionRecovery.cancel()
            removeOverlay()
            return false
        }
        if (!canRecoverOverlay(requestedOrientation)) return false

        // A previous removal can fail or remain unconfirmed. Never update
        // or replace that window as though it had safely disappeared.
        if (overlayRemovalUnconfirmed) {
            if (!removeOverlay() || !canRecoverOverlay(requestedOrientation)) return false
        }

        val hadExistingView = overlayView != null
        val eligible = canRecoverOverlay(requestedOrientation)
        val allowFreshRecovery = permissionRecovery.take(allowedToAttach = eligible)
        if (!eligible) return false
        return applyOverlayWithBoundedRecovery(
            hadExistingView = hadExistingView,
            allowFreshRecovery = allowFreshRecovery,
            apply = { applyOverlayOnce(requestedOrientation) },
            safelyRemove = { removeOverlay() },
            canFreshAttach = { canRecoverOverlay(requestedOrientation) },
        )
    }

    private fun canRecoverOverlay(requestedOrientation: Int): Boolean {
        val state = prefs.readState()
        if (!ownsCurrentGeneration() || !state.serviceNeeded || !state.active || suppressedByExcludedApp ||
            !Settings.canDrawOverlays(this)
        ) return false
        return when (state.effectiveMode) {
            ActiveRotationMode.OFF -> false
            ActiveRotationMode.FORCE_REVERSE_PORTRAIT ->
                requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            ActiveRotationMode.PERMANENT_AUTO -> screenOn &&
                (requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT ||
                    requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT)
        }
    }

    private fun applyOverlayOnce(requestedOrientation: Int): Boolean {
        if (!ownsCurrentGeneration()) return false
        val tracked = overlayHandle
        if (tracked != null && !processOverlayWindows.ownsHandle(overlayOwner, tracked)) return false
        if (overlayView == null || overlayParams == null) appliedOrientation.invalidate()
        return appliedOrientation.ensure(requestedOrientation) {
            val current = overlayView
            if (current == null) {
                val view = View(this).apply {
                    alpha = 0.01f
                    isClickable = false
                    isFocusable = false
                }
                val params = WindowManager.LayoutParams(
                    1,
                    1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = 0
                    y = 0
                    screenOrientation = requestedOrientation
                }
                val handle = OwnedRotationWindow(view, windowManager)
                // Reserve exact custody before addView, even if add throws.
                check(processOverlayWindows.reserve(overlayOwner, handle))
                overlayHandle = handle
                overlayParams = params
                handle.manager.addView(handle.view, params)
            } else {
                val params = checkNotNull(overlayParams)
                params.screenOrientation = requestedOrientation
                val handle = checkNotNull(overlayHandle)
                check(processOverlayWindows.ownsHandle(overlayOwner, handle))
                handle.manager.updateViewLayout(current, params)
            }
        }
    }

    /**
     * Only discard our window reference after positive detach evidence.
     * The tiny owned View is noninteractive and all calls are on main.
     * Immediate removal is needed before a bounded same-event fresh attach;
     * if detachment is deferred or ambiguous, retain the reference and fail.
     */
    private fun removeOverlay(): Boolean {
        appliedOrientation.invalidate()
        val handle = overlayHandle
        if (handle == null) {
            overlayParams = null
            overlayRemovalUnconfirmed = processOverlayWindows.hasOwnedHandle(overlayOwner)
            return !overlayRemovalUnconfirmed
        }

        val outcome = processOverlayWindows.removeOwned(
            overlayOwner, handle, ::removeWindowSafely,
        )
        // NOT_OWNED means a newer generation already proved this exact
        // slot detached and replaced/cleared it. Do not touch its window.
        overlayRemovalUnconfirmed = outcome == OwnedOverlayRemoval.UNRESOLVED
        if (!overlayRemovalUnconfirmed) {
            overlayHandle = null
            overlayParams = null
        }
        return !overlayRemovalUnconfirmed
    }

    private fun removeWindowSafely(handle: OwnedRotationWindow): Boolean {
        val view = handle.view
        val outcome = try {
            handle.manager.removeViewImmediate(view)
            OverlayRemovalOutcome.REMOVED
        } catch (error: RuntimeException) {
            classifyOverlayRemovalFailure(error)
        }
        return isOverlayRemovalConfirmed(
            outcome, view.isAttachedToWindow, view.parent != null,
        )
    }

    private fun registerOverlayPermissionWatch() {
        overlayPermissionWatch = OverlayPermissionWatch(
            ownPackage = packageName,
            operation = AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
            readPermission = { Settings.canDrawOverlays(this) },
            reconcile = {
                if (ownsCurrentGeneration()) {
                    // App-ops signals are not proof that the old window is
                    // still valid, including a fast revoke/regrant sequence.
                    appliedOrientation.invalidate()
                    permissionRecovery.request()
                    applyCurrentState()
                }
            },
        )
        overlayPermissionWatch.start()
        val manager = getSystemService(AppOpsManager::class.java) ?: return
        try {
            // Observe only our existing overlay permission, never app
            // usage or another package. The callback posts to this service's
            // main Handler before touching the WindowManager or state.
            manager.startWatchingMode(
                AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                packageName,
                permissionListener,
            )
            watchedAppOps = manager
        } catch (_: RuntimeException) {
            // A vendor/service failure may leave partial registration.
            runCatching { manager.stopWatchingMode(permissionListener) }
            // Normal state reconciliation schedules a bounded active-screen
            // permission-only fallback if watching could not be established.
        }
    }

    private fun updatePermissionFallback(state: FlipState) {
        if (ownsCurrentGeneration() && overlayPermissionWatch.needsFallback(watchedAppOps != null, screenOn, state.active)) {
            if (!permissionFallbackScheduled) {
                permissionFallbackScheduled = true
                handler.postDelayed(permissionFallbackRunnable, PERMISSION_FALLBACK_INTERVAL_MS)
            }
        } else {
            stopPermissionFallback()
        }
    }

    private fun stopPermissionFallback() {
        permissionFallbackScheduled = false
        handler.removeCallbacks(permissionFallbackRunnable)
    }

    private fun stopOverlayPermissionWatch() {
        // Close before unregistering: binder callbacks already in flight
        // or already posted must not reconcile after service destruction.
        overlayPermissionWatch.stop()
        stopPermissionFallback()
        handler.removeCallbacks(permissionSignalRunnable)
        watchedAppOps?.let { manager ->
            runCatching { manager.stopWatchingMode(permissionListener) }
        }
        watchedAppOps = null
    }

    private fun registerPowerReceiverIfNeeded() {
        val needed = prefs.readState().autoChargeEnabled

        if (needed && !powerReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(
                    powerReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(powerReceiver, filter)
            }

            powerReceiverRegistered = true
        } else if (!needed && powerReceiverRegistered) {
            try {
                unregisterReceiver(powerReceiver)
            } catch (_: Exception) {
            }
            powerReceiverRegistered = false
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(
                screenReceiver,
                filter,
                Context.RECEIVER_NOT_EXPORTED,
            )
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }

        screenReceiverRegistered = true
    }

    private fun updateAppMonitorState(state: FlipState) {
        val shouldMonitor =
            screenOn &&
                state.active &&
                prefs.getExcludedApps().isNotEmpty() &&
                UsageAccessHelper.hasUsageAccessPermission(this)

        if (shouldMonitor && !appMonitorRunning) {
            appMonitorRunning = true
            handler.post(monitorRunnable)
        } else if (!shouldMonitor) {
            stopAppMonitor()
            suppressedByExcludedApp = false
            foregroundTracker.reset()
        }
    }

    private fun checkForegroundApp() {
        if (!ownsCurrentGeneration()) return
        val foreground = foregroundTracker.resolve(this)
        val excluded =
            foreground != null &&
                prefs.getExcludedApps().contains(foreground)

        if (excluded != suppressedByExcludedApp) {
            suppressedByExcludedApp = excluded

            if (excluded) {
                orientationEngine.stop()
                permissionRecovery.cancel()
                val removed = removeOverlay()
                if (!ownsCurrentGeneration()) return
                healthStore.write(
                    if (removed) RuntimeHealth.SUSPENDED_APP_EXCEPTION else RuntimeHealth.OVERLAY_ERROR,
                )
                updateNotification()
                RotationController.notifyStateChanged(this)
            } else {
                applyCurrentState()
            }
        }
    }

    private fun stopAppMonitor() {
        appMonitorRunning = false
        handler.removeCallbacks(monitorRunnable)
    }

    private fun startForegroundInternal() {
        if (!ownsCurrentGeneration() || foregroundStarted) return

        val notification = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            @Suppress("DEPRECATION")
            startForeground(NOTIFICATION_ID, notification)
        }

        foregroundStarted = true
    }

    private fun updateNotification() {
        if (!ownsCurrentGeneration()) return
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification())
    }

    // Sensor/screen events can change observed health without applyCurrentState().
    // Avoid re-posting the notification on repeated stable sensor samples.
    private fun writeHealthAndRefreshNotification(status: RuntimeHealth) {
        if (!ownsCurrentGeneration()) return
        if (healthStore.read() == status) return
        healthStore.write(status)
        // Notification delivery is best effort; the observed health remains authoritative.
        try {
            updateNotification()
        } catch (_: RuntimeException) {
            // A transient platform notification failure must not stop orientation control.
        }
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, ReversePortraitService::class.java).apply {
                action = RotationController.ACTION_STOP_ALL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val text = AppStrings.get(this, healthStore.read().notificationTextRes())

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_rotate_180)
            .setContentTitle(AppStrings.get(this, R.string.app_name))
            .setContentText(text)
            .setContentIntent(openPending)
            .addAction(
                Notification.Action.Builder(
                    null,
                    AppStrings.get(this, R.string.notification_stop),
                    stopPending,
                ).build(),
            )
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                AppStrings.get(this, R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopOverlayPermissionWatch()
        permissionRecovery.cancel()
        prefs.removeListener(preferenceListener)
        orientationEngine.stop()
        stopAppMonitor()
        foregroundTracker.reset()

        if (powerReceiverRegistered) {
            try {
                unregisterReceiver(powerReceiver)
            } catch (_: Exception) {
            }
        }

        if (screenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Exception) {
            }
        }

        val removed = removeOverlay()
        val predecessorRemoved = if (ownsCurrentGeneration()) {
            processOverlayWindows.clearPredecessor(overlayOwner, ::removeWindowSafely)
        } else true

        // Stale destruction must not overwrite current runtime health.
        if (ownsCurrentGeneration()) {
            if (!removed || !predecessorRemoved) {
                healthStore.write(RuntimeHealth.OVERLAY_ERROR)
            } else if (prefs.readState().serviceNeeded) {
                healthStore.write(RuntimeHealth.SERVICE_STOPPED)
            } else {
                healthStore.write(RuntimeHealth.IDLE)
            }
            RotationController.notifyStateChanged(this)
        }
        // Unresolved slot remains process-owned, exact View/manager only.
        processOverlayWindows.end(overlayOwner)
        // The global slot, not this doomed instance, owns any unresolved
        // exact window. Drop local aliases even when cleanup was ambiguous.
        overlayHandle = null
        overlayParams = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "flipcharge_rotation_service"
        private const val NOTIFICATION_ID = 180
        private const val APP_MONITOR_INTERVAL_MS = 2_000L
        private const val PERMISSION_FALLBACK_INTERVAL_MS = 2_000L
    }
}
