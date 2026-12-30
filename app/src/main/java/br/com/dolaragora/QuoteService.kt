package br.com.dolaragora

import android.app.*
import android.content.Intent
import android.os.*
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import org.json.JSONObject

class QuoteService : Service() {
    companion object {
        const val START = "START"
        const val STOP = "STOP"
        const val CHANNEL = "dolar_quote"
        const val ALERT_CHANNEL = "dolar_alerts"
        const val ID = 42
    }

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("portfolio", MODE_PRIVATE) }
    @Volatile private var running = false

    private val task = object : Runnable {
        override fun run() {
            if (running) {
                fetch()
                handler.postDelayed(this, 30_000)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            val quoteChannel = NotificationChannel(CHANNEL, "Cotação do dólar", NotificationManager.IMPORTANCE_LOW)
            quoteChannel.description = "Cotação USD/BRL atualizada automaticamente"
            quoteChannel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            manager.createNotificationChannel(quoteChannel)

            val alertChannel = NotificationChannel(ALERT_CHANNEL, "Alertas de cotação", NotificationManager.IMPORTANCE_DEFAULT)
            alertChannel.description = "Avisos quando o dólar alcançar os valores configurados"
            alertChannel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            manager.createNotificationChannel(alertChannel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            running = false
            handler.removeCallbacks(task)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        startForeground(ID, notification("Buscando cotação…", "USD/BRL"))
        handler.removeCallbacks(task)
        handler.post(task)
        return START_STICKY
    }

    private fun fetch() {
        executor.execute {
            try {
                val json = JSONObject(URL("https://economia.awesomeapi.com.br/json/last/USD-BRL").readText())
                val q = json.getJSONObject("USDBRL")
                val quote = q.getString("bid").toDouble()
                val value = String.format(Locale("pt", "BR"), "R$ %.4f", quote)
                val change = "Variação: ${q.optString("pctChange", "--")}%"
                val previous = if (prefs.contains("previous_quote")) prefs.getFloat("previous_quote", 0f).toDouble() else null
                checkPriceAlerts(previous, quote)
                prefs.edit().putFloat("previous_quote", quote.toFloat()).apply()
                handler.post {
                    if (running) getSystemService(NotificationManager::class.java).notify(ID, notification(value, change))
                }
            } catch (_: Exception) {
                handler.post {
                    if (running) getSystemService(NotificationManager::class.java).notify(ID, notification("Sem conexão", "Tentando novamente"))
                }
            }
        }
    }

    private fun checkPriceAlerts(previous: Double?, current: Double) {
        if (previous == null) return
        val lower = prefs.getString("lower_alert", "")?.toDoubleOrNull()
        val upper = prefs.getString("upper_alert", "")?.toDoubleOrNull()
        if (lower != null && previous > lower && current <= lower) {
            sendPriceAlert("O dólar caiu até seu limite", "Cotação atual: R$ " + String.format(Locale("pt", "BR"), "%.4f", current) + " (limite: R$ " + String.format(Locale("pt", "BR"), "%.4f", lower) + ")")
        }
        if (upper != null && previous < upper && current >= upper) {
            sendPriceAlert("O dólar subiu até seu limite", "Cotação atual: R$ " + String.format(Locale("pt", "BR"), "%.4f", current) + " (limite: R$ " + String.format(Locale("pt", "BR"), "%.4f", upper) + ")")
        }
    }

    private fun sendPriceAlert(title: String, detail: String) {
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, ALERT_CHANNEL) else Notification.Builder(this)
        val notification = builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(Notification.BigTextStyle().bigText(detail))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
        getSystemService(NotificationManager::class.java).notify(if (title.contains("caiu")) 43 else 44, notification)
    }

    private fun notification(value: String, detail: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, QuoteService::class.java).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Dólar Agora · $value")
            .setContentText(detail)
            .setStyle(Notification.BigTextStyle().bigText("Cotação comercial: $value\n$detail\nAtualização automática a cada 30 segundos."))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Parar", stop)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(task)
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
