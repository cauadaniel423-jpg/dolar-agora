package br.com.dolaragora

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.URL
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("portfolio", MODE_PRIVATE) }
    private lateinit var quantityInput: EditText
    private lateinit var investedInput: EditText
    private lateinit var lowerAlertInput: EditText
    private lateinit var upperAlertInput: EditText
    private lateinit var valueText: TextView
    private lateinit var quoteText: TextView
    private lateinit var resultText: TextView
    private lateinit var statusText: TextView
    private var liveQuote: Double? = null

    private val refreshTask = object : Runnable {
        override fun run() {
            fetchQuote()
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }

        val title = TextView(this).apply {
            text = "Dólar Agora"
            textSize = 28f
            gravity = Gravity.CENTER
            setPadding(12, 28, 12, 12)
        }
        val subtitle = TextView(this).apply {
            text = "Cotação USD/BRL e acompanhamento do seu saldo"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(12, 4, 12, 18)
        }
        val section = TextView(this).apply {
            text = "Meu saldo em dólares"
            textSize = 21f
            setPadding(0, 12, 0, 12)
        }
        quantityInput = field("Quantidade de dólares (ex.: 3,29)", prefs.getString("quantity", "3.29") ?: "3.29")
        investedInput = field("Total investido em reais (ex.: 19,27)", prefs.getString("invested", "19.27") ?: "19.27")
        val save = Button(this).apply {
            text = "Salvar meus dados"
            setOnClickListener {
                val q = number(quantityInput.text.toString())
                val invested = number(investedInput.text.toString())
                if (q == null || invested == null || q < 0 || invested < 0) {
                    statusText.text = "Digite valores válidos."
                } else {
                    prefs.edit().putString("quantity", q.toString()).putString("invested", invested.toString()).apply()
                    statusText.text = "Dados salvos."
                    updatePortfolio()
                }
            }
        }
        val alertSection = TextView(this).apply {
            text = "Alertas de cotação"
            textSize = 21f
            setPadding(0, 24, 0, 10)
        }
        lowerAlertInput = field("Avisar quando cair até (R$)", prefs.getString("lower_alert", "") ?: "")
        upperAlertInput = field("Avisar quando subir até (R$)", prefs.getString("upper_alert", "") ?: "")
        val saveAlerts = Button(this).apply {
            text = "Salvar alertas"
            setOnClickListener {
                val lowerRaw = lowerAlertInput.text.toString().trim()
                val upperRaw = upperAlertInput.text.toString().trim()
                val lower = if (lowerRaw.isEmpty()) null else number(lowerRaw)
                val upper = if (upperRaw.isEmpty()) null else number(upperRaw)
                if ((lowerRaw.isNotEmpty() && (lower == null || lower <= 0)) ||
                    (upperRaw.isNotEmpty() && (upper == null || upper <= 0)) ||
                    (lower != null && upper != null && lower >= upper)) {
                    statusText.text = "Informe limites válidos. O limite de queda deve ser menor que o de alta."
                } else {
                    prefs.edit().putString("lower_alert", lower?.toString() ?: "")
                        .putString("upper_alert", upper?.toString() ?: "")
                        .remove("lower_alert_armed").remove("upper_alert_armed").apply()
                    statusText.text = "Alertas salvos. Deixe a cotação ativada para monitorar."
                }
            }
        }
        val alertHelp = TextView(this).apply {
            text = "Preencha um ou os dois limites. Deixe vazio para desativar aquele alerta. Os avisos são enviados quando a cotação cruza o valor escolhido."
            textSize = 13f
            setPadding(0, 4, 0, 10)
        }
        quoteText = TextView(this).apply { textSize = 16f; setPadding(0, 14, 0, 8); text = "Cotação atual: buscando..." }
        valueText = TextView(this).apply { textSize = 25f; setPadding(0, 8, 0, 8); text = "Valor estimado: --" }
        resultText = TextView(this).apply { textSize = 17f; setPadding(0, 4, 0, 8); text = "Resultado: --" }
        val reported = TextView(this).apply {
            text = "Último saldo informado no Nubank: R$ 18,83"
            textSize = 14f
            setPadding(0, 4, 0, 8)
        }
        statusText = TextView(this).apply { textSize = 14f; setPadding(0, 4, 0, 12) }
        val explanation = TextView(this).apply {
            text = "O valor estimado usa a cotação comercial e pode ser diferente do saldo exibido pelo Nubank, que pode incluir spread e custos da operação."
            textSize = 13f
            setPadding(0, 8, 0, 16)
        }
        val start = Button(this).apply { text = "Ativar cotação na notificação"; setOnClickListener { service(true) } }
        val stop = Button(this).apply { text = "Desativar notificação"; setOnClickListener { service(false) } }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 12, 24, 24)
            addView(title)
            addView(subtitle)
            addView(section)
            addView(quantityInput, matchWidth())
            addView(investedInput, matchWidth())
            addView(save, matchWidth())
            addView(alertSection)
            addView(lowerAlertInput, matchWidth())
            addView(upperAlertInput, matchWidth())
            addView(saveAlerts, matchWidth())
            addView(alertHelp)
            addView(quoteText)
            addView(valueText)
            addView(resultText)
            addView(reported)
            addView(statusText)
            addView(explanation)
            addView(start, matchWidth())
            addView(stop, matchWidth())
        }
        setContentView(ScrollView(this).apply { addView(content) })
        updatePortfolio()
        handler.post(refreshTask)
        checkForUpdate()
    }

    private fun checkForUpdate() {
        executor.execute {
            try {
                val connection = URL("https://api.github.com/repos/cauadaniel423-jpg/dolar-agora/releases/latest").openConnection()
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "DolarAgora-Android")
                val release = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() })
                val remoteVersion = release.optString("tag_name", "").removePrefix("v")
                val downloadUrl = release.optString("html_url", "https://github.com/cauadaniel423-jpg/dolar-agora/releases/latest")
                @Suppress("DEPRECATION")
                val installedVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                val remoteParts = remoteVersion.split(".").mapNotNull { it.toIntOrNull() }
                val installedParts = installedVersion.split(".").mapNotNull { it.toIntOrNull() }
                val isNewer = (0 until maxOf(remoteParts.size, installedParts.size)).firstNotNullOfOrNull { i ->
                    val comparison = (remoteParts.getOrElse(i) { 0 }).compareTo(installedParts.getOrElse(i) { 0 })
                    if (comparison == 0) null else comparison > 0
                } ?: false
                if (remoteParts.isNotEmpty() && isNewer) {
                    handler.post {
                        if (!isFinishing && !isDestroyed) {
                            AlertDialog.Builder(this)
                                .setTitle("Nova versão disponível")
                                .setMessage("Uma atualização do Dólar Agora está disponível. Deseja abrir a página para atualizar?")
                                .setNegativeButton("Depois", null)
                                .setPositiveButton("Atualizar agora") { _, _ ->
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                                }
                                .show()
                        }
                    }
                }
            } catch (_: Exception) {
                // Sem release publicado ou sem conexão: não interrompe o uso do aplicativo.
            }
        }
    }

    private fun field(hintText: String, value: String) = EditText(this).apply {
        hint = hintText
        setSingleLine(true)
        inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        setText(value)
        setPadding(12, 8, 12, 8)
    }

    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun number(raw: String): Double? = raw.trim().replace(",", ".").toDoubleOrNull()

    private fun money(value: Double): String = NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(value)

    private fun updatePortfolio() {
        val quantity = number(quantityInput.text.toString()) ?: return
        val invested = number(investedInput.text.toString()) ?: return
        val quote = liveQuote
        if (quote == null) {
            valueText.text = "Valor estimado: aguardando cotação"
            resultText.text = "Resultado: --"
            return
        }
        val currentValue = quantity * quote
        val difference = currentValue - invested
        val percent = if (invested > 0) difference / invested * 100 else 0.0
        quoteText.text = "Cotação comercial: ${money(quote)}"
        valueText.text = "Valor estimado: ${money(currentValue)}"
        val sign = if (difference > 0) "+" else if (difference < 0) "−" else ""
        resultText.text = "Resultado estimado: $sign${money(abs(difference))} (${String.format(Locale("pt", "BR"), "%.2f", percent)}%)"
    }

    private fun fetchQuote() {
        executor.execute {
            try {
                val json = JSONObject(URL("https://economia.awesomeapi.com.br/json/last/USD-BRL").readText())
                val quote = json.getJSONObject("USDBRL").getString("bid").toDouble()
                handler.post {
                    liveQuote = quote
                    updatePortfolio()
                    statusText.text = "Cotação atualizada automaticamente."
                }
            } catch (_: Exception) {
                handler.post { statusText.text = "Não foi possível atualizar a cotação. Verifique sua conexão." }
            }
        }
    }

    private fun service(enable: Boolean) {
        val i = Intent(this, QuoteService::class.java).setAction(if (enable) QuoteService.START else QuoteService.STOP)
        if (enable && Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    override fun onDestroy() {
        handler.removeCallbacks(refreshTask)
        executor.shutdownNow()
        super.onDestroy()
    }
}
