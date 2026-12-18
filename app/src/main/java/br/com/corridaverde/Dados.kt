package br.com.corridaverde

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Situação da hora de trabalho atual. */
data class HoraAtual(val numero: Int, val ganho: Double, val minutosRestantes: Double, val meta: Double)

/** Configuração + contagem do dia (meta por hora, corridas aceitas). */
class Dados(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("corrida_verde", Context.MODE_PRIVATE)

    var config: Config
        get() = Config(
            metaHora = p.getFloat("metaHora", 25f).toDouble(),
            minPorKm = p.getFloat("minPorKm", 1.25f).toDouble(),
            velocidadeMedia = p.getFloat("velocidadeMedia", 25f).toDouble(),
            minutosExtras = p.getFloat("minutosExtras", 2f).toDouble()
        )
        set(c) { p.edit()
            .putFloat("metaHora", c.metaHora.toFloat())
            .putFloat("minPorKm", c.minPorKm.toFloat())
            .putFloat("velocidadeMedia", c.velocidadeMedia.toFloat())
            .putFloat("minutosExtras", c.minutosExtras.toFloat())
            .apply() }

    var horasDia: Double
        get() = p.getFloat("horasDia", 10f).toDouble()
        set(v) = p.edit().putFloat("horasDia", v.toFloat()).apply()

    // ---------- Firebase (link do resumo) ----------
    var fbUrl: String
        get() = p.getString("fbUrl", "") ?: ""
        set(v) = p.edit().putString("fbUrl", v.trim()).apply()
    var fbCodigo: String
        get() = p.getString("fbCodigo", "") ?: ""
        set(v) = p.edit().putString("fbCodigo", v.trim()).apply()

    // ---------- Localização + km rodados ----------
    var locAtiva: Boolean
        get() = p.getBoolean("locAtiva", false)
        set(v) = p.edit().putBoolean("locAtiva", v).apply()
    val kmHoje: Double get() { garantirDia(); return p.getFloat("kmHoje", 0f).toDouble() }
    var ultLat: Double
        get() = p.getFloat("ultLat", 999f).toDouble()
        set(v) = p.edit().putFloat("ultLat", v.toFloat()).apply()
    var ultLng: Double
        get() = p.getFloat("ultLng", 999f).toDouble()
        set(v) = p.edit().putFloat("ultLng", v.toFloat()).apply()
    val temUltima: Boolean get() = p.getFloat("ultLat", 999f) < 900f

    /** Soma a distância percorrida (em km) desde o último ponto, se o pulo for plausível. */
    fun somarKm(metros: Float) {
        garantirDia()
        if (metros in 8f..2000f) p.edit().putFloat("kmHoje", (kmHoje + metros / 1000.0).toFloat()).apply()
    }

    // ---------- Dia ----------
    fun diaHoje() = hoje()
    private fun hoje() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    private fun garantirDia() {
        if (p.getString("dia", "") != hoje()) {
            p.edit().putString("dia", hoje())
                .putString("historico", "").putLong("inicio", 0L).putLong("acumuladoMs", 0L)
                .putFloat("kmHoje", 0f).remove("ultLat").remove("ultLng").apply()
        }
    }

    private fun msTrabalhados(): Long {
        val ini = p.getLong("inicio", 0L)
        return p.getLong("acumuladoMs", 0L) + if (ini > 0L) System.currentTimeMillis() - ini else 0L
    }
    val emJornada: Boolean get() { garantirDia(); return p.getLong("inicio", 0L) > 0L }
    fun iniciarJornada() { garantirDia(); if (!emJornada) p.edit().putLong("inicio", System.currentTimeMillis()).apply() }
    fun pausarJornada() {
        garantirDia(); val ini = p.getLong("inicio", 0L)
        if (ini > 0L) p.edit()
            .putLong("acumuladoMs", p.getLong("acumuladoMs", 0L) + (System.currentTimeMillis() - ini))
            .putLong("inicio", 0L).apply()
    }
    val horasTrabalhadas: Double get() { garantirDia(); return msTrabalhados() / 3_600_000.0 }

    private fun itens() = (p.getString("historico", "") ?: "").split(';').filter { it.isNotBlank() }.map { it.split('|') }

    val total: Double get() { garantirDia(); return itens().sumOf { it[0].toDouble() } }
    val corridas: Int get() { garantirDia(); return itens().size }

    /** Registra uma corrida aceita: valor, quando entrou (tempo de jornada) e quanto dura. */
    fun registrar(valor: Double, minutosCorrida: Double) {
        garantirDia(); iniciarJornada()
        val dur = (minutosCorrida * 60_000).toLong()
        val hist = p.getString("historico", "") ?: ""
        val novo = (hist + ";" + "$valor|${msTrabalhados()}|$dur").trim(';')
        p.edit().putString("historico", novo).apply()
    }

    /** Reinicia a contagem do dia: corridas, jornada (hora) e km. */
    fun zerarDia() {
        p.edit().putString("dia", hoje())
            .putString("historico", "").putLong("inicio", 0L).putLong("acumuladoMs", 0L)
            .putFloat("kmHoje", 0f).remove("ultLat").remove("ultLng").apply()
    }

    /** Histórico por bairro de destino: guarda cada corrida aceita (aprende sozinho). */
    fun registrarBairro(bairro: String, valor: Double, minutos: Double, km: Double, boa: Boolean) {
        val b = LeitorOferta.normalizar(bairro)
        if (b.isBlank()) return
        val ts = System.currentTimeMillis() / 1000
        val linha = "$b|${if (boa) 1 else 0}|${"%.2f".format(java.util.Locale.US, valor)}|${"%.1f".format(java.util.Locale.US, minutos)}|${"%.2f".format(java.util.Locale.US, km)}|$ts"
        val atual = (p.getString("histBairros", "") ?: "")
        val novo = (if (atual.isBlank()) linha else "$atual;$linha").split(';').takeLast(600).joinToString(";")
        p.edit().putString("histBairros", novo).apply()
    }

    data class EstatBairro(val n: Int, val mediaHora: Double, val boas: Int, val dias: Int)

    /** Resumo do histórico de um bairro de destino. */
    fun estatBairro(bairro: String): EstatBairro {
        val b = LeitorOferta.normalizar(bairro)
        if (b.isBlank()) return EstatBairro(0, 0.0, 0, 0)
        val regs = (p.getString("histBairros", "") ?: "").split(';').filter { it.isNotBlank() }.map { it.split('|') }.filter { it.size >= 6 }
        val meus = regs.filter { it[0] == b }
        if (meus.isEmpty()) {
            val maisAntigo = regs.minOfOrNull { it[5].toLong() }
            val dias = if (maisAntigo != null) ((System.currentTimeMillis() / 1000 - maisAntigo) / 86400).toInt() else 0
            return EstatBairro(0, 0.0, 0, dias)
        }
        var somaHora = 0.0; var boas = 0
        for (r in meus) {
            val valor = r[2].toDouble(); val min = r[3].toDouble().coerceAtLeast(1.0)
            somaHora += valor / (min / 60.0)
            if (r[1] == "1") boas++
        }
        val maisAntigo = meus.minOf { it[5].toLong() }
        val dias = ((System.currentTimeMillis() / 1000 - maisAntigo) / 86400).toInt() + 1
        return EstatBairro(meus.size, somaHora / meus.size, boas, dias)
    }

    fun desfazerUltima(): Boolean {
        garantirDia(); val lista = itens(); if (lista.isEmpty()) return false
        val sem = (p.getString("historico", "") ?: "").split(';').filter { it.isNotBlank() }.dropLast(1)
        p.edit().putString("historico", sem.joinToString(";")).apply(); return true
    }

    /** Ganho em cada hora: o valor da corrida é dividido pelo tempo que ela ocupa em cada hora. */
    fun ganhoNoBloco(b: Long): Double {
        val hora = 3_600_000L
        return itens().sumOf { r ->
            val valor = r[0].toDouble(); val ini = r[1].toDouble().toLong(); val dur = if (r.size >= 3) r[2].toDouble().toLong() else 0L
            if (dur <= 0L) { if (ini / hora == b) valor else 0.0 }
            else { val s = minOf(ini + dur, (b + 1) * hora) - maxOf(ini, b * hora); if (s > 0) valor * s / dur else 0.0 }
        }
    }

    fun horaAtual(): HoraAtual {
        garantirDia()
        val hora = 3_600_000L; val agora = msTrabalhados(); val bloco = agora / hora
        val restante = (hora - (agora % hora)) / 60_000.0
        return HoraAtual((bloco + 1).toInt(), ganhoNoBloco(bloco), restante, config.metaHora)
    }
}
