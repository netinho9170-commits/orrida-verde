package br.com.corridaverde

import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

/** Envia o resumo (corridas e total) para o Firebase, para você ver no link. Sem internet, só não envia. */
object Sync {
    private val executor = Executors.newSingleThreadExecutor()

    fun enviar(dados: Dados) {
        val base = dados.fbUrl.trim().removeSuffix("/")
        val cod = dados.fbCodigo.trim()
        if (base.isBlank() || cod.isBlank()) return
        val dia = dados.diaHoje()
        val corridas = dados.corridas
        val total = "%.2f".format(Locale.US, dados.total)
        val ts = System.currentTimeMillis() / 1000
        executor.execute {
            put("$base/cv/$cod/dias/$dia.json", """{"corridas":$corridas,"total":$total,"atualizado":$ts}""")
            put("$base/cv/$cod/resumo.json", """{"dia":"$dia","corridas":$corridas,"total":$total}""")
        }
    }

    private fun put(url: String, corpo: String): Boolean = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "PUT"; c.connectTimeout = 8000; c.readTimeout = 8000; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(corpo.toByteArray()) }
        val ok = c.responseCode in 200..299; c.disconnect(); ok
    } catch (_: Exception) { false }
}
