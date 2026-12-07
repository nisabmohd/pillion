package app.pillion.btlog

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One screen: pick a folder, pick a bike (or none), Start, ride, Stop and save, Share.
 * Plain Android views: no libraries, tiny APK.
 */
@SuppressLint("MissingPermission", "UseSwitchCompatOrMaterialCode")
class MainActivity : Activity() {

    private val prefs by lazy { Prefs(this) }
    private val main = Handler(Looper.getMainLooper())
    private val refreshQueued = AtomicBoolean(false)

    private lateinit var setup: LinearLayout
    private lateinit var controls: ScrollView
    private lateinit var folderText: TextView
    private lateinit var folderButton: Button
    private lateinit var bikeText: TextView
    private lateinit var findButton: Button
    private lateinit var bikeList: LinearLayout
    private lateinit var logcatSwitch: Switch
    private lateinit var logcatHint: TextView
    private lateinit var onlySwitch: Switch
    private lateinit var appsText: TextView
    private lateinit var appsButton: Button
    private lateinit var logcatCommand: TextView
    private lateinit var startButton: Button
    private lateinit var statusText: TextView
    private lateinit var shareButton: Button
    private lateinit var noteRow: LinearLayout
    private lateinit var noteInput: EditText
    private lateinit var logScroll: ScrollView
    private lateinit var logText: TextView

    private val found = LinkedHashMap<String, Pair<String?, Int>>()
    private var scanning = false

