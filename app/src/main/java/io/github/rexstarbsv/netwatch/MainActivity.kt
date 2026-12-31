package io.github.rexstarbsv.netwatch

import android.Manifest
import android.app.Activity
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.text.DateFormat
import java.util.Date

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var notif: TextView
    private lateinit var vpnText: TextView
    private lateinit var testText: TextView
    private lateinit var testButton: Button
    private lateinit var testEvery: Spinner
    private var autoSwitch: Switch? = null
    private var companionText: TextView? = null
    private var overlayText: TextView? = null
    private var methodSetting = FixMethod.DEFAULT
    private val samsung = FixMethod.isSamsung(Build.MANUFACTURER)
    private val logFirst = LogFirst()
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 1000) }
    }

    private val AUTO_TEXT = "Fix it automatically: after the wait, open Net Watch Fix so your Samsung routine turns airplane mode on " +
        "for a few seconds. While the connection stays lost it tries again, with a pause that grows to 15 minutes; skipped during a call. " +
        "With the screen off, the screen turns on black for it. " +
        "Needs 'appear on top' to work in the background."

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        logFirst.stay = b?.getBoolean("stay") ?: false
        Channels.ensure(this)
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }

        root.addView(TextView(this).apply {
            text = "Net Watch"; textSize = 30f; setTypeface(typeface, Typeface.BOLD)
        })
        status = TextView(this).apply { textSize = 22f }
        root.addView(status, lp(pad / 2))

        root.addView(Switch(this).apply {
            text = "Watch the connection"
            isChecked = Prefs.watching(this@MainActivity)
            setOnCheckedChangeListener { _, on ->
                Prefs.setWatching(this@MainActivity, on)
                if (on) WatchService.start(this@MainActivity) else WatchService.stop(this@MainActivity)
                handler.postDelayed({ refresh() }, 300)
            }
        }, lp(pad))

        root.addView(TextView(this).apply { text = "Wait this long before telling me" }, lp(pad))
        val options = intArrayOf(0, 5, 10, 30)
        val spin = Spinner(this)
        spin.adapter = themedAdapter(options.map { if (it == 0) "No wait" else "$it seconds" })
        spin.setSelection(options.indexOf(Prefs.graceSec(this)).coerceAtLeast(0))
        val hint = TextView(this).apply {
            text = "With no wait, short drops will raise alerts."
            visibility = if (Prefs.graceSec(this@MainActivity) == 0) View.VISIBLE else View.GONE
        }
        spin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                hint.visibility = if (options[pos] == 0) View.VISIBLE else View.GONE
                if (options[pos] != Prefs.graceSec(this@MainActivity)) {
                    Prefs.setGraceSec(this@MainActivity, options[pos])
                    WatchService.refreshGrace(this@MainActivity)
                }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        root.addView(spin)
        root.addView(hint)

        root.addView(Switch(this).apply {
            text = "Start when the phone starts"
            isChecked = Prefs.onBoot(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setOnBoot(this@MainActivity, on) }
        }, lp(pad))

        root.addView(Switch(this).apply {
            text = "Always open with the log"
            isChecked = Prefs.logFirst(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setLogFirst(this@MainActivity, on) }
        }, lp(pad))

        root.addView(Switch(this).apply {
            text = "Test the connection for real: open a connection to a test address and close it again. " +
                "Finds a VPN that looks connected but lets nothing through. This is the only thing in Net Watch that uses the network."
            isChecked = Prefs.test(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setTest(this@MainActivity, on); WatchService.refreshTest(); refresh() }
        }, lp(pad))
        val every = TestJudge.CHOICES_SEC
        testEvery = Spinner(this)
        testEvery.adapter = themedAdapter(every.map { TestJudge.everyText(it) })
        testEvery.setSelection(every.indexOf(Prefs.testEverySec(this)).let { if (it < 0) every.indexOf(TestJudge.DEFAULT_SEC) else it })
        testEvery.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (every[pos] != Prefs.testEverySec(this@MainActivity)) {
                    Prefs.setTestEverySec(this@MainActivity, every[pos])
                    WatchService.refreshTestEvery(this@MainActivity)
                }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        root.addView(testEvery, lp(pad / 4))
        testText = TextView(this)
        root.addView(testText, lp(pad / 4))
        testButton = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Change the test address"
            setOnClickListener { askTestAddress() }
        }
        root.addView(testButton)

        if (samsung) addSamsungSection(root, pad)
        else root.addView(TextView(this).apply {
            text = "On this phone the Network settings button opens the system panel when the connection is lost."
        }, lp(pad))

        vpnText = TextView(this)
        root.addView(vpnText, lp(pad))
        notif = TextView(this)
        root.addView(notif, lp(pad))
        root.addView(Button(this).apply {
            text = "Notification settings"
            setOnClickListener {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }, lp(pad / 2))
        root.addView(Button(this).apply {
            text = "Connection log"
            setOnClickListener { startActivity(android.content.Intent(this@MainActivity, LogActivity::class.java)) }
        }, lp(pad / 2))
        root.addView(Button(this).apply {
            text = "Network settings"
            setOnClickListener { WatchService.openSettings(this@MainActivity) }
        }, lp(pad / 2))

        root.addView(TextView(this).apply {
            text = "Android does not let an app switch airplane mode or mobile data itself. On Samsung phones, a routine does it " +
                "for Net Watch: see the Samsung routine setup guide. On other phones, the Network settings button opens the system panel."
        }, lp(pad))
        root.addView(Ui.versionView(this), lp(pad))

        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        Ui.fitSystemBars(scroll, root, pad)
    }

    /** The routine method and its settings; shown on Samsung phones only. */
    private fun addSamsungSection(root: LinearLayout, pad: Int) {
        root.addView(TextView(this).apply { text = "Fix method" }, lp(pad))
        val methods = listOf(FixMethod.DEFAULT, FixMethod.PANEL)
        val mSpin = Spinner(this)
        mSpin.adapter = themedAdapter(listOf("Automatic: Samsung routine if Net Watch Fix is installed, else Network settings",
            "Network settings panel only"))
        methodSetting = AutoPrefs.method(this)
        mSpin.setSelection(methods.indexOf(methodSetting).coerceAtLeast(0))
        mSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                methodSetting = methods[pos]; AutoPrefs.setMethod(this@MainActivity, methods[pos])
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        root.addView(mSpin)
        root.addView(Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Samsung routine setup guide"
            setOnClickListener { startActivity(android.content.Intent(this@MainActivity, GuideActivity::class.java)) }
        }, lp(pad / 4))
        companionText = TextView(this); root.addView(companionText, lp(pad / 2))
        overlayText = TextView(this); root.addView(overlayText, lp(pad / 2))
        root.addView(Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Allow Net Watch to appear on top (optional)"
            setOnClickListener {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:$packageName")))
            }
        }, lp(pad / 4))
        root.addView(TextView(this).apply { text = "Net Watch Fix stays open for" }, lp(pad / 2))
        val holds = intArrayOf(2, 3, 4, 5, 6, 8, 10)
        val hSpin = Spinner(this)
        hSpin.adapter = themedAdapter(holds.map { "$it seconds" })
        hSpin.setSelection(holds.indexOf(AutoPrefs.holdSec(this)).let { if (it < 0) 1 else it })
        hSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { AutoPrefs.setHoldSec(this@MainActivity, holds[pos]) }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        root.addView(hSpin)
        autoSwitch = Switch(this).apply {
            text = AUTO_TEXT
            isChecked = AutoPrefs.auto(this@MainActivity)
            setOnCheckedChangeListener { _, on -> AutoPrefs.setAuto(this@MainActivity, on) }
        }
        root.addView(autoSwitch, lp(pad))
        root.addView(Button(this).apply {
            text = "Test with the screen off"
            setOnClickListener {
                Toast.makeText(this@MainActivity, when {
                    !FixApp.installed(this@MainActivity) -> "Install the Net Watch Fix app first."
                    !WatchService.testScreenOff() -> "Switch on \"Watch the connection\" first."
                    else -> "Turn the screen off now. The fix runs in 30 seconds; the result is in the connection log."
                }, Toast.LENGTH_LONG).show()
            }
        }, lp(pad / 2))
    }

    private fun askTestAddress() {
        val field = EditText(this).apply {
            setText(Prefs.testAddress(this@MainActivity))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        val save = { v: String -> Prefs.setTestAddress(this, v); WatchService.refreshTest(); refresh() }
        val d = android.app.AlertDialog.Builder(this).setTitle("Test address")
            .setMessage("A number or a name, such as 9.9.9.9 or example.org:443. Without a port, 443 is used. Separate up to ${TestAddress.MAX} with commas; " +
                "the next one is tried only when the one before fails or does not answer within a second. Whoever runs an address sees a connection from you, or from your VPN.")
            .setView(FrameLayout(this).apply { val m = (20 * resources.displayMetrics.density).toInt(); setPadding(m, 0, m, 0); addView(field) })
            .setPositiveButton("Save", null)
            .setNeutralButton("Use the default") { _, _ -> save(TestAddress.DEFAULT) }
            .setNegativeButton("Cancel", null)
            .create()
        d.setOnShowListener {
            d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val v = field.text.toString().trim()
                if (TestAddress.parse(v) == null) field.error = "This address is not understood" else { save(v); d.dismiss() }
            }
        }
        d.show()
    }

    private fun testLine(): String {
        val s = WatchService.testStatus
        val at = s?.let { DateFormat.getTimeInstance().format(Date(it.second)) }
        return "Test address: " + Prefs.testAddress(this) + "\n" + when {
            !WatchService.running -> "Net Watch is not watching, so nothing is tested."
            s == null -> "Not tested yet."
            s.first -> "Last test worked at $at."
            !Prefs.testProven(this) -> "No answer at $at. This address has never answered, so it does not count as a loss. Check the address."
            else -> "Last test failed at $at."
        }
    }

    private fun themedAdapter(labels: List<String>): ArrayAdapter<String> {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.textColorPrimary, tv, true)
        val color = if (tv.resourceId != 0) resources.getColorStateList(tv.resourceId, theme).defaultColor else tv.data
        return object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, labels) {
            init { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            override fun getView(pos: Int, v: View?, parent: ViewGroup) =
                (super.getView(pos, v, parent) as TextView).also { it.setTextColor(color) }
            override fun getDropDownView(pos: Int, v: View?, parent: ViewGroup) =
                (super.getDropDownView(pos, v, parent) as TextView).also { it.setTextColor(color) }
        }
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = top }

    private fun refresh() {
        val since = WatchService.state
        if (samsung) {
            val installed = FixApp.installed(this)
            val canAuto = FixMethod.canAutomate(FixMethod.resolve(methodSetting, true, installed))
            companionText?.text = if (installed) "Net Watch Fix app: installed."
                else "Net Watch Fix app: not installed. For the Samsung routine method, install the Net Watch Fix APK the same way as this one. Until then Go opens the Network settings panel."
            overlayText?.text = if (android.provider.Settings.canDrawOverlays(this)) "Appear on top: allowed. The automatic fix can start Net Watch Fix from the background."
                else "Appear on top: not allowed. The automatic fix will only tell you to tap Go."
            // The saved choice is kept; the switch just cannot be used (and nothing runs) until the routine method can work.
            autoSwitch?.isEnabled = canAuto
            autoSwitch?.text = AUTO_TEXT + if (canAuto) "" else " (needs the Samsung routine method and Net Watch Fix installed)"
        }
        val testing = Prefs.test(this)
        testText.visibility = if (testing) View.VISIBLE else View.GONE
        testButton.visibility = testText.visibility
        testEvery.visibility = testText.visibility
        if (testing) testText.text = testLine()
        val cmgr = getSystemService(android.net.ConnectivityManager::class.java)
        val vpn = cmgr.getNetworkCapabilities(cmgr.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true
        vpnText.text = if (vpn) "VPN: active. Net Watch also checks the connection underneath it, so a stuck cell link is noticed even if the VPN still looks up."
            else "VPN: none"
        val nm = getSystemService(android.app.NotificationManager::class.java)
        val imp = nm.getNotificationChannel(Channels.ALERT)?.importance
        notif.text = (if (nm.areNotificationsEnabled()) "Notifications: on" else "Notifications: OFF, you will not be told") +
            ". Alert channel: " + when (imp) {
                null -> "not created yet"
                android.app.NotificationManager.IMPORTANCE_NONE -> "OFF"
                android.app.NotificationManager.IMPORTANCE_HIGH, android.app.NotificationManager.IMPORTANCE_MAX -> "pops up"
                else -> "quiet (it will not pop up)"
            } + "."
        status.text = when {
            !WatchService.running -> "Not watching"
            since == null -> WatchService.note ?: "Connected"
            else -> "Connection lost since " + DateFormat.getTimeInstance().format(Date(since))
        }
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.watching(this)) WatchService.start(this)
        handler.post(tick)
        if (logFirst.resumed()) startActivity(android.content.Intent(this, LogActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
    override fun onStart() { super.onStart(); logFirst.started(Prefs.logFirst(this)) }
    override fun onNewIntent(i: android.content.Intent) { super.onNewIntent(i); logFirst.reopened(Prefs.logFirst(this)) }
    override fun onStop() {
        super.onStop()
        logFirst.stopped(isChangingConfigurations, getSystemService(android.os.PowerManager::class.java).isInteractive)
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putBoolean("stay", logFirst.stay) }
    override fun startActivity(i: android.content.Intent, o: Bundle?) { logFirst.leavingForOwnPage(); super.startActivity(i, o) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }
}
