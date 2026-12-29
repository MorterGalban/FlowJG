package com.jonaflow.tv.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jonaflow.tv.R
import com.jonaflow.tv.emu.ControllerConfig
import com.jonaflow.tv.emu.EmuButton

class ControllerSettingsActivity : AppCompatActivity() {

    private lateinit var tvHint: TextView
    private lateinit var rvMap: RecyclerView
    private lateinit var adapter: MapAdapter
    private var capturingButton: EmuButton? = null
    private val buttons = EmuButton.entries

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_controller_settings)

        tvHint = findViewById(R.id.tvCaptureHint)
        rvMap = findViewById(R.id.rvButtonMap)
        rvMap.layoutManager = LinearLayoutManager(this)

        val btnReset: Button = findViewById(R.id.btnResetDs4)
        val btnBack: Button = findViewById(R.id.btnBackControls)
        FocusAnimHelper.attachFocusScale(btnReset, btnBack)

        adapter = MapAdapter()
        rvMap.adapter = adapter

        btnReset.setOnClickListener {
            capturingButton = null
            ControllerConfig.resetToDualShock4(this)
            adapter.notifyDataSetChanged()
            tvHint.text = "Perfil restablecido a DualShock 4 predeterminado."
            Toast.makeText(this, "Mapeo DualShock 4 restablecido", Toast.LENGTH_SHORT).show()
        }

        btnBack.setOnClickListener { finish() }
        rvMap.post { rvMap.getChildAt(0)?.requestFocus() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val target = capturingButton
        if (target != null && event.action == KeyEvent.ACTION_DOWN) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                capturingButton = null
                tvHint.text = "Captura cancelada."
                return true
            }
            ControllerConfig.setKeyCode(this, target, event.keyCode)
            capturingButton = null
            adapter.notifyDataSetChanged()
            tvHint.text = "${target.label} asignado a ${ControllerConfig.formatKeyName(event.keyCode)}"
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private inner class MapAdapter : RecyclerView.Adapter<MapAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val tvLabel: TextView = v.findViewById(R.id.tvMapButtonLabel)
            val tvKey: TextView = v.findViewById(R.id.tvMapAssignedKey)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_button_map, parent, false)
            FocusAnimHelper.attachFocusScale(v)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val btn = buttons[position]
            val code = ControllerConfig.getKeyCode(this@ControllerSettingsActivity, btn)
            holder.tvLabel.text = btn.label
            holder.tvKey.text = ControllerConfig.formatKeyName(code)
            holder.itemView.setOnClickListener {
                capturingButton = btn
                tvHint.text = "Presiona ahora el botón del mando para [${btn.label}] (Back para cancelar)..."
            }
        }

        override fun getItemCount(): Int = buttons.size
    }
}
