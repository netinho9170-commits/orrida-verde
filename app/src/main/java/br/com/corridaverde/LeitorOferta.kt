package br.com.corridaverde

/** Lê o texto da tela da 99 e tenta achar uma oferta: valor (R$), distância (km) e tempo (min). */
data class Oferta(val valor: Double, val kmTotal: Double, val minutos: Int?, val assinatura: String,
                  val destino: String = "", val bairro: String = "")

enum class Cor { VERDE, VERMELHO }

data class Avaliacao(
    val oferta: Oferta,
    val reaisPorKm: Double,
    val reaisPorHora: Double,
    val minutosEstimados: Double,
    val cor: Cor
)

data class Config(
    val metaHora: Double = 25.0,       // R$/h mínimo
    val minPorKm: Double = 1.25,       // R$/km mínimo (busca + viagem)
    val velocidadeMedia: Double = 25.0,// km/h, usada quando a tela não mostra os minutos
    val minutosExtras: Double = 2.0    // embarque/desembarque
)

object LeitorOferta {

    // R$ 12,50 | R$12,50 | R$ 1.234,56 | RS 12 (OCR às vezes lê $ como S)
    private val reDinheiro = Regex("""R\s?[${'$'}S]\s*(\d{1,3}(?:\.\d{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)(\s*/\s*km)?""", RegexOption.IGNORE_CASE)
    private val reKm = Regex("""(?<![\d/])(\d+(?:[.,]\d+)?)\s*km\b""", RegexOption.IGNORE_CASE)
    private val reMetros = Regex("""(?<![\d.,])(\d{2,4})\s*m\b(?!in)""", RegexOption.IGNORE_CASE)
    private val reMin = Regex("""(?<!\d)(\d{1,3})\s*min""", RegexOption.IGNORE_CASE)
    // Par "tempo + distância" como a 99 mostra: "10 min (2,8 km)" ou "4 min (166 m)".
    private val rePar = Regex("""(\d{1,3})\s*min[^0-9]{0,5}(\d+(?:[.,]\d+)?)\s*(km|m)\b""", RegexOption.IGNORE_CASE)
    // "Aceitar por R$ 11,31" -> valor real nas corridas com contraproposta
    private val reAceitarPor = Regex("""aceit\w*\s*por\s*R\s?[${'$'}S]\s*(\d{1,3}(?:\.\d{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)""", RegexOption.IGNORE_CASE)

    private val palavrasAndamento = listOf(
        "a caminho", "ir até", "ir ate", "buscar passageiro", "indo buscar", "embarque do passageiro",
        "iniciar corrida", "iniciar viagem", "cheguei", "chegou ao local", "no local do embarque",
        "finalizar corrida", "encerrar corrida", "cancelar corrida", "ligar para o passageiro",
        "mensagem para o passageiro", "a caminho do passageiro", "corrida em andamento",
        "corrida aceita", "aceita com sucesso", "viagem aceita")

    private val palavrasAceita = listOf("corrida aceita", "aceita com sucesso", "viagem aceita")
    // Valor real recebido no fim: "+R$ 9,90" (o "+" distingue do R$15/R$20 das promoções)
    private val reMaisValor = Regex("""\+\s*R\s?[${'$'}S]\s*(\d{1,3}(?:[.,]\d{1,2})?)""", RegexOption.IGNORE_CASE)

    /** Tela de fim de corrida ("Valor da corrida" + "+R$..."). Devolve o valor recebido, ou null. */
    fun valorFinalizada(textos: List<String>): Double? {
        val t = textos.joinToString(" ")
        if (!t.lowercase().contains("valor da corrida")) return null
        val m = reMaisValor.find(t) ?: return null
        val v = numero(m.groupValues[1])
        return if (v in 1.0..400.0) v else null
    }

    /** A corrida foi cancelada? */
    fun foiCancelada(textos: List<String>): Boolean {
        val t = textos.joinToString(" ").lowercase()
        return t.contains("cancelou a corrida") || t.contains("corrida cancelada") || t.contains("passageiro cancelou")
    }
    /** A tela mostra AGORA a confirmação "Corrida aceita" (acabou de aceitar)? */
    fun foiAceita(textos: List<String>): Boolean {
        val t = textos.joinToString(" ").lowercase()
        return palavrasAceita.any { t.contains(it) }
    }

    /** A tela mostra uma corrida EM ANDAMENTO (ou seja, foi aceita)? */
    fun emAndamento(textos: List<String>): Boolean {
        val t = textos.joinToString(" ").lowercase()
        return palavrasAndamento.any { t.contains(it) }
    }

