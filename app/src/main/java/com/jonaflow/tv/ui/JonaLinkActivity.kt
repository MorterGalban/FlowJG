package com.jonaflow.tv.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jonaflow.tv.R
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

class JonaLinkActivity : AppCompatActivity(), SurfaceHolder.Callback {

    private lateinit var lobbyView: View
    private lateinit var surfaceView: SurfaceView
    private lateinit var tvHud: TextView
    private lateinit var tvDiscoveryStatus: TextView
    private lateinit var btnConnectDiscovered: Button
    private lateinit var etManualIp: EditText

    private val discovering = AtomicBoolean(false)
    private val streaming = AtomicBoolean(false)

    private var discoveredIp: String? = null
    private var discoveredName: String? = null
    private var videoPort = 48000
    private var inputPort = 48001
    private var audioPort = 48002

    private var videoSocket: Socket? = null
    private var audioSocket: DatagramSocket? = null
    private var inputSocket: DatagramSocket? = null
    private var hostAddress: InetAddress? = null

    private var mediaCodec: MediaCodec? = null
    private var audioTrack: AudioTrack? = null
    private var surfaceReady = false

    // Controller state
    @Volatile private var btnMask = 0
    @Volatile private var lx: Short = 0
    @Volatile private var ly: Short = 0
    @Volatile private var rx: Short = 0
    @Volatile private var ry: Short = 0
    @Volatile private var lt: Int = 0
    @Volatile private var rt: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_jonalink)

        lobbyView = findViewById(R.id.connectLobby)
        surfaceView = findViewById(R.id.streamSurfaceView)
        tvHud = findViewById(R.id.tvStreamHud)
        tvDiscoveryStatus = findViewById(R.id.tvDiscoveryStatus)
        btnConnectDiscovered = findViewById(R.id.btnConnectDiscovered)
        etManualIp = findViewById(R.id.etManualIp)
        val btnManual: Button = findViewById(R.id.btnConnectManual)
        val btnBack: Button = findViewById(R.id.btnBackStream)

        FocusAnimHelper.attachFocusScale(btnConnectDiscovered, btnManual, btnBack)
        surfaceView.holder.addCallback(this)

        btnConnectDiscovered.setOnClickListener {
            val ip = discoveredIp ?: return@setOnClickListener
            startStreamSession(ip)
        }

        btnManual.setOnClickListener {
            val ip = etManualIp.text.toString().trim()
            if (ip.isEmpty()) {
                Toast.makeText(this, "Ingresa la IP del PC", Toast.LENGTH_SHORT).show()
            } else {
                startStreamSession(ip)
            }
        }

        btnBack.setOnClickListener { finish() }
        btnManual.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        if (!streaming.get()) {
            startDiscovery()
        }
    }

    override fun onPause() {
        stopDiscovery()
        if (streaming.get()) {
            stopStreamSession()
        }
        super.onPause()
    }

    private fun startDiscovery() {
        if (discovering.getAndSet(true)) return
        Thread({
            var sock: DatagramSocket? = null
            try {
                sock = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 1200
                }
                val probe = "JONALINK_DISCOVER".toByteArray(Charsets.UTF_8)
                val bcastAddr = InetAddress.getByName("255.255.255.255")
                val recvBuf = ByteArray(512)

                while (discovering.get() && !streaming.get()) {
                    try {
                        sock.send(DatagramPacket(probe, probe.size, bcastAddr, 47999))
                        val resp = DatagramPacket(recvBuf, recvBuf.size)
                        sock.receive(resp)
                        val msg = String(resp.data, 0, resp.length, Charsets.UTF_8)
                        if (msg.startsWith("JONALINK_HOST|")) {
                            val parts = msg.split("|")
                            val pcName = parts.getOrNull(1) ?: "PC"
                            val vPort = parts.getOrNull(2)?.toIntOrNull() ?: 48000
                            val iPort = parts.getOrNull(3)?.toIntOrNull() ?: 48001
                            val aPort = parts.getOrNull(4)?.toIntOrNull() ?: 48002
                            val ip = resp.address.hostAddress ?: continue

                            discoveredIp = ip
                            discoveredName = pcName
                            videoPort = vPort
                            inputPort = iPort
                            audioPort = aPort

                            runOnUiThread {
                                tvDiscoveryStatus.text = "PC encontrado: $pcName ($ip)"
                                btnConnectDiscovered.isEnabled = true
                                btnConnectDiscovered.text = "Conectar a $pcName ($ip)"
                                if (!btnConnectDiscovered.hasFocus()) {
                                    btnConnectDiscovered.requestFocus()
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                    Thread.sleep(1200L)
                }
            } catch (_: Exception) {
            } finally {
                try { sock?.close() } catch (_: Exception) {}
            }
        }, "JonaLink-Discovery").start()
    }

    private fun stopDiscovery() {
        discovering.set(false)
    }

    private fun startStreamSession(ip: String) {
        if (streaming.getAndSet(true)) return
        stopDiscovery()

        lobbyView.visibility = View.GONE
        surfaceView.visibility = View.VISIBLE
        tvHud.visibility = View.VISIBLE
        tvHud.text = "Conectando a $ip..."

        Thread({
            try {
                hostAddress = InetAddress.getByName(ip)
                inputSocket = DatagramSocket()

                // Wait briefly for SurfaceHolder if needed
                var waitCount = 0
                while (!surfaceReady && waitCount < 40) {
                    Thread.sleep(25L)
                    waitCount++
                }
                if (!surfaceReady) throw IllegalStateException("Surface no disponible")

                initVideoDecoder()
                initAudioTrack()
                startAudioReceiver()
                startInputHeartbeat()

                val sock = Socket().apply {
                    tcpNoDelay = true
                    receiveBufferSize = 131072
                    soTimeout = 0
                    connect(InetSocketAddress(hostAddress, videoPort), 5000)
                }
                videoSocket = sock

                runOnUiThread {
                    tvHud.text = "JONALINK · $ip · DS4 VIRTUAL"
                    tvHud.postDelayed({ tvHud.visibility = View.GONE }, 3500L)
                }

                val dis = DataInputStream(BufferedInputStream(sock.getInputStream(), 32768))
                val outInfo = MediaCodec.BufferInfo()
                var frameBuffer = ByteArray(131072)

                while (streaming.get()) {
                    val len = dis.readInt()
                    if (len <= 0 || len > 2_000_000) break
                    if (len > frameBuffer.size) {
                        frameBuffer = ByteArray(len)
                    }
                    dis.readFully(frameBuffer, 0, len)
                    feedVideoFrame(frameBuffer, len, outInfo)
                }
            } catch (e: Exception) {
                if (streaming.get()) {
                    runOnUiThread {
                        Toast.makeText(this, "Desconectado: ${e.message ?: "error de red"}", Toast.LENGTH_LONG).show()
                        stopStreamSession()
                    }
                }
            }
        }, "JonaLink-Video").start()
    }

    private fun initVideoDecoder() {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 1280, 720).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            }
        }
        mediaCodec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
            configure(format, surfaceView.holder.surface, null, 0)
            start()
        }
    }

    private fun feedVideoFrame(data: ByteArray, length: Int, outInfo: MediaCodec.BufferInfo) {
        val codec = mediaCodec ?: return
        val inIdx = codec.dequeueInputBuffer(50_000L)
        if (inIdx >= 0) {
            val buf: ByteBuffer? = codec.getInputBuffer(inIdx)
            buf?.clear()
            buf?.put(data, 0, length)
            val nalType = if (length > 4) (data[4].toInt() and 0x1F) else 1
            val flags = when (nalType) {
                7, 8 -> MediaCodec.BUFFER_FLAG_CODEC_CONFIG
                5 -> MediaCodec.BUFFER_FLAG_KEY_FRAME
                else -> 0
            }
            codec.queueInputBuffer(inIdx, 0, length, System.nanoTime() / 1000L, flags)
        }
        var outIdx = codec.dequeueOutputBuffer(outInfo, 0L)
        while (outIdx >= 0) {
            codec.releaseOutputBuffer(outIdx, true)
            outIdx = codec.dequeueOutputBuffer(outInfo, 0L)
        }
    }

    private fun initAudioTrack() {
        val minBuf = AudioTrack.getMinBufferSize(
            48000,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3840)

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(48000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .apply { play() }
    }

    private fun startAudioReceiver() {
        Thread({
            try {
                val sock = DatagramSocket(audioPort).apply {
                    receiveBufferSize = 32768
                    soTimeout = 1000
                }
                audioSocket = sock
                val buf = ByteArray(8192)
                while (streaming.get()) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        if (pkt.length > 4 &&
                            buf[0] == 'J'.code.toByte() &&
                            buf[1] == 'L'.code.toByte() &&
                            buf[2] == 'A'.code.toByte() &&
                            buf[3] == 'U'.code.toByte()
                        ) {
                            audioTrack?.write(buf, 4, pkt.length - 4, AudioTrack.WRITE_NON_BLOCKING)
                        }
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            }
        }, "JonaLink-Audio").start()
    }

    private fun startInputHeartbeat() {
        Thread({
            while (streaming.get()) {
                sendControllerPacket()
                try {
                    Thread.sleep(16L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }, "JonaLink-Input").start()
    }

    private fun sendControllerPacket() {
        val addr = hostAddress ?: return
        val sock = inputSocket ?: return
        val buf = ByteBuffer.allocate(16).apply {
            putInt(0x4A4C494E) // "JLIN"
            putShort(btnMask.toShort())
            putShort(lx)
            putShort(ly)
            putShort(rx)
            putShort(ry)
            put(lt.toByte())
            put(rt.toByte())
        }.array()
        try {
            sock.send(DatagramPacket(buf, buf.size, addr, inputPort))
        } catch (_: Exception) {
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!streaming.get()) return super.dispatchKeyEvent(event)

        val down = event.action == KeyEvent.ACTION_DOWN
        val up = event.action == KeyEvent.ACTION_UP
        if (!down && !up) return super.dispatchKeyEvent(event)

        val bit = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> 0
            KeyEvent.KEYCODE_BUTTON_B -> 1
            KeyEvent.KEYCODE_BUTTON_X -> 2
            KeyEvent.KEYCODE_BUTTON_Y -> 3
            KeyEvent.KEYCODE_BUTTON_L1 -> 4
            KeyEvent.KEYCODE_BUTTON_R1 -> 5
            KeyEvent.KEYCODE_BUTTON_SELECT -> 6
            KeyEvent.KEYCODE_BUTTON_START -> 7
            KeyEvent.KEYCODE_BUTTON_THUMBL -> 8
            KeyEvent.KEYCODE_BUTTON_THUMBR -> 9
            KeyEvent.KEYCODE_BUTTON_MODE -> 10
            KeyEvent.KEYCODE_DPAD_UP -> 11
            KeyEvent.KEYCODE_DPAD_DOWN -> 12
            KeyEvent.KEYCODE_DPAD_LEFT -> 13
            KeyEvent.KEYCODE_DPAD_RIGHT -> 14
            KeyEvent.KEYCODE_BACK -> {
                if (down) stopStreamSession()
                return true
            }
            else -> -1
        }

        if (bit >= 0) {
            btnMask = if (down) btnMask or (1 shl bit) else btnMask and (1 shl bit).inv()
            // PS button or L1+R1+Start disconnects cleanly
            val disconnectCombo = (btnMask and (1 shl 10)) != 0 ||
                ((btnMask and (1 shl 4)) != 0 && (btnMask and (1 shl 5)) != 0 && (btnMask and (1 shl 7)) != 0)
            if (disconnectCombo) {
                stopStreamSession()
                return true
            }
            Thread { sendControllerPacket() }.start()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!streaming.get()) return super.onGenericMotionEvent(event)
        if ((event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            lx = (event.getAxisValue(MotionEvent.AXIS_X).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            ly = (event.getAxisValue(MotionEvent.AXIS_Y).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            rx = (event.getAxisValue(MotionEvent.AXIS_Z).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            ry = (event.getAxisValue(MotionEvent.AXIS_RZ).coerceIn(-1f, 1f) * 32767f).toInt().toShort()

            val lTrig = maxOf(
                event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_BRAKE)
            ).coerceIn(0f, 1f)
            val rTrig = maxOf(
                event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
                event.getAxisValue(MotionEvent.AXIS_GAS)
            ).coerceIn(0f, 1f)
            lt = (lTrig * 255f).toInt()
            rt = (rTrig * 255f).toInt()

            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            var dpad = btnMask and ((0xF shl 11).inv())
            if (hatY < -0.5f) dpad = dpad or (1 shl 11)
            if (hatY > 0.5f) dpad = dpad or (1 shl 12)
            if (hatX < -0.5f) dpad = dpad or (1 shl 13)
            if (hatX > 0.5f) dpad = dpad or (1 shl 14)
            btnMask = dpad

            Thread { sendControllerPacket() }.start()
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun stopStreamSession() {
        streaming.set(false)
        try { videoSocket?.close() } catch (_: Exception) {}
        videoSocket = null
        try { audioSocket?.close() } catch (_: Exception) {}
        audioSocket = null
        try { inputSocket?.close() } catch (_: Exception) {}
        inputSocket = null

        try {
            mediaCodec?.stop()
            mediaCodec?.release()
        } catch (_: Exception) {}
        mediaCodec = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null

        runOnUiThread {
            surfaceView.visibility = View.GONE
            tvHud.visibility = View.GONE
            lobbyView.visibility = View.VISIBLE
            startDiscovery()
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
    }
}
