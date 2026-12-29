package com.jonaflow.tv.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jonaflow.tv.R
import com.jonaflow.tv.emu.RomEntry
import com.jonaflow.tv.emu.RomRepository

class CatalogActivity : AppCompatActivity() {

    private lateinit var rvCatalog: RecyclerView
    private lateinit var tvTitle: TextView
    private var entries: List<RomEntry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_catalog)

        tvTitle = findViewById(R.id.tvCatalogTitle)
        rvCatalog = findViewById(R.id.rvRomCatalog)
        rvCatalog.layoutManager = GridLayoutManager(this, 4)

        val btnSettings: Button = findViewById(R.id.btnControllerSettings)
        val btnBack: Button = findViewById(R.id.btnBackCatalog)
        FocusAnimHelper.attachFocusScale(btnSettings, btnBack)

        btnSettings.setOnClickListener {
            startActivity(Intent(this, ControllerSettingsActivity::class.java))
        }
        btnBack.setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        entries = RomRepository.loadCatalog(this)
        tvTitle.text = "Catálogo SNES & NES (${entries.size} juegos)"
        rvCatalog.adapter = RomAdapter(entries) { entry ->
            val intent = Intent(this, GamePlayerActivity::class.java).apply {
                putExtra(GamePlayerActivity.EXTRA_ROM_ID, entry.id)
                putExtra(GamePlayerActivity.EXTRA_TITLE, entry.title)
                putExtra(GamePlayerActivity.EXTRA_CONSOLE, entry.console)
                putExtra(GamePlayerActivity.EXTRA_ROM_NAME, entry.romFileName)
                putExtra(GamePlayerActivity.EXTRA_IS_ASSET, entry.isAsset)
                putExtra(GamePlayerActivity.EXTRA_EXT_PATH, entry.externalRomPath)
            }
            startActivity(intent)
        }
        if (entries.isNotEmpty()) {
            rvCatalog.post { rvCatalog.getChildAt(0)?.requestFocus() }
        }
    }

    override fun onDestroy() {
        RomRepository.clearCoverCache()
        super.onDestroy()
    }

    private inner class RomAdapter(
        private val items: List<RomEntry>,
        private val onClick: (RomEntry) -> Unit
    ) : RecyclerView.Adapter<RomAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val ivCover: ImageView = v.findViewById(R.id.ivRomCover)
            val ivFallback: ImageView = v.findViewById(R.id.ivFallbackIcon)
            val tvBadge: TextView = v.findViewById(R.id.tvConsoleBadge)
            val tvTitle: TextView = v.findViewById(R.id.tvRomTitle)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_rom_card, parent, false)
            FocusAnimHelper.attachFocusScale(v)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.tvTitle.text = item.title
            holder.tvBadge.text = item.console
            holder.tvBadge.setTextColor(
                ContextCompat.getColor(
                    holder.itemView.context,
                    if (item.console == "SNES") R.color.neon_cyan else R.color.neon_gold
                )
            )

            val bmp = RomRepository.loadCoverBitmap(this@CatalogActivity, item)
            if (bmp != null) {
                holder.ivCover.setImageBitmap(bmp)
                holder.ivCover.visibility = View.VISIBLE
                holder.ivFallback.visibility = View.GONE
            } else {
                holder.ivCover.setImageDrawable(null)
                holder.ivCover.visibility = View.GONE
                holder.ivFallback.visibility = View.VISIBLE
            }

            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}
