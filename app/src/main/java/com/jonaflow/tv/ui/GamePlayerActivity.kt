package com.jonaflow.tv.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jonaflow.tv.R
import com.jonaflow.tv.emu.ControllerConfig
import com.jonaflow.tv.emu.EmuButton
import com.jonaflow.tv.emu.NativeLibretro
import com.jonaflow.tv.emu.RomEntry
import com.jonaflow.tv.emu.RomRepository
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport

class GamePlayerActivity : AppCompatActivity(), SurfaceHolder.Callback {

    companion object {
        const val EXTRA_ROM_ID = "rom_id"
        const val EXTRA_TITLE = "rom_title"
        const val EXTRA_CONSOLE = "rom_console"
        const val EXTRA_ROM_NAME = "rom_name"
        const val EXTRA_IS_ASSET = "rom_is_asset"
        const val EXTRA_EXT_PATH = "rom_ext_path"
    }

    private lateinit var surfaceView: SurfaceView
    private lateinit var pauseOverlay: View
    private lateinit var tvPauseTitle: TextView
    private lateinit var btnResume: Button

    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private var emuThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    private var keyMap: Map<EmuButton, Int> = emptyMap()

    // Player 1 & Player 2 controller tracking by deviceId
    private var p1DeviceId: Int? = null
    private var p2DeviceId: Int? = null
    @Volatile private var p1KeyMask = 0
    @Volatile private var p1StickMask = 0
    @Volatile private var p2KeyMask = 0
    @Volatile private var p2StickMask = 0