    enum class Clique { ACEITAR, RECUSAR }
    private val palavrasRecusar = listOf("recusar","rejeitar","ignorar","pular","dispensar","fechar","close","não aceitar","nao aceitar")
    private val palavrasAceitar = listOf("aceitar","aceite","aceito","accept")
    /** Lê qual botão da 99 você tocou. */
    fun tipoClique(texto: String): Clique? {
        val t = texto.lowercase()
        if (t.isBlank()) return null
        if (palavrasRecusar.any { t.contains(it) }) return Clique.RECUSAR // vem antes: "não aceitar" contém "aceitar"
        if (palavrasAceitar.any { t.contains(it) }) return Clique.ACEITAR
        return null
    }

    /** A tela é de uma OFERTA (botão Aceitar, ou "Tentando encontrar", que também é corrida)? */
    fun temBotaoAceitar(textos: List<String>): Boolean =
        textos.any { val t = it.lowercase()
            t.contains("aceitar") || t.contains("aceite") || t.contains("tentando encontrar") }

    /** Tira acentos e deixa minúsculo, para comparar bairros sem erro de acento. */
    fun normalizar(s: String): String {
        val n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
        return n.replace(Regex("\\p{M}+"), "").lowercase().trim()
    }

    /** Bairro = último pedaço do endereço de destino (depois da última vírgula ou hífen). */
    fun extrairBairro(d: String): String {
        if (d.isBlank()) return ""
        val partes = d.split(Regex("[,\\-–|]")).map { it.trim() }.filter { p -> p.any { it.isLetter() } }
        return partes.lastOrNull()?.take(30)?.trim() ?: ""
    }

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

        // 1º: pares "tempo + distância" (o jeito confiável)
        val pares = rePar.findAll(tudo).map {
            val min = it.groupValues[1].toInt()
            val d = numero(it.groupValues[2])
            val km = if (it.groupValues[3].lowercase() == "m") d / 1000.0 else d
            min to km
        }.filter { it.first in 1..240 && it.second in 0.0..300.0 }.toList()

        val km: Double
        val minutos: Int?
        if (pares.isNotEmpty()) {
            km = pares.sumOf { it.second }
            minutos = pares.sumOf { it.first }
        } else {
            var k = reKm.findAll(tudo).map { numero(it.groupValues[1]) }.filter { it in 0.0..300.0 }.sum()
            k += reMetros.findAll(tudo).map { numero(it.groupValues[1]) / 1000.0 }.sum()
            km = k
            val mins = reMin.findAll(tudo).map { it.groupValues[1].toInt() }.filter { it in 1..240 }.toList()
            minutos = if (mins.isEmpty()) null else mins.sum()
        }
        if (km <= 0.05) return null

        // Destino = endereço depois do último par "tempo (km)"; corta no "Aceitar"/"R$".
        val ultimo = rePar.findAll(tudo).lastOrNull()
        var destino = if (ultimo != null) tudo.substring(ultimo.range.last + 1) else ""
        destino = destino.split(Regex("""(?i)aceit|recus|r\s?[${'$'}s]\s*\d"""))[0].trim().take(80)
        val bairro = extrairBairro(destino)

        val assinatura = "%.2f|%.2f|%s".format(valor, km, minutos ?: "-")
        return Oferta(valor, km, minutos, assinatura, destino, bairro)
    }

    fun avaliar(o: Oferta, c: Config): Avaliacao {
        // Confia no TEMPO que o app de corrida mostra (já inclui o trânsito).
        // Só troca pela distância se o tempo mostrado for impossível (muito baixo = erro de leitura,
        // daria uma velocidade acima de 70 km/h na cidade).
        val porDistancia = o.kmTotal / c.velocidadeMedia * 60.0
        val lido = o.minutos?.toDouble()
        val velImplicita = if (lido != null && lido > 0) o.kmTotal / (lido / 60.0) else 0.0
        val base = if (lido != null && velImplicita <= 70.0) lido else porDistancia
        val minutos = base + c.minutosExtras
        val porKm = o.valor / o.kmTotal
        val porHora = o.valor / (minutos / 60.0)
        // Verde só se bater a meta por HORA E o mínimo por KM.
        val cor = if (porHora >= c.metaHora && porKm >= c.minPorKm) Cor.VERDE else Cor.VERMELHO
        return Avaliacao(o, porKm, porHora, minutos, cor)
    }
}
