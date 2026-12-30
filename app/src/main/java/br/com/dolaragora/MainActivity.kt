package br.com.dolaragora

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        val title = TextView(this).apply { text = "Dólar Agora"; textSize = 28f; gravity = Gravity.CENTER; setPadding(20, 50, 20, 20) }
        val info = TextView(this).apply { text = "Cotação USD/BRL em uma notificação persistente.\n\nAtive o serviço para manter o valor atualizado."; textSize = 17f; gravity = Gravity.CENTER; setPadding(24, 20, 24, 30) }
        val start = Button(this).apply { text = "Ativar cotação na notificação"; setOnClickListener { service(true) } }
        val stop = Button(this).apply { text = "Desativar"; setOnClickListener { service(false) } }
        setContentView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(24, 20, 24, 20); addView(title); addView(info); addView(start); addView(stop) })
    }
    private fun service(enable: Boolean) { val i = Intent(this, QuoteService::class.java).setAction(if (enable) QuoteService.START else QuoteService.STOP); if (enable && Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i) }
}