    private val onLog: () -> Unit = {
        if (refreshQueued.compareAndSet(false, true)) {
            main.postDelayed({ refreshQueued.set(false); refresh() }, REFRESH_MS)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            if (Recorder.recording) main.postDelayed(this, 1_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        askPermissions()
    }

    override fun onStart() {
        super.onStart()
        Recorder.addListener(onLog)
        main.post(tick)
    }

    override fun onStop() {
        Recorder.removeListener(onLog)
        main.removeCallbacks(tick)
        stopFind()
        super.onStop()
    }

    // ---------------------------------------------------------------- UI

    private fun Int.dp() = (this * resources.displayMetrics.density).toInt()

    private fun text(size: Float, colorRes: Int = R.color.white, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(getColor(colorRes))
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun label(res: Int) = text(13f, R.color.muted, bold = true).apply {
        setText(res)
        setPadding(0, 16.dp(), 0, 4.dp())
    }

    private fun button(res: Int, onClick: () -> Unit) = Button(this).apply {
        setText(res)
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun buildUi(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 8.dp(), 16.dp(), 8.dp())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 8.dp(), 16.dp(), 0)
            addView(text(24f, bold = true).apply { setText(R.string.app_name) })
            addView(text(14f, R.color.muted).apply { setText(R.string.intro) })
        }

        // Everything you set once. Hidden while recording so the note box and log have room.
        setup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(setup)
        setup.addView(label(R.string.folder_label))
        folderText = text(16f)
        folderButton = button(R.string.choose_folder) { chooseFolder() }
        setup.addView(row(folderText, folderButton))
        setup.addView(text(13f, R.color.muted).apply { setText(R.string.folder_tip) })

        setup.addView(label(R.string.bike_label))
        bikeText = text(16f)
        findButton = button(R.string.find_bikes) { if (scanning) stopFind() else find() }
        setup.addView(row(bikeText, findButton))
        bikeList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setup.addView(bikeList)
        setup.addView(text(13f, R.color.muted).apply { setText(R.string.bike_tip) })

        setup.addView(label(R.string.logcat_label))
        logcatSwitch = Switch(this).apply {
            setText(R.string.record_logcat)
            textSize = 16f
            setTextColor(getColor(R.color.white))
            setOnCheckedChangeListener { _, on -> prefs.logcat = on }
        }
        setup.addView(logcatSwitch)
        onlySwitch = Switch(this).apply {
            setText(R.string.only_bluetooth)
            textSize = 16f
            setTextColor(getColor(R.color.white))
            setOnCheckedChangeListener { _, on -> prefs.onlyBluetooth = on; refresh() }
        }
        setup.addView(onlySwitch)
        appsText = text(14f)
        appsButton = button(R.string.pick_apps) { pickApps() }
        setup.addView(row(appsText, appsButton))
        logcatHint = text(13f, R.color.muted)
        setup.addView(logcatHint)
        logcatCommand = text(12f).apply {
            setText(R.string.logcat_command)
            typeface = Typeface.MONOSPACE
            setBackgroundColor(getColor(R.color.surface))
            setPadding(8.dp(), 8.dp(), 8.dp(), 8.dp())
            setTextIsSelectable(true)
            setOnClickListener {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("adb", getString(R.string.logcat_command)))
            }
        }
        setup.addView(logcatCommand)

        startButton = button(R.string.start) { if (Recorder.recording) RecordService.stop(this) else start() }.apply {
            textSize = 18f
        }
        // Pinned to the bottom: always visible, no scrolling to find Start.
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 8.dp(), 16.dp(), 8.dp())
        }
        statusText = text(14f)
        shareButton = button(R.string.share) { share() }
        bottom.addView(row(statusText, shareButton))

        noteInput = EditText(this).apply {
            setHint(R.string.note_hint)
            setTextColor(getColor(R.color.white))
            setHintTextColor(getColor(R.color.muted))
            isSingleLine = true
        }
        noteRow = row(noteInput, button(R.string.add_note) { addNote() })
        bottom.addView(noteRow)
        bottom.addView(startButton, LinearLayout.LayoutParams(-1, 64.dp()))

        logText = text(11f).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        logScroll = ScrollView(this).apply {
            setBackgroundColor(getColor(R.color.surface))
            setPadding(8.dp(), 8.dp(), 8.dp(), 8.dp())
            addView(logText)
        }

        // Middle: setup before recording, the live log while recording. Start stays pinned below.
        controls = ScrollView(this).apply { addView(column) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header)
            addView(controls, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(logScroll, LinearLayout.LayoutParams(-1, 0, 1f).apply {
                setMargins(16.dp(), 8.dp(), 16.dp(), 0)
            })
            addView(bottom)
        }
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime()).let { arrayOf(it.left, it.top, it.right, it.bottom) }
            } else {
                @Suppress("DEPRECATION")
                arrayOf(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            v.setPadding(bars[0], bars[1], bars[2], bars[3])
            insets
        }
        return root
    }

    private fun row(left: View, right: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        addView(right)
    }

    private fun refresh() {
        val recording = Recorder.recording
        folderText.text = prefs.tree?.let(::folderName) ?: getString(R.string.folder_none)
        bikeText.text = prefs.bike?.let { "${prefs.bikeName}\n$it" } ?: getString(R.string.bike_none)

        val allowed = RecordService.logsAllowed(this)
        logcatSwitch.isEnabled = allowed && !recording
        logcatSwitch.isChecked = allowed && prefs.logcat
        val battery = getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        logcatHint.text = getString(if (allowed) R.string.logcat_allowed else R.string.logcat_blocked) + "\n" +
            getString(if (battery) R.string.battery_ok else R.string.battery_blocked)
        logcatCommand.visibility = if (allowed && battery) View.GONE else View.VISIBLE
        val logcatOn = allowed && prefs.logcat
        onlySwitch.isEnabled = logcatOn && !recording
        onlySwitch.isChecked = prefs.onlyBluetooth
        val apps = prefs.apps(this)
        val names = Prefs.launchable(this).filter { it.first in apps }.map { it.second }
        appsText.text = getString(R.string.apps_line, names.joinToString().ifEmpty { getString(R.string.apps_none) })
        val showApps = logcatOn && prefs.onlyBluetooth
        appsText.visibility = if (showApps) View.VISIBLE else View.GONE
        appsButton.visibility = if (showApps) View.VISIBLE else View.GONE

        folderButton.isEnabled = !recording
        findButton.isEnabled = !recording
        findButton.setText(if (scanning) R.string.finding else R.string.find_bikes)
        startButton.setText(if (recording) R.string.stop else R.string.start)
        noteRow.visibility = if (recording) View.VISIBLE else View.GONE
        controls.visibility = if (recording) View.GONE else View.VISIBLE
        logScroll.visibility = if (recording) View.VISIBLE else View.GONE

        val saved = Recorder.lastSaved
        statusText.text = when {
            recording -> getString(
                R.string.recording,
                "%,d".format(Recorder.lines),
                DateUtils.formatElapsedTime((SystemClock.elapsedRealtime() - Recorder.startedAt) / 1000),
            )
            saved != null -> getString(R.string.saved, saved.name, Formatter.formatShortFileSize(this, saved.chars))
            else -> ""
        }
        shareButton.visibility = if (!recording && saved != null) View.VISIBLE else View.GONE

        val atBottom = !logScroll.canScrollVertically(1)
        logText.text = Recorder.screenText()
        if (atBottom) logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
    }

    // ---------------------------------------------------------------- actions

    private fun start() {
        if (prefs.tree == null) return toast(R.string.need_folder)
        if (!hasBluetooth()) {
            askPermissions()
            return toast(R.string.need_bluetooth)
        }
        stopFind()
        RecordService.start(this)
        main.removeCallbacks(tick)
        main.postDelayed(tick, 300)
    }

    private fun addNote() {
        val note = noteInput.text.toString().trim().ifEmpty { "mark" }
        Recorder.log("note", "==== $note ====")
        noteInput.setText("")
    }

    private fun share() {
        val saved = Recorder.lastSaved ?: return
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, saved.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(Intent.createChooser(send, saved.name)) }
    }

    /** Apps whose whole system log is kept (the bike maker's app, Pillion, …). */
    private fun pickApps() {
        val all = Prefs.launchable(this)
        val chosen = prefs.apps(this).toMutableSet()
        val checked = BooleanArray(all.size) { all[it].first in chosen }
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.pick_apps)
            .setMultiChoiceItems(all.map { it.second }.toTypedArray(), checked) { _, i, on ->
                if (on) chosen.add(all[i].first) else chosen.remove(all[i].first)
            }
            .setPositiveButton(R.string.done) { _, _ -> prefs.setApps(chosen); refresh() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseFolder() {
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER)
    }

    @Deprecated("Platform Activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != REQ_FOLDER || resultCode != RESULT_OK || uri == null) return
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        prefs.tree = uri
        refresh()
    }

    private fun folderName(tree: Uri): String =
        runCatching { DocumentsContract.getTreeDocumentId(tree).substringAfter(':') }.getOrNull()
            ?.ifEmpty { "Internal storage" } ?: tree.toString()

    // ---------------------------------------------------------------- find bikes

    private val findCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull()
            main.post {
                found[result.device.address] = name to result.rssi
                showFound()
            }
        }
    }

    private fun find() {
        if (!hasBluetooth()) {
            askPermissions()
            return toast(R.string.need_bluetooth)
        }
        val scanner = getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
            ?: return toast(R.string.need_bluetooth)
        found.clear()
        showFound()
        scanning = true
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(null, settings, findCallback) }
        main.postDelayed(stopFindRunnable, FIND_MS)
        refresh()
    }

    private val stopFindRunnable = Runnable {
        stopFind()
        if (found.isEmpty()) toast(R.string.no_bikes)
    }

    private fun stopFind() {
        main.removeCallbacks(stopFindRunnable)
        if (!scanning) return
        scanning = false
        runCatching { getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner?.stopScan(findCallback) }
        refresh()
    }

    /** Named devices first, strongest signal first. "None" always on top. */
    private fun showFound() {
        bikeList.removeAllViews()
        if (found.isEmpty() && !scanning) return
        bikeList.addView(pickRow(getString(R.string.bike_none)) { pick(null, null) })
        found.entries
            .sortedWith(compareBy<Map.Entry<String, Pair<String?, Int>>>({ it.value.first == null }, { -it.value.second }))
            .take(MAX_FOUND)
            .forEach { (address, v) ->
                val name = v.first ?: getString(R.string.unnamed)
                bikeList.addView(pickRow(getString(R.string.bike_row, name, address, v.second)) { pick(address, name) })
            }
    }

    private fun pickRow(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setOnClickListener { onClick() }
    }

    private fun pick(address: String?, name: String?) {
        prefs.setBike(address, name)
        stopFind()
        found.clear()
        bikeList.removeAllViews()
        refresh()
    }

    // ---------------------------------------------------------------- permissions

    private fun needed(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun hasBluetooth() = needed()
        .filter { it != Manifest.permission.POST_NOTIFICATIONS }
        .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun askPermissions() {
        val missing = needed().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQ_PERMISSIONS)
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQ_FOLDER = 1
        const val REQ_PERMISSIONS = 2
        const val REFRESH_MS = 250L
        const val FIND_MS = 10_000L
        const val MAX_FOUND = 15
    }
}
