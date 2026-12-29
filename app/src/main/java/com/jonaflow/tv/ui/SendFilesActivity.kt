package com.jonaflow.tv.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jonaflow.tv.R
import com.jonaflow.tv.net.LocalFileServer
import com.jonaflow.tv.net.QrHelper
import com.jonaflow.tv.net.ReceivedFileEntry

class SendFilesActivity : AppCompatActivity() {

    private var server: LocalFileServer? = null
    private var qrBitmap: Bitmap? = null
    private val receivedItems = ArrayList<ReceivedFileEntry>()
    private lateinit var adapter: ReceivedAdapter
    private lateinit var tvEmpty: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvUrl: TextView
    private lateinit var ivQr: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_send_files)

        tvEmpty = findViewById(R.id.tvEmptyReceived)
        tvStatus = findViewById(R.id.tvServerStatus)
        tvUrl = findViewById(R.id.tvServerUrl)
        ivQr = findViewById(R.id.ivQrCode)

        val btnBack: Button = findViewById(R.id.btnBackSend)
        FocusAnimHelper.attachFocusScale(btnBack)
        btnBack.setOnClickListener { finish() }
        btnBack.requestFocus()

        val rv: RecyclerView = findViewById(R.id.rvReceivedFiles)
        rv.layoutManager = LinearLayoutManager(this)
        adapter = ReceivedAdapter(receivedItems)
        rv.adapter = adapter

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                    101
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        startOnDemandServer()
    }

    override fun onPause() {
        stopOnDemandServer()
        super.onPause()
    }

    override fun onDestroy() {
        stopOnDemandServer()
        qrBitmap?.recycle()
        qrBitmap = null
        super.onDestroy()
    }

    private fun startOnDemandServer() {
        val ip = LocalFileServer.getLocalIpAddress()
        val url = "http://$ip:8080"
        tvUrl.text = url

        qrBitmap?.recycle()
        qrBitmap = QrHelper.generateNeonQr(url, 220)
        ivQr.setImageBitmap(qrBitmap)

        val srv = LocalFileServer(applicationContext, 8080) { entry ->
            runOnUiThread {
                tvEmpty.visibility = View.GONE
                receivedItems.add(0, entry)
                adapter.notifyItemInserted(0)
            }
        }
        val ok = srv.start()
        server = srv
        tvStatus.text = if (ok) "ACTIVO · PUERTO 8080" else "ERROR AL INICIAR :8080"
    }

    private fun stopOnDemandServer() {
        server?.stop()
        server = null
        tvStatus.text = "APAGADO"
    }

    private class ReceivedAdapter(
        private val items: List<ReceivedFileEntry>
    ) : RecyclerView.Adapter<ReceivedAdapter.VH>() {

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val tvCategory: TextView = v.findViewById(R.id.tvItemCategory)
            val tvName: TextView = v.findViewById(R.id.tvItemName)
            val tvDest: TextView = v.findViewById(R.id.tvItemDest)
            val tvSize: TextView = v.findViewById(R.id.tvItemSize)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_received_file, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.tvCategory.text = item.category
            holder.tvName.text = item.fileName
            holder.tvDest.text = item.destinationFolder
            val kb = (item.sizeBytes / 1024L).coerceAtLeast(1L)
            holder.tvSize.text = "$kb KB"
        }

        override fun getItemCount(): Int = items.size
    }
}
