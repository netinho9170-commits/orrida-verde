package br.com.corridaverde

import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

/** Envia o resumo (corridas, total, km) e a localização para o Firebase. Sem internet, só não envia. */
object Sync {
    private val executor = Executors.newSingleThreadExecutor()

    fun enviar(dados: Dados) {
        val base = dados.fbUrl.trim().removeSuffix("/"); val cod = dados.fbCodigo.trim()
        if (base.isBlank() || cod.isBlank()) return
        val dia = dados.diaHoje()
        val corridas = dados.corridas
        val total = "%.2f".format(Locale.US, dados.total)
        val km = "%.2f".format(Locale.US, dados.kmHoje)
        val ts = System.currentTimeMillis() / 1000
        executor.execute {
            put("$base/cv/$cod/dias/$dia.json", """{"corridas":$corridas,"total":$total,"km":$km,"atualizado":$ts}""")
            put("$base/cv/$cod/resumo.json", """{"dia":"$dia","corridas":$corridas,"total":$total,"km":$km}""")
        }
    }

    fun enviarLocal(dados: Dados, lat: Double, lng: Double) {
        val base = dados.fbUrl.trim().removeSuffix("/"); val cod = dados.fbCodigo.trim()
        if (base.isBlank() || cod.isBlank()) return
        val ts = System.currentTimeMillis() / 1000
        val km = "%.2f".format(Locale.US, dados.kmHoje)
        executor.execute {
            put("$base/cv/$cod/local.json", """{"lat":$lat,"lng":$lng,"ts":$ts,"km":$km}""")
            // mantém a quilometragem do dia junto do resumo
            put("$base/cv/$cod/dias/${dados.diaHoje()}/km.json", km)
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
