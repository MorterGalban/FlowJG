package com.jonaflow.tv.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.jonaflow.tv.R
import com.jonaflow.tv.net.AppUpdater

class MainMenuActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main_menu)

        val cardEmulator: View = findViewById(R.id.cardEmulator)
        val cardStreamPc: View = findViewById(R.id.cardStreamPc)
        val cardSendFiles: View = findViewById(R.id.cardSendFiles)
        val cardTvInfo: View = findViewById(R.id.cardTvInfo)

        FocusAnimHelper.attachFocusScale(cardEmulator, cardStreamPc, cardSendFiles, cardTvInfo)

        cardEmulator.setOnClickListener {
            startActivity(Intent(this, CatalogActivity::class.java))
        }

        cardStreamPc.setOnClickListener {
            startActivity(Intent(this, JonaLinkActivity::class.java))
        }

        cardSendFiles.setOnClickListener {
            startActivity(Intent(this, SendFilesActivity::class.java))
        }

        cardTvInfo.setOnClickListener {
            startActivity(Intent(this, TvInfoActivity::class.java))
        }

        cardEmulator.requestFocus()
        AppUpdater.checkInBackground(this)
    }
}
