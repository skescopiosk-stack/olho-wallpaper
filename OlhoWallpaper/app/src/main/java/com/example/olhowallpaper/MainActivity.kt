package com.example.olhowallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast

/**
 * Tela única: um botão que abre o seletor de papel de parede animado do
 * próprio Android, já apontando para o nosso live wallpaper. O usuário
 * confirma lá como faria com qualquer outro papel de parede.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btnSet).setOnClickListener {
            try {
                val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                intent.putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this, EyeWallpaperService::class.java)
                )
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(
                    this,
                    "Abra: Configurações > Papel de parede > Papéis de parede animados > Olho DedSec",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
