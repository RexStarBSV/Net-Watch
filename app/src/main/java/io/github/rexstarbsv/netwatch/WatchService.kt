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
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.telephony.TelephonyManager
import android.net.wifi.WifiManager
import android.util.Log

class WatchService : Service() {
    private lateinit var cm: ConnectivityManager
    private lateinit var nm: NotificationManager
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var logic: GraceLogic
    private var started = false
    private var iconLost = false
    private val graceTask = Runnable {
        if (logic.lost && !logic.alertShown && (userRadioOff() || switchedOffDuring(logic.lostSinceMs))) dropPendingLoss() else apply(logic.graceElapsed())
    }
    private val deferral = LossDeferral(LOSS_DEFER_MS)
    private val otherNets = HashSet<Network>()

    private val link = LinkState()
    private var startMs = 0L
    private var tracker = RoutineTracker(0)
    private val gate = LossGate()
    private val releaseTask = Runnable { recompute() }
    private val wakeWindow = WakeWindow()
    private var wakeLock: PowerManager.WakeLock? = null
    private val airplaneReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val st = if (intent.hasExtra("state")) intent.getBooleanExtra("state", false) else null
            handler.post { airplaneChanged(st ?: readAirplane(), true); scheduleAirplaneCheck() }
        }
    }
    private val airplaneCheck = Runnable { airplaneChanged(readAirplane(), true) }
    private fun scheduleAirplaneCheck() { handler.removeCallbacks(airplaneCheck); later(500, airplaneCheck) }
    private val wifiReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val on = when (intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, -1)) {
                WifiManager.WIFI_STATE_ENABLED -> true
                WifiManager.WIFI_STATE_DISABLED -> false
                else -> return
            }
            handler.post { logRadio(RadioText.WIFI_ON, on) }
        }
    }
    private var routineAuto = false
    /** Who asked for a fix that waits for the black screen, or null. */
    private var waitingForCover: String? = null
    private var skipLogged: String? = null
    private val testFix = Runnable {
        val ctx = readCtx()
        val no = when {
            !Settings.canDrawOverlays(this) -> "it needs \"Allow Net Watch to appear on top\""
            ctx.callActive -> "a call is active"
            ctx.airplaneOn -> "airplane mode is on"
            tracker.active || waitingForCover != null -> "a fix is already running"
            !openFix("test") -> "Net Watch Fix could not be started"
            else -> null
        }
        if (no != null) log.add(Ev.FIX, "Test: not run, $no")
    }
    private val retryTask = Runnable { if (logic.lost && logic.alertShown && !tracker.active && waitingForCover == null) autoFixNow() }
    private val routineTimeout = Runnable { tracker.expire(SystemClock.elapsedRealtime())?.let { routineDone(it) } }
    private val outages = OutageLogger { e, d, dur, at -> log.add(e, d, dur, at) }
    @Volatile private var lastKind = "network"
    private val log get() = EventLog.get(this)

    private val radioGate = ChangeGate()
    private var cellularSeen = false
    private val radioObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) { readRadios(true); scheduleAirplaneCheck() }
    }
    private val cellularCallback = object : ConnectivityManager.NetworkCallback() {
        private val nets = HashSet<Network>()
        override fun onAvailable(network: Network) {
            handler.post { if (nets.add(network) && cellularSeen && nets.size == 1) log.add(Ev.MOBILE_NET, RadioText.networkDetail(true)); cellularSeen = true; readRadios(true) }
        }
        override fun onLost(network: Network) {
            handler.post { if (nets.remove(network) && nets.isEmpty()) log.add(Ev.MOBILE_NET, RadioText.networkDetail(false)); readRadios(true) }
        }
    }

    private fun dataEnabled(): Boolean? = RadioRules.dataEnabled(
        hasTelephonyData = packageManager.hasSystemFeature("android.hardware.telephony.data"),
        read = { getSystemService(TelephonyManager::class.java).isDataEnabled },
        fallback = { Settings.Global.getInt(contentResolver, RadioText.MOBILE_DATA, -1).let { if (it < 0) null else it != 0 } })

    /** The note shown while a loss is treated as the user's own, matched to the live setting. */
    private fun dataOffNote() = if (dataEnabled() == false) "Mobile data is off" else "Mobile data was switched off during this loss"

    private fun userRadioOff() = RadioRules.userSwitchedOff(dataEnabled() ?: true, otherNets.isNotEmpty())
    private var dataOffAtMs: Long? = null
    private fun switchedOffDuring(lossSinceMs: Long?) = RadioRules.switchedOffDuring(dataOffAtMs, lossSinceMs, otherNets.isNotEmpty())

    private fun logRadio(key: String, on: Boolean, logIt: Boolean = true) {
        val ch = radioGate.changed(key, on) ?: return
        if (key == RadioText.MOBILE_DATA && !ch) dataOffAtMs = System.currentTimeMillis()
        if (logIt) log.add(RadioText.settingEvent(key), RadioText.detail(ch, RadioRules.duringFix(gate.airplaneOn, tracker.active || routineAuto)))
    }

    private fun readRadios(logIt: Boolean) {
        dataEnabled()?.let { logRadio(RadioText.MOBILE_DATA, it, logIt) }
        val w = Settings.Global.getInt(contentResolver, RadioText.WIFI_ON, -1)
        if (w >= 0) logRadio(RadioText.WIFI_ON, w != 0, logIt)
        if (logIt && note != null && started) recompute()
    }

    private fun dropPendingLoss() {
        logic.cancelPending()
        state = null
        note = dataOffNote()
        syncIcon()
        scheduleRelease(RELEASE_POLL_MS)
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { handler.post { link.defaultSeen = true } }
        override fun onLost(network: Network) {
            handler.post { link.defaultSeen = true; link.defaultValidated = false; link.defaultIsVpn = false; link.defaultCaptive = false; recompute() }
        }
        // Only a VALIDATED network counts as connected; onAvailable alone says nothing about internet.
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            val captive = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
            if (ok) lastKind = when {
                vpn -> "VPN"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
                else -> "network"
            }
            handler.post { link.defaultSeen = true; link.defaultValidated = ok; link.defaultIsVpn = vpn; link.defaultCaptive = captive; recompute() }
        }
    }

    /** The networks underneath a VPN: everything that is not a VPN and offers internet. */
    private val underlyingCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { handler.post { link.underlyingSeen = true } }
        override fun onLost(network: Network) { handler.post { link.underlyingSeen = true; link.underlying.remove(network); otherNets.remove(network); recompute() } }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val other = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            handler.post {
                link.underlyingSeen = true; link.underlying[network] = ok
                if (other) otherNets.add(network) else otherNets.remove(network)
                recompute()
            }
        }
    }

    private fun recompute() {
        if (!link.known(SystemClock.elapsedRealtime() - startMs)) return
        val up = link.connected()
        // A link that just came back is tested soon, so a loss found by the test also ends soon.
        if (up && !linkWasUp) { judge.linkBack(); scheduleTest(TEST_SETTLE_MS) }
        linkWasUp = up
        update(up && !judge.down)
    }

    private val judge = TestJudge(false)
    private var testOn = false
    private var testRound = 0
    private var testing = false
    private var linkWasUp = false
    private val testTask = Runnable { runTest() }
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { handler.post { scheduleTest(TEST_SETTLE_MS); retryTask.run() } }
    }

    private fun loadTest() {
        testRound++
        testing = false
        testOn = Prefs.test(this)
        judge.reset(Prefs.testProven(this))
        judge.everyMs = Prefs.testEverySec(this) * 1000L
        judge.needed = TestJudge.neededFor(TestAddress.parse(Prefs.testAddress(this))?.distinctBy { it.host }?.size ?: 1)
        testStatus = null
        handler.removeCallbacks(testTask)
        scheduleTest(0)
        recompute()
    }

    private fun scheduleTest(ms: Long) {
        if (!testOn || testing) return
        handler.removeCallbacks(testTask)
        // No wake lock: the test never keeps the phone awake. It runs again when the screen comes on.
        handler.postDelayed(testTask, ms)
    }

    private fun mayTest(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return TestJudge.mayTest(pm.isInteractive, pm.isDeviceIdleMode, if (Build.VERSION.SDK_INT >= 33) pm.isDeviceLightIdleMode else null)
    }

    private fun canTest() = link.connected() && mayTest()

    /** Right after airplane mode a failure says nothing yet; a success counts at once, so a fix that worked is seen soon. */
    private fun failureCounts() = canTest() && gate.reason(SystemClock.elapsedRealtime(), false) == null

    private fun runTest() {
        if (!testOn || testing) return
        val address = Prefs.testAddress(this)
        val targets = TestAddress.parse(address)
        if (targets == null || !canTest()) { scheduleTest(judge.nextDelayMs()); return }
        testing = true
        val round = testRound
        val net = cm.activeNetwork
        val began = SystemClock.elapsedRealtime()
        Thread({
            val ok = Knock.any(targets)
            handler.post { testDone(round, address, net, ok, SystemClock.elapsedRealtime() - began) }
        }, "NetWatch-round").apply { isDaemon = true }.start()
    }

    private fun testDone(round: Int, address: String, net: Network?, ok: Boolean, tookMs: Long) {
        if (round != testRound) return
        testing = false
        if (ok) {
            if (!judge.proven) Prefs.setTestProven(this, address)
            judge.ok()
            testStatus = Pair(true, System.currentTimeMillis())
        } else if (failureCounts() && net == cm.activeNetwork) {
            // A failure counts only if the network was the same and in use from start to end.
            judge.failed()
            testStatus = Pair(false, System.currentTimeMillis())
        }
        scheduleTest(judge.nextDelayMs(tookMs))
        recompute()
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
            noteStopped()
            stopSelf()
            return
        }
        started = true
        instance = this
        nm.cancel(ID_STOPPED)
        log.add(Ev.WATCH, "started")
        RestartRules.unknownEnd(AutoPrefs.openOutage(this))?.let {
            log.add(it.first, it.second)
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
        cm.registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
            cellularCallback)
        readRadios(false)
        contentResolver.registerContentObserver(Settings.Global.CONTENT_URI, true, radioObserver)
        registerReceiver(wifiReceiver, android.content.IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION))
        RoutineBus.onOpened = { hold, from -> fixRunning = true; handler.post { routineOpened(hold, from) } }
        gate.airplane(readAirplane(), SystemClock.elapsedRealtime())
        registerReceiver(airplaneReceiver, android.content.IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED))
        startMs = SystemClock.elapsedRealtime()
        later(LinkState.STARTUP_WAIT_MS) { recompute() }
        registerReceiver(screenReceiver, android.content.IntentFilter(Intent.ACTION_SCREEN_ON))
        loadTest()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Each start puts the notice back: after a swipe (the delete intent) and when the app is opened.
        try {
            startForeground(ID_WATCH, watchNotification(iconLost), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: IllegalStateException) {
            Log.w("NetWatch", "cannot show the notice now: " + e.message)
            noteStopped()
        }
        return START_STICKY
    }

    /** Android refused to keep Net Watch running: say so in the log and on a plain notice that opens the app. */
    private fun noteStopped() {
        log.add(Ev.WATCH, RestartRules.STOPPED_TEXT)
        val b = Notification.Builder(this, Channels.INFO).setSmallIcon(R.drawable.ic_stat_lost)
            .setContentTitle(RestartRules.STOPPED_TEXT).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(this, 6, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
        nm.notify(ID_STOPPED, b.build())
    }

    /**
     * Runs [task] after [ms] and keeps the phone awake for that long. Handler delays stop in deep
     * sleep, so without the hold a timer set with the screen off could fire late. An exact alarm would
     * need the special exact-alarm permission on Android 12 and later; a short partial wake lock needs
     * only the normal WAKE_LOCK permission and covers just the grace or fix window.
     */
    private fun later(ms: Long, task: Runnable) { hold(ms); handler.postDelayed(task, ms) }
    private fun later(ms: Long, task: () -> Unit) = later(ms, Runnable(task))
    private fun scheduleRelease(ms: Long) { handler.removeCallbacks(releaseTask); later(ms, releaseTask) }

    private fun hold(ms: Long) {
        val need = wakeWindow.extend(SystemClock.elapsedRealtime(), ms + WakeWindow.MARGIN_MS) ?: return
        try {
            val lock = wakeLock ?: getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NetWatch:window").apply { setReferenceCounted(false) }.also { wakeLock = it }
            lock.acquire(need)
        } catch (e: RuntimeException) {
            Log.w("NetWatch", "could not hold the phone awake: " + e.message)
        }
    }

    private fun watchNotification(lost: Boolean): Notification =
        Notification.Builder(this, Channels.WATCH)
            .setSmallIcon(if (lost) R.drawable.ic_stat_lost else R.drawable.ic_stat_watching)
            .setContentTitle("Net Watch")
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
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
        if (!on) later(LossGate.SETTLE_MS + 500, releaseTask)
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
            retryLater(if (skip == AutoFix.COOL_DOWN) autoFix().waitMs(System.currentTimeMillis()) else RETRY_MS)
            if (skip == skipLogged) return
            skipLogged = skip
            log.add(Ev.FIX, "Auto: routine fix skipped, $skip")
            if (skip == "a call is active") info(ID_AUTO, "Net Watch did not run the routine fix: a call is active")
            return
        }
        routineAuto = true
        if (!openFix("auto")) {
            routineAuto = false
            autoFix().finish(false)
            log.add(Ev.FIX, "Auto: routine fix could not start Net Watch Fix (is it installed?)")
            info(ID_AUTO, "Net Watch Fix could not be started. Is the Net Watch Fix app installed?")
        }
    }

    /** The automatic fix, if it is on and can work now. While the outage lasts it is tried again after each pause. */
    private fun autoFixNow() {
        if (!AutoPrefs.auto(this) || !FixMethod.canAutomate(methodNow())) return
        val skip = link.autoFixSkipReason()
        if (skip == null) startRoutineAuto() else if (skip != skipLogged) { skipLogged = skip; log.add(Ev.FIX, "Auto: $skip") }
        if (skip != null) retryLater(RETRY_MS)
    }

    /** A long wait does not keep the phone awake; the retry then also comes when the screen turns on. */
    private fun retryLater(ms: Long) {
        handler.removeCallbacks(retryTask)
        if (ms <= RETRY_AWAKE_MS) later(ms, retryTask) else handler.postDelayed(retryTask, ms)
    }

    private fun screenOn() = getSystemService(PowerManager::class.java).isInteractive

    /** Opens Net Watch Fix; with the screen off, a black screen goes first (see [CoverActivity]). */
    private fun openFix(from: String): Boolean {
        if (screenOn()) return FixApp.launch(this, "$from, screen on")
        if (!FixApp.installed(this)) return false
        waitingForCover = from
        startActivity(Intent(this, CoverActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        later(COVER_WAIT_MS) { coverReady("no black screen") }
        return true
    }

    private fun coverReady(how: String) {
        val from = waitingForCover ?: return
        waitingForCover = null
        if (FixApp.launch(this, "$from, screen off, $how", dark = true)) return
        if (routineAuto) autoFix().finish(false)
        routineAuto = false
        log.add(Ev.FIX, "Routine fix: Net Watch Fix could not be started")
    }

    private fun routineOpened(holdMs: Long, from: String) {
        val auto = routineAuto
        routineAuto = false
        tracker = RoutineTracker(holdMs)
        tracker.begin(SystemClock.elapsedRealtime(), auto, logic.lost)
        log.add(Ev.FIX, "Routine fix: Net Watch Fix opened ($from)")
        handler.removeCallbacks(routineTimeout)
        later(tracker.windowMs(), routineTimeout)
    }

    private fun routineDone(o: RoutineOutcome) {
        fixRunning = false
        handler.removeCallbacks(routineTimeout)
        log.add(Ev.FIX, o.text(), o.ms)
        // A successful Go also clears the automatic failure count.
        if (o.counted) autoFix().finish(o.backIn) else if (o.backIn) autoFix().finish(true)
        info(ID_AUTO, o.text())
        if (!o.backIn && logic.lost) retryLater(autoFix().waitMs(System.currentTimeMillis()))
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
            deferral.reset()
            scheduleRelease(RELEASE_POLL_MS)
            return
        }
        val judged = deferral.judge(connected, logic.graceMs, now)
        if (!connected && !logic.lost) {
            if (judged == null) {
                scheduleRelease(LOSS_DEFER_MS / 3)
                return
            }
            if (userRadioOff() || switchedOffDuring(now)) {
                note = dataOffNote()
                scheduleRelease(RELEASE_POLL_MS)
                return
            }
        }
        note = null
        val a = logic.onState(connected, judged ?: now)
        if (!wasLost && logic.lost) {
            outages.began(if (link.connected()) TestJudge.LOST_TEXT else if (link.defaultIsVpn) "VPN is up but the link underneath is lost" else "$lastKind lost")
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
            Action.SCHEDULE_ALERT -> later(logic.graceMs, graceTask)
            Action.CANCEL_ALERT -> handler.removeCallbacks(graceTask)
            Action.SHOW_LOST -> {
                outages.qualified(logic.lostSinceMs); AutoPrefs.setOpenOutage(this, logic.lostSinceMs); showLost()
                skipLogged = null
                autoFixNow()
            }
            Action.SHOW_RESTORED -> { handler.removeCallbacks(graceTask); handler.removeCallbacks(retryTask); AutoPrefs.setOpenOutage(this, null); showRestored() }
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
            fixRunning = false
            try { unregisterReceiver(airplaneReceiver) } catch (e: IllegalArgumentException) { Log.w("NetWatch", "receiver was not registered") }
            try { unregisterReceiver(screenReceiver) } catch (e: IllegalArgumentException) { Log.w("NetWatch", "screen receiver was not registered") }
            testRound++
            testStatus = null
            handler.removeCallbacksAndMessages(null)
            log.add(Ev.WATCH, "stopped")
            try { unregisterReceiver(wifiReceiver) } catch (e: IllegalArgumentException) { Log.w("NetWatch", "wifi receiver was not registered") }
            wakeLock?.let { if (it.isHeld) it.release() }
            contentResolver.unregisterContentObserver(radioObserver)
            for (cb in listOf(callback, underlyingCallback, cellularCallback)) {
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
        const val ID_STOPPED = 4
        const val LOSS_DEFER_MS = 1500L
        const val RELEASE_POLL_MS = 5000L
        const val TEST_SETTLE_MS = 2000L
        /** The last connection test: whether it worked, and when. Null before the first one. */
        @Volatile var testStatus: Pair<Boolean, Long>? = null
            private set
        @Volatile var running = false
        /** Time the current outage began, or null when connected. */
        @Volatile var state: Long? = null
        /** Why a loss is being ignored right now ("Airplane mode", "Fix in progress"), or null. */
        @Volatile var note: String? = null
        /** From the moment Net Watch Fix is opened until its outcome is known. */
        @Volatile var fixRunning = false
            private set
        @Volatile private var instance: WatchService? = null
        /** The pause before a retry that is short enough to keep the phone awake for. */
        const val RETRY_AWAKE_MS = 2 * 60_000L
        const val RETRY_MS = 60_000L
        const val COVER_WAIT_MS = 3000L
        const val TEST_WAIT_MS = 30_000L

        /** The black screen of [CoverActivity] is showing. */
        fun coverIsUp() { instance?.coverReady("black screen") }

        /** Runs the fix in 30 seconds, whatever the connection is. False when Net Watch is not watching. */
        fun testScreenOff(): Boolean {
            val s = instance ?: return false
            s.handler.removeCallbacks(s.testFix)
            s.later(TEST_WAIT_MS, s.testFix)
            s.log.add(Ev.FIX, "Test: the fix runs in 30 seconds")
            return true
        }

        /** Applies a changed wait without restarting the service (which would log a stop and a start). */
        fun refreshGrace(c: Context) { instance?.let { it.logic.graceMs = Prefs.graceSec(c) * 1000L } }

        /** Applies a changed time between tests; a loss being watched stays a loss. */
        fun refreshTestEvery(c: Context) {
            val ms = Prefs.testEverySec(c) * 1000L
            instance?.let { s -> s.handler.post { s.judge.everyMs = ms; s.scheduleTest(s.judge.nextDelayMs()) } }
        }

        /** Applies the connection test switch or a changed address. */
        fun refreshTest() { instance?.let { s -> s.handler.post { s.loadTest() } } }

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