    private var stateFile: File? = null
    private var tempRomFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game_player)

        surfaceView = findViewById(R.id.emuSurfaceView)
        pauseOverlay = findViewById(R.id.pauseOverlay)
        tvPauseTitle = findViewById(R.id.tvPauseTitle)
        btnResume = findViewById(R.id.btnResumeGame)
        val btnSave: Button = findViewById(R.id.btnSaveState)
        val btnLoad: Button = findViewById(R.id.btnLoadState)
        val btnReset: Button = findViewById(R.id.btnResetGame)
        val btnExit: Button = findViewById(R.id.btnExitGame)

        FocusAnimHelper.attachFocusScale(btnResume, btnSave, btnLoad, btnReset, btnExit)
        keyMap = ControllerConfig.loadAllMappings(this)

        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Juego"
        val console = intent.getStringExtra(EXTRA_CONSOLE) ?: "NES"
        val romName = intent.getStringExtra(EXTRA_ROM_NAME) ?: ""
        val isAsset = intent.getBooleanExtra(EXTRA_IS_ASSET, true)
        val extPath = intent.getStringExtra(EXTRA_EXT_PATH)
        val romId = intent.getStringExtra(EXTRA_ROM_ID) ?: romName

        tvPauseTitle.text = "$title ($console)"

        val saveDir = File(filesDir, "saves").apply { mkdirs() }
        val safeId = romId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        stateFile = File(saveDir, "$safeId.state")

        val entry = RomEntry(
            id = romId,
            title = title,
            console = console,
            romFileName = romName,
            isAsset = isAsset,
            externalRomPath = extPath,
            assetImgName = null,
            externalImgPath = null
        )

        val coreLib = when (console) {
            "SNES" -> "libsnes9x2010.so"
            "GBA" -> "libgpsp.so"
            else -> "libquicknes.so"
        }

        // For GBA (gpSP need_fullpath=true) stream to a real file on disk and pass null bytes
        // to avoid holding 16 MB in the 96 MB Java heap.
        val ok = if (console == "GBA") {
            val romFile = RomRepository.prepareRomFile(this, entry)
            if (romFile == null) {
                Toast.makeText(this, "Error preparando ROM GBA", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            tempRomFile = romFile
            NativeLibretro.nativeLoadCoreAndGame(coreLib, romFile.absolutePath, null, saveDir.absolutePath)
        } else {
            val loadedRom = RomRepository.readRomBytes(this, entry)
            if (loadedRom == null) {
                Toast.makeText(this, "Error leyendo la ROM", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            NativeLibretro.nativeLoadCoreAndGame(coreLib, loadedRom.first, loadedRom.second, saveDir.absolutePath)
        }

        if (!ok) {
            Toast.makeText(this, "Error iniciando núcleo $coreLib", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        initAudioTrack(NativeLibretro.nativeGetSampleRate().toInt().coerceIn(8000, 48000))
        surfaceView.holder.addCallback(this)

        btnResume.setOnClickListener { setPaused(false) }
        btnSave.setOnClickListener {
            val path = stateFile?.absolutePath ?: return@setOnClickListener
            val saved = NativeLibretro.nativeSaveState(path)
            Toast.makeText(this, if (saved) "Save State guardado" else "Error al guardar", Toast.LENGTH_SHORT).show()
            setPaused(false)
        }
        btnLoad.setOnClickListener {
            val path = stateFile?.absolutePath ?: return@setOnClickListener
            val loaded = NativeLibretro.nativeLoadState(path)
            Toast.makeText(this, if (loaded) "Save State cargado" else "No hay estado guardado", Toast.LENGTH_SHORT).show()
            setPaused(false)
        }
        btnReset.setOnClickListener {
            NativeLibretro.nativeReset()
            setPaused(false)
        }
        btnExit.setOnClickListener {
            finish()
        }

        startEmulationLoop()
    }

    private fun initAudioTrack(sampleRate: Int) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        audioTrack = builder.build().apply { play() }
    }

    private fun startEmulationLoop() {
        if (running.get()) return
        running.set(true)
        val fps = NativeLibretro.nativeGetFps().coerceIn(30.0, 65.0)
        val frameNanos = (1_000_000_000.0 / fps).toLong()

        emuThread = Thread({
            var nextFrame = System.nanoTime()
            while (running.get()) {
                if (paused.get()) {
                    LockSupport.parkNanos(25_000_000L)
                    nextFrame = System.nanoTime()
                    continue
                }

                pushInputMasks()
                val samples = NativeLibretro.nativeStepFrame()
                if (samples != null && samples.isNotEmpty()) {
                    audioTrack?.write(samples, 0, samples.size, AudioTrack.WRITE_NON_BLOCKING)
                }

                nextFrame += frameNanos
                val sleepNs = nextFrame - System.nanoTime()
                if (sleepNs > 200_000L) {
                    LockSupport.parkNanos(sleepNs)
                } else if (sleepNs < -frameNanos * 3) {
                    nextFrame = System.nanoTime()
                }
            }
        }, "JonaFlow-EmuLoop").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun pushInputMasks() {
        NativeLibretro.nativeSetInputMasks(p1KeyMask or p1StickMask, p2KeyMask or p2StickMask)
    }

    private fun resolvePlayerPort(deviceId: Int, source: Int): Int {
        val isGamepad = (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (!isGamepad) return 0

        if (p1DeviceId == null) {
            p1DeviceId = deviceId
            return 0
        }
        if (p1DeviceId == deviceId) return 0

        if (p2DeviceId == null) {
            p2DeviceId = deviceId
            runOnUiThread {
                Toast.makeText(this, "Mando 2 (J2) detectado", Toast.LENGTH_SHORT).show()
            }
            return 1
        }
        if (p2DeviceId == deviceId) return 1
        return 0
    }

    private fun setPaused(pause: Boolean) {
        paused.set(pause)
        pauseOverlay.visibility = if (pause) View.VISIBLE else View.GONE
        if (pause) {
            btnResume.requestFocus()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val isUp = event.action == KeyEvent.ACTION_UP

        val pauseKey = keyMap[EmuButton.PAUSE_MENU]
        if (isDown && event.repeatCount == 0 && (code == pauseKey || code == KeyEvent.KEYCODE_BACK)) {
            setPaused(!paused.get())
            return true
        }

        if (paused.get()) {
            return super.dispatchKeyEvent(event)
        }

        val port = resolvePlayerPort(event.deviceId, event.source)
        var mask = if (port == 0) p1KeyMask else p2KeyMask
        var matched = false

        for ((btn, mappedCode) in keyMap) {
            val bit = btn.retroBit ?: continue
            if (code == mappedCode) {
                matched = true
                if (isDown) mask = mask or (1 shl bit)
                else if (isUp) mask = mask and (1 shl bit).inv()
            }
        }

        if (matched) {
            if (port == 0) p1KeyMask = mask else p2KeyMask = mask
            pushInputMasks()

            val startBit = EmuButton.START.retroBit!!
            val selectBit = EmuButton.SELECT.retroBit!!
            if (isDown && ((mask and (1 shl startBit)) != 0) && ((mask and (1 shl selectBit)) != 0)) {
                p1KeyMask = 0
                p2KeyMask = 0
                pushInputMasks()
                setPaused(true)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (paused.get()) return super.onGenericMotionEvent(event)
        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val port = resolvePlayerPort(event.deviceId, event.source)
            val x = event.getAxisValue(MotionEvent.AXIS_X)
            val y = event.getAxisValue(MotionEvent.AXIS_Y)
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)

            var mask = 0
            if (x < -0.4f || hatX < -0.5f) mask = mask or (1 shl EmuButton.LEFT.retroBit!!)
            if (x > 0.4f || hatX > 0.5f) mask = mask or (1 shl EmuButton.RIGHT.retroBit!!)
            if (y < -0.4f || hatY < -0.5f) mask = mask or (1 shl EmuButton.UP.retroBit!!)
            if (y > 0.4f || hatY > 0.5f) mask = mask or (1 shl EmuButton.DOWN.retroBit!!)

            if (port == 0) p1StickMask = mask else p2StickMask = mask
            pushInputMasks()
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        NativeLibretro.nativeSetSurface(holder.surface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        NativeLibretro.nativeSetSurface(holder.surface)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        NativeLibretro.nativeSetSurface(null)
    }

    override fun onPause() {
        setPaused(true)
        super.onPause()
    }

    override fun onDestroy() {
        running.set(false)
        emuThread?.interrupt()
        try {
            emuThread?.join(500L)
        } catch (_: InterruptedException) {
        }
        emuThread = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null

        NativeLibretro.nativeSetSurface(null)
        NativeLibretro.nativeUnload()
        tempRomFile?.delete()
        tempRomFile = null
        super.onDestroy()
    }
}
