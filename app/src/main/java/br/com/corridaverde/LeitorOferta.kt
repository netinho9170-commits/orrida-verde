package br.com.corridaverde

/** Lê o texto da tela da 99 e tenta achar uma oferta: valor (R$), distância (km) e tempo (min). */
data class Oferta(val valor: Double, val kmTotal: Double, val minutos: Int?, val assinatura: String)

enum class Cor { VERDE, VERMELHO }

data class Avaliacao(
    val oferta: Oferta,
    val reaisPorKm: Double,
    val reaisPorHora: Double,
    val minutosEstimados: Double,
    val cor: Cor
)

data class Config(
    val metaHora: Double = 18.0,       // R$/h: igual ou acima = VERDE, abaixo = VERMELHO
    val velocidadeMedia: Double = 25.0,// km/h, usada quando a tela não mostra os minutos
    val minutosExtras: Double = 2.0    // embarque/desembarque
)

object LeitorOferta {

    // R$ 12,50 | R$12,50 | R$ 1.234,56 | RS 12 (OCR às vezes lê $ como S)
    private val reDinheiro = Regex("""R\s?[${'$'}S]\s*(\d{1,3}(?:\.\d{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)(\s*/\s*km)?""", RegexOption.IGNORE_CASE)
    private val reKm = Regex("""(?<![\d/])(\d+(?:[.,]\d+)?)\s*km\b""", RegexOption.IGNORE_CASE)
    private val reMetros = Regex("""(?<![\d.,])(\d{2,4})\s*m\b(?!in)""", RegexOption.IGNORE_CASE)
    private val reMin = Regex("""(?<!\d)(\d{1,3})\s*min""", RegexOption.IGNORE_CASE)
    // "Aceitar por R$ 11,31" -> valor real nas corridas com contraproposta
    private val reAceitarPor = Regex("""aceit\w*\s*por\s*R\s?[${'$'}S]\s*(\d{1,3}(?:\.\d{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)""", RegexOption.IGNORE_CASE)

    fun numero(s: String): Double {
        val limpo = if (s.contains(',')) s.replace(".", "").replace(',', '.') else s
        return limpo.toDoubleOrNull() ?: 0.0
    }

    /** Quantos valores em R$ a tela tem (para o diagnóstico ao vivo). */
    fun contarValores(textos: List<String>): Int {
        val tudo = textos.joinToString(" ")
        return reDinheiro.findAll(tudo).filter { it.groupValues[2].isBlank() }
            .map { numero(it.groupValues[1]) }.filter { it in 3.0..400.0 }.count()
    }

    fun ler(textos: List<String>): Oferta? {
        val tudo = textos.joinToString(" \n ")
        val valores = reDinheiro.findAll(tudo)
            .filter { it.groupValues[2].isBlank() }
            .map { numero(it.groupValues[1]) }
            .filter { it in 3.0..400.0 }
            .toList()
        if (valores.isEmpty()) return null
        val mAceitar = reAceitarPor.find(tudo)
        val valor = if (mAceitar != null) numero(mAceitar.groupValues[1]) else valores.max()

        var km = reKm.findAll(tudo).map { numero(it.groupValues[1]) }.filter { it in 0.0..300.0 }.sum()
        km += reMetros.findAll(tudo).map { numero(it.groupValues[1]) / 1000.0 }.sum()
        if (km <= 0.05) return null

        val mins = reMin.findAll(tudo).map { it.groupValues[1].toInt() }.filter { it in 1..240 }.toList()
        val minutos = if (mins.isEmpty()) null else mins.sum()

        val assinatura = "%.2f|%.2f|%s".format(valor, km, minutos ?: "-")
        return Oferta(valor, km, minutos, assinatura)
    }

    fun avaliar(o: Oferta, c: Config): Avaliacao {
        val minutos = (o.minutos?.toDouble() ?: (o.kmTotal / c.velocidadeMedia * 60.0)) + c.minutosExtras
        val porKm = o.valor / o.kmTotal
        val porHora = o.valor / (minutos / 60.0)
        val cor = if (porHora >= c.metaHora) Cor.VERDE else Cor.VERMELHO
        return Avaliacao(o, porKm, porHora, minutos, cor)
    }
}
