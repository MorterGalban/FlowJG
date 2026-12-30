package com.jonaflow.tv.ui

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.jonaflow.tv.R
import com.jonaflow.tv.emu.RomEntry
import com.jonaflow.tv.emu.RomRepository

class CatalogActivity : AppCompatActivity() {

    private lateinit var rvCatalog: RecyclerView
    private lateinit var tvSelectedTitle: TextView
    private lateinit var tvCounter: TextView
    private lateinit var tabAll: TextView
    private lateinit var tabSnes: TextView
    private lateinit var tabNes: TextView
    private lateinit var tabGba: TextView

    private var allEntries: List<RomEntry> = emptyList()
    private var filteredEntries: List<RomEntry> = emptyList()
    private var filterIndex = 0 // 0=TODOS, 1=SNES, 2=NES, 3=GBA
    private var selectedPos = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_catalog)

        tvSelectedTitle = findViewById(R.id.tvSelectedGameTitle)
        tvCounter = findViewById(R.id.tvGameCounter)
        tabAll = findViewById(R.id.tabAll)
        tabSnes = findViewById(R.id.tabSnes)
        tabNes = findViewById(R.id.tabNes)
        tabGba = findViewById(R.id.tabGba)

        rvCatalog = findViewById(R.id.rvRomCatalog)
        rvCatalog.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        PagerSnapHelper().attachToRecyclerView(rvCatalog)

        val btnSettings: View = findViewById(R.id.btnControllerSettings)
        val btnBack: View = findViewById(R.id.btnBackCatalog)

        tabAll.setOnClickListener { applyFilter(0) }
        tabSnes.setOnClickListener { applyFilter(1) }
        tabNes.setOnClickListener { applyFilter(2) }
        tabGba.setOnClickListener { applyFilter(3) }
        btnSettings.setOnClickListener {
            startActivity(Intent(this, ControllerSettingsActivity::class.java))
        }
        btnBack.setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        allEntries = RomRepository.loadCatalog(this)
        applyFilter(filterIndex)
    }

    override fun onDestroy() {
        RomRepository.clearCoverCache()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_L1 -> {
                    applyFilter((filterIndex + 3) % 4)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_R1 -> {
                    applyFilter((filterIndex + 1) % 4)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_Y -> {
                    startActivity(Intent(this, ControllerSettingsActivity::class.java))
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_B -> {
                    finish()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun applyFilter(newIndex: Int) {
        filterIndex = newIndex
        filteredEntries = when (filterIndex) {
            1 -> allEntries.filter { it.console == "SNES" }
            2 -> allEntries.filter { it.console == "NES" }
            3 -> allEntries.filter { it.console == "GBA" }
            else -> allEntries
        }

        val cyan = ContextCompat.getColor(this, R.color.neon_cyan)
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)
        tabAll.setTextColor(if (filterIndex == 0) cyan else secondary)
        tabSnes.setTextColor(if (filterIndex == 1) cyan else secondary)
        tabNes.setTextColor(if (filterIndex == 2) cyan else secondary)
        tabGba.setTextColor(if (filterIndex == 3) cyan else secondary)

        selectedPos = 0
        rvCatalog.adapter = CoverflowAdapter(filteredEntries) { entry -> launchGame(entry) }

        if (filteredEntries.isEmpty()) {
            tvSelectedTitle.text = "Sin juegos en esta categoría"
            tvCounter.text = "0 de 0"
        } else {
            updateSelectionInfo(0)
            rvCatalog.post {
                rvCatalog.scrollToPosition(0)
                rvCatalog.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
            }
        }
    }

    private fun updateSelectionInfo(pos: Int) {
        if (pos !in filteredEntries.indices) return
        selectedPos = pos
        val item = filteredEntries[pos]
        tvSelectedTitle.text = "• ${item.title}"
        tvCounter.text = "${pos + 1} de ${filteredEntries.size} · ${item.console}"
    }

    private fun launchGame(entry: RomEntry) {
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

    private inner class CoverflowAdapter(
        private val items: List<RomEntry>,
        private val onClick: (RomEntry) -> Unit
    ) : RecyclerView.Adapter<CoverflowAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val ivCover: ImageView = v.findViewById(R.id.ivRomCover)
            val ivFallback: ImageView = v.findViewById(R.id.ivFallbackIcon)
            val tvBadge: TextView = v.findViewById(R.id.tvConsoleBadge)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_rom_coverflow, parent, false)
            v.scaleX = 0.86f
            v.scaleY = 0.86f
            v.alpha = 0.72f
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.tvBadge.text = item.console
            holder.tvBadge.setTextColor(
                ContextCompat.getColor(
                    holder.itemView.context,
                    when (item.console) {
                        "SNES" -> R.color.neon_cyan
                        "GBA" -> R.color.neon_emerald
                        else -> R.color.neon_gold
                    }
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

            holder.itemView.setOnFocusChangeListener { v, hasFocus ->
                val targetScale = if (hasFocus) 1.18f else 0.86f
                val targetAlpha = if (hasFocus) 1.0f else 0.72f
                v.animate()
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .alpha(targetAlpha)
                    .setDuration(120L)
                    .start()
                if (hasFocus) {
                    val pos = holder.bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) {
                        updateSelectionInfo(pos)
                        rvCatalog.smoothScrollToPosition(pos)
                    }
                }
            }

            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}
