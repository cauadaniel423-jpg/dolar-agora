package br.com.dolaragora

import android.app.*
import android.content.Intent
import android.os.*
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import org.json.JSONObject

class QuoteService : Service() {
    companion object { const val START = "START"; const val STOP = "STOP"; const val CHANNEL = "dolar_quote"; const val ID = 42 }
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var running = false
    private val task = object : Runnable { override fun run() { if (running) { fetch(); handler.postDelayed(this, 30_000) } } }
    override fun onCreate() { super.onCreate(); if (Build.VERSION.SDK_INT >= 26) { val c = NotificationChannel(CHANNEL, "Cotação do dólar", NotificationManager.IMPORTANCE_LOW); c.description = "Cotação USD/BRL"; c.lockscreenVisibility = Notification.VISIBILITY_PUBLIC; getSystemService(NotificationManager::class.java).createNotificationChannel(c) } }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { running = false; handler.removeCallbacks(task); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        running = true; startForeground(ID, notification("Buscando cotação…", "USD/BRL")); handler.removeCallbacks(task); handler.post(task); return START_STICKY
    }
    private fun fetch() { executor.execute { try { val json = JSONObject(URL("https://economia.awesomeapi.com.br/json/last/USD-BRL").readText()); val q = json.getJSONObject("USDBRL"); val value = String.format(Locale("pt", "BR"), "R$ %.4f", q.getString("bid").toDouble()); val change = "Variação: ${q.optString("pctChange", "--")}%"; handler.post { if (running) getSystemService(NotificationManager::class.java).notify(ID, notification(value, change)) } } catch (_: Exception) { handler.post { if (running) getSystemService(NotificationManager::class.java).notify(ID, notification("Sem conexão", "Tentando novamente")) } } } }
    private fun notification(value: String, detail: String): Notification { val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE); val stop = PendingIntent.getService(this, 1, Intent(this, QuoteService::class.java).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE); val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this); return b.setSmallIcon(android.R.drawable.ic_menu_info_details).setContentTitle("Dólar Agora · $value").setContentText(detail).setStyle(Notification.BigTextStyle().bigText("Cotação comercial: $value\n$detail\nAtualização automática a cada 30 segundos.")).setContentIntent(open).setOngoing(true).addAction(android.R.drawable.ic_media_pause, "Parar", stop).setVisibility(Notification.VISIBILITY_PUBLIC).build() }
    override fun onDestroy() { running = false; handler.removeCallbacks(task); executor.shutdownNow(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}
