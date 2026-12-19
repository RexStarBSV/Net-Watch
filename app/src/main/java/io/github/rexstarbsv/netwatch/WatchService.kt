package io.github.rexstarbsv.netwatch

import android.app.*
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log

class WatchService : Service() {
    private lateinit var cm: ConnectivityManager
    private lateinit var nm: NotificationManager
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var logic: GraceLogic
    private var started = false
    private var iconLost = false
    private val graceTask = Runnable { apply(logic.graceElapsed()) }

    private val link = LinkState()
    private var startMs = 0L
    private var tracker = RoutineTracker(0)
    private val gate = LossGate()
    private val releaseTask = Runnable { recompute() }
    private val airplaneReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { handler.post { airplaneChanged(readAirplane(), true) } }
    }
    private var routineAuto = false
    private val routineTimeout = Runnable { tracker.expire(SystemClock.elapsedRealtime())?.let { routineDone(it) } }
    private val outages = OutageLogger { e, d, dur, at -> log.add(e, d, dur, at) }
    @Volatile private var lastKind = "network"
    private val log get() = EventLog.get(this)

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { handler.post { link.defaultSeen = true } }
        override fun onLost(network: Network) {
            handler.post { link.defaultSeen = true; link.defaultValidated = false; link.defaultIsVpn = false; recompute() }
        }
        // Only a VALIDATED network counts as connected; onAvailable alone says nothing about internet.
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            if (ok) lastKind = when {
                vpn -> "VPN"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
                else -> "network"
            }
            handler.post { link.defaultSeen = true; link.defaultValidated = ok; link.defaultIsVpn = vpn; recompute() }
        }
    }

    /** The networks underneath a VPN: everything that is not a VPN and offers internet. */
    private val underlyingCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { handler.post { link.underlyingSeen = true } }
        override fun onLost(network: Network) { handler.post { link.underlyingSeen = true; link.underlying.remove(network); recompute() } }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            handler.post { link.underlyingSeen = true; link.underlying[network] = ok; recompute() }
        }
    }

    private fun recompute() {
        if (!link.known(SystemClock.elapsedRealtime() - startMs)) return
        update(link.connected())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        cm = getSystemService(ConnectivityManager::class.java)
        nm = getSystemService(NotificationManager::class.java)
        Channels.ensure(this)
        nm.cancel(ID_ALERT)
        logic = GraceLogic(Prefs.graceSec(this) * 1000L)
        try {
            startForeground(ID_WATCH, watchNotification(false), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException: Android refused a restart from the background.
            Log.w("NetWatch", "cannot run as a foreground service now: " + e.message)
            stopSelf()
            return
        }
        started = true
        instance = this
        log.add(Ev.WATCH, "started")
        AutoPrefs.openOutage(this)?.let {
            log.add(Ev.RESTORED, "ended while Net Watch was not watching")
            AutoPrefs.setOpenOutage(this, null)
        }
        running = true
        cm.registerDefaultNetworkCallback(callback)
        cm.registerNetworkCallback(
            NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build(),
            underlyingCallback)
        RoutineBus.onOpened = { hold -> handler.post { routineOpened(hold) } }
        gate.airplane(readAirplane(), SystemClock.elapsedRealtime())
        registerReceiver(airplaneReceiver, android.content.IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED))
        startMs = SystemClock.elapsedRealtime()
        handler.postDelayed({ recompute() }, LinkState.STARTUP_WAIT_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Each start puts the notice back: after a swipe (the delete intent) and when the app is opened.
        try {
            startForeground(ID_WATCH, watchNotification(iconLost), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: IllegalStateException) {
            Log.w("NetWatch", "cannot show the notice now: " + e.message)
        }
        return START_STICKY
    }

    private fun watchNotification(lost: Boolean): Notification =
        Notification.Builder(this, Channels.WATCH)
            .setSmallIcon(if (lost) R.drawable.ic_stat_lost else R.drawable.ic_stat_watching)
            .setContentTitle("Net Watch")
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            // Swiping the notice away starts this running service again, which puts the notice and its icon straight back.
            .setDeleteIntent(PendingIntent.getService(this, 5, Intent(this, WatchService::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()

    private fun methodNow() = FixMethod.resolve(AutoPrefs.method(this), FixMethod.isSamsung(Build.MANUFACTURER), FixApp.installed(this))

    private fun readCtx() = Ctx.read(
        readAirplane = { readAirplane() },
        audioMode = getSystemService(AudioManager::class.java).mode)

    private fun readAirplane() = Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1

    private fun airplaneChanged(on: Boolean, logIt: Boolean) {
        if (on == gate.airplaneOn) return
        val mono = SystemClock.elapsedRealtime()
        gate.airplane(on, mono)
        tracker.airplane(on, mono)
        if (logIt) log.add(Ev.AIRPLANE, if (on) "on" else "off")
        if (on && logic.cancelPending()) {
            // A loss that had not been alerted yet is not an outage once airplane mode is on.
            handler.removeCallbacks(graceTask)
            state = null
            syncIcon()
        }
        if (!on) handler.postDelayed(releaseTask, LossGate.SETTLE_MS + 500)
    }

    private fun syncIcon() {
        if (iconLost != logic.lost) {
            iconLost = logic.lost
            nm.notify(ID_WATCH, watchNotification(iconLost))
        }
    }

    private fun autoFix() = AutoFix(history = AutoPrefs.loadHistory(this), onHistory = { AutoPrefs.saveHistory(this, it) })

    /** Automatic routine fix. Starting another app from the background needs the optional "appear on top" permission. */
    private fun startRoutineAuto() {
        if (!Settings.canDrawOverlays(this)) {
            log.add(Ev.FIX, "Auto: routine fix needs \"Allow Net Watch to appear on top\", tap Go on the notice")
            info(ID_AUTO, "The automatic fix needs the optional \"appear on top\" permission. Tap Go instead.")
            return
        }
        val skip = autoFix().begin(System.currentTimeMillis(), readCtx())
        if (skip != null) {
            log.add(Ev.FIX, "Auto: routine fix skipped, $skip")
            if (skip == "a call is active") info(ID_AUTO, "Net Watch did not run the routine fix: a call is active")
            return
        }
        routineAuto = true
        if (!FixApp.launch(this)) {
            routineAuto = false
            autoFix().finish(false)
            log.add(Ev.FIX, "Auto: routine fix could not start Net Watch Fix (is it installed?)")
            info(ID_AUTO, "Net Watch Fix could not be started. Is the Net Watch Fix app installed?")
        }
    }

    private fun routineOpened(holdMs: Long) {
        val auto = routineAuto
        routineAuto = false
        tracker = RoutineTracker(holdMs)
        tracker.begin(SystemClock.elapsedRealtime(), auto, logic.lost)
        log.add(Ev.FIX, "Routine fix: Net Watch Fix opened (" + (if (auto) "auto" else "Go") + ")")
        handler.removeCallbacks(routineTimeout)
        handler.postDelayed(routineTimeout, tracker.windowMs())
    }

    private fun routineDone(o: RoutineOutcome) {
        handler.removeCallbacks(routineTimeout)
        log.add(Ev.FIX, o.text(), o.ms)
        // A successful Go also clears the automatic failure count.
        if (o.counted) autoFix().finish(o.backIn) else if (o.backIn) autoFix().finish(true)
        info(ID_AUTO, o.text())
        handler.post { recompute() }
    }

    private fun info(id: Int, title: String) {
        val b = Notification.Builder(this, Channels.INFO).setSmallIcon(R.drawable.ic_stat_watching)
            .setContentTitle(title).setOnlyAlertOnce(true).setTimeoutAfter(15000).setAutoCancel(true)
        nm.notify(id, b.build())
    }

    private fun update(connected: Boolean) {
        airplaneChanged(readAirplane(), true)
        val wasLost = logic.lost
        val now = System.currentTimeMillis()
        val mono = SystemClock.elapsedRealtime()
        val since = logic.lostSinceMs
        val why = gate.reason(mono, tracker.active)
        if (!connected && !logic.lost && why != null) {
            // Airplane mode, or a routine fix in progress: not an outage. Look again in a second.
            note = why
            handler.removeCallbacks(releaseTask)
            handler.postDelayed(releaseTask, 1000)
            return
        }
        note = null
        val a = logic.onState(connected, now)
        if (!wasLost && logic.lost) {
            outages.began(if (link.defaultIsVpn) "VPN is up but the link underneath is lost" else "$lastKind lost")
        } else if (wasLost && !logic.lost) {
            outages.ended(a, since, now)
        }
        state = if (connected) null else logic.lostSinceMs
        syncIcon()
        if (connected) tracker.onConnected(mono)?.let { routineDone(it) }
        apply(a)
    }

    private fun apply(a: Action) {
        when (a) {
            Action.SCHEDULE_ALERT -> handler.postDelayed(graceTask, logic.graceMs)
            Action.CANCEL_ALERT -> handler.removeCallbacks(graceTask)
            Action.SHOW_LOST -> {
                outages.qualified(logic.lostSinceMs); AutoPrefs.setOpenOutage(this, logic.lostSinceMs); showLost()
                if (AutoPrefs.auto(this) && FixMethod.canAutomate(methodNow())) startRoutineAuto()
            }
            Action.SHOW_RESTORED -> { handler.removeCallbacks(graceTask); AutoPrefs.setOpenOutage(this, null); showRestored() }
            Action.NONE -> {}
        }
    }

    private fun showLost() {
        val n = Notification.Builder(this, Channels.ALERT)
            .setSmallIcon(R.drawable.ic_stat_lost)
            .setContentTitle("Network connection lost")
            .setCategory(Notification.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .addAction(goAction())
            .setContentIntent(settingsIntent(this))
            .build()
        nm.notify(ID_ALERT, n)
    }

    private fun goAction(): Notification.Action = when (methodNow()) {
        Method.ROUTINE -> {
            val pi = PendingIntent.getActivity(this, 4, Intent(this, GoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            Notification.Action.Builder(null, "Go", pi).apply {
                if (Build.VERSION.SDK_INT >= 31) setAuthenticationRequired(true)
            }.build()
        }
        Method.PANEL -> Notification.Action.Builder(null, "Network settings", settingsIntent(this)).build()
    }

    private fun showRestored() {
        nm.cancel(ID_ALERT)
        info(ID_ALERT, "Connection restored")
    }

    override fun onDestroy() {
        if (started) {
            running = false
            instance = null
            state = null
            note = null
            RoutineBus.onOpened = null
            try { unregisterReceiver(airplaneReceiver) } catch (e: IllegalArgumentException) { Log.w("NetWatch", "receiver was not registered") }
            handler.removeCallbacksAndMessages(null)
            log.add(Ev.WATCH, "stopped")
            for (cb in listOf(callback, underlyingCallback)) {
                try { cm.unregisterNetworkCallback(cb) } catch (e: IllegalArgumentException) {
                    Log.w("NetWatch", "callback was not registered")
                }
            }
            nm.cancel(ID_ALERT)
        }
        super.onDestroy()
    }

    companion object {
        const val ID_WATCH = 1
        const val ID_ALERT = 2
        const val ID_AUTO = 3
        @Volatile var running = false
        /** Time the current outage began, or null when connected. */
        @Volatile var state: Long? = null
        /** Why a loss is being ignored right now ("Airplane mode", "Fix in progress"), or null. */
        @Volatile var note: String? = null
        @Volatile private var instance: WatchService? = null

        /** Applies a changed wait without restarting the service (which would log a stop and a start). */
        fun refreshGrace(c: Context) { instance?.let { it.logic.graceMs = Prefs.graceSec(c) * 1000L } }

        fun start(c: Context) = c.startForegroundService(Intent(c, WatchService::class.java))
        fun stop(c: Context) { c.stopService(Intent(c, WatchService::class.java)) }

        fun settingsIntent(c: Context): PendingIntent =
            PendingIntent.getActivity(c, 1, settingsIntent(), PendingIntent.FLAG_IMMUTABLE)

        fun settingsIntent(): Intent = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun openSettings(c: Context) {
            try { c.startActivity(settingsIntent()) } catch (e: ActivityNotFoundException) {
                c.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
