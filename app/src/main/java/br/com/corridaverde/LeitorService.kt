package br.com.corridaverde

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * Lê a tela da 99 e mostra um selo:
 *  - enquanto a 99 está aberta e nenhuma corrida foi lida: cinza "procurando corrida…"
 *    (mostra ao vivo quantas linhas e quantos valores R$ foram lidos, ou se a tela está protegida)
 *  - quando lê uma corrida: VERDE (boa) ou VERMELHO (ruim)
 * NÃO toca na tela e NÃO aceita corridas: só lê e mostra.
 */
class LeitorService : AccessibilityService() {

    companion object {
        @Volatile var pedidoDesligar = false
        fun eh99(pkg: CharSequence?): Boolean {
            val s = pkg?.toString() ?: return false
            return s.startsWith("com.app99") || s.startsWith("com.taxis99") || s == "com.didiglobal.driver"
        }
    }

    private lateinit var dados: Dados
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var selo: LinearLayout? = null
    private var titulo: TextView? = null
    private var detalhe: TextView? = null

    private var ocr: Ocr? = null
    private var ocrOcupado = false
    private var ultimoOcr = 0L
    private var ultimaAssinatura: String? = null
    private var ofertaAtual: Oferta? = null
    private var avaliacaoAtual: Avaliacao? = null
    private var capturadaAssinatura: String? = null
    private var mostrarSomadaAte = 0L
    private var estado = "IDLE" // IDLE, OFERTA, CORRIDA

    private val poll = object : Runnable {
        override fun run() {
            if (pedidoDesligar) { pedidoDesligar = false; esconderSelo(); try { disableSelf() } catch (_: Exception) {}; return }
            try { lerTela() } catch (_: Exception) {}
            handler.postDelayed(this, 1_000)
        }
    }

    override fun onServiceConnected() {
        dados = Dados(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        handler.post(poll)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && eh99(event.packageName)) {
            tratarClique(event)
        }
    }

    /** Lê qual botão você tocou na 99 (o app só LÊ; quem toca é você). */
    private fun tratarClique(event: AccessibilityEvent) {
        val partes = ArrayList<String>()
        event.text?.forEach { it?.let { t -> partes.add(t.toString()) } }
        event.contentDescription?.let { partes.add(it.toString()) }
        try {
            event.source?.let { n ->
                n.text?.let { partes.add(it.toString()) }
                n.contentDescription?.let { partes.add(it.toString()) }
                n.viewIdResourceName?.let { partes.add(it.substringAfter('/').replace('_', ' ')) }
                for (i in 0 until n.childCount) n.getChild(i)?.text?.let { partes.add(it.toString()) }
            }
        } catch (_: Exception) {}
        when (LeitorOferta.tipoClique(partes.joinToString(" "))) {
            LeitorOferta.Clique.ACEITAR -> { capturarPendente(); estado = "CORRIDA" }
            LeitorOferta.Clique.RECUSAR -> { ofertaAtual = null; avaliacaoAtual = null; estado = "IDLE" }
            null -> {}
        }
    }
    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        ocr?.fechar()
        esconderSelo()
        super.onDestroy()
    }

    // ---------------- Leitura ----------------

    private fun lerTela() {
        val textos = ArrayList<String>()
        var tem99 = false
        try {
            for (w in windows) {
                val raiz = w.root ?: continue
                if (eh99(raiz.packageName)) { tem99 = true; coletar(raiz, textos, 0) }
            }
        } catch (_: Exception) {}

        if (!tem99) { esconderSelo(); return }

        // 1) tenta pelo texto da acessibilidade
        if (processar(textos)) return
        // 2) lê a imagem da tela (OCR)
        if (Ocr.disponivel) lerImagem(textos)
        else mostrarProcurando(textos.size, LeitorOferta.contarValores(textos), "Android antigo (sem leitura de imagem)")
    }

    /** Corrida aceita, aguardando finalizar. */
    private data class Pend(val valor: Double, val km: Double, val min: Double, val verde: Boolean, val bairro: String, val assinatura: String)
    private val pendentes = ArrayDeque<Pend>()
    private var emTelaFim = false

    /** Trata uma leitura (texto ou imagem). Devolve true se achou algo definitivo. */
    private fun processar(linhas: List<String>): Boolean {
        // FIM DA CORRIDA: "Valor da corrida +R$..." -> conta com o valor REAL recebido.
        val valorFim = LeitorOferta.valorFinalizada(linhas)
        if (valorFim != null) {
            if (!emTelaFim) { emTelaFim = true; contabilizarFim(valorFim) }
            estado = "IDLE"
            mostrarFim(valorFim)
            return true
        }
        // CANCELADA: descarta a corrida pendente, não conta.
        if (LeitorOferta.foiCancelada(linhas)) {
            if (!emTelaFim) { emTelaFim = true; if (pendentes.isNotEmpty()) pendentes.removeFirst() }
            estado = "IDLE"
            mostrarAviso("Corrida cancelada — não contei")
            return true
        }
        emTelaFim = false // saiu da tela de fim/cancelamento

        val andamento = LeitorOferta.emAndamento(linhas)
        val temAceitar = LeitorOferta.temBotaoAceitar(linhas)

        // EM CORRIDA: no "Corrida aceita", GUARDA a corrida (conta só quando finalizar).
        if (andamento && !temAceitar) {
            if (LeitorOferta.foiAceita(linhas)) capturarPendente()
            estado = "CORRIDA"
            mostrarEmCorrida()
            return true
        }

        // OFERTA: só a tela que TEM botão Aceitar e NÃO está em andamento.
        if (temAceitar && !andamento) {
            val o = LeitorOferta.ler(linhas) ?: return false
            val a = LeitorOferta.avaliar(o, dados.config)
            ultimaAssinatura = o.assinatura
            ofertaAtual = o; avaliacaoAtual = a
            estado = "OFERTA"
            mostrarResultado(a)
            return true
        }

        estado = "IDLE"
        return false
    }

    /** Guarda a oferta atual como corrida aceita (conta quando finalizar). */
    private fun capturarPendente() {
        val o = ofertaAtual ?: return
        val a = avaliacaoAtual
        if (capturadaAssinatura == o.assinatura) return
        val min = a?.minutosEstimados ?: (o.kmTotal / 25.0 * 60.0)
        pendentes.addLast(Pend(o.valor, o.kmTotal, min, a?.cor == Cor.VERDE, o.bairro, o.assinatura))
        while (pendentes.size > 5) pendentes.removeFirst()
        capturadaAssinatura = o.assinatura
    }

    /** Conta a corrida finalizada com o valor real recebido, usando os dados da pendente (km/bairro). */
    private fun contabilizarFim(valorReal: Double) {
        val p = if (pendentes.isNotEmpty()) pendentes.removeFirst() else null
        val min = p?.min ?: 1.0
        dados.registrar(valorReal, min)
        if (p != null) dados.registrarBairro(p.bairro, valorReal, min, p.km, p.verde)
        Sync.enviar(dados)
    }

    private fun lerImagem(textosAcc: List<String>) {
        val agora = System.currentTimeMillis()
        if (ocrOcupado || agora - ultimoOcr < 900) return
        ocrOcupado = true; ultimoOcr = agora
        val leitor = ocr ?: Ocr(this).also { ocr = it }
        val ignorar: Rect? = selo?.let { s ->
            val xy = IntArray(2); s.getLocationOnScreen(xy)
            Rect(xy[0], xy[1], xy[0] + s.width, xy[1] + s.height)
        }
        leitor.lerTela(ignorar) { linhas ->
            handler.post {
                ocrOcupado = false
                if (linhas == null) {
                    mostrarProcurando(0, 0, leitor.ultimoErro)
                    return@post
                }
                if (!processar(linhas)) {
                    mostrarProcurando(linhas.size, LeitorOferta.contarValores(linhas), "")
                }
            }
        }
    }

    private fun coletar(n: AccessibilityNodeInfo, saida: MutableList<String>, nivel: Int) {
        if (nivel > 40 || saida.size > 300) return
        n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { saida.add(it) }
        n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { saida.add(it) }
        for (i in 0 until n.childCount) n.getChild(i)?.let { coletar(it, saida, nivel + 1) }
    }

    // ---------------- Selo ----------------

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    private fun br(v: Double) = String.format(Locale("pt", "BR"), "%.2f", v)

    /** Diz, pelo histórico, se o bairro de destino costuma compensar. */
    private fun linhaBairro(bairro: String): String {
        if (bairro.isBlank()) return ""
        val e = dados.estatBairro(bairro)
        val nome = bairro.replaceFirstChar { it.uppercase() }
        return when {
            e.n >= 3 && e.mediaHora >= dados.config.metaHora -> "\nDestino $nome: COSTUMA SER BOM (média R$ ${br(e.mediaHora)}/h, ${e.n} corridas)"
            e.n >= 3 -> "\nDestino $nome: COSTUMA SER FRACO (média R$ ${br(e.mediaHora)}/h, ${e.n} corridas)"
            else -> "\nDestino $nome: aprendendo (${e.n} corrida" + (if (e.n == 1) "" else "s") + ")"
        }
    }

    private fun linhaHora(): String {
        if (!dados.emJornada) return ""
        val h = dados.horaAtual()
        val falta = (h.meta - h.ganho).coerceAtLeast(0.0)
        return "${h.numero}ª hora: R$ ${br(h.ganho)} de R$ ${br(h.meta)}" +
            (if (falta > 0) " • falta R$ ${br(falta)}" else " • batida ✓") +
            " • ${h.minutosRestantes.toInt()} min"
    }

    private fun criarSelo() {
        if (selo != null) return
        val fundo = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
        val caixa = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fundo
            setPadding(dp(12), dp(8), dp(12), dp(8))
            elevation = dp(6).toFloat()
            alpha = 0.95f
        }
        titulo = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f; setTypeface(typeface, android.graphics.Typeface.BOLD) }
        detalhe = TextView(this).apply { setTextColor(Color.WHITE); textSize = 12f }
        caixa.addView(titulo); caixa.addView(detalhe)
        // Toque = "aceitei essa corrida": guarda; conta quando a corrida finalizar.
        caixa.setOnClickListener {
            if (ofertaAtual != null && capturadaAssinatura != ofertaAtual!!.assinatura) {
                capturarPendente()
                mostrarAviso("Guardada — conto quando finalizar")
            }
        }
        caixa.setOnLongClickListener { esconderSelo(); true }
        val lp = WindowManager.LayoutParams(
            dp(250),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(6); y = dp(80) }
        wm.addView(caixa, lp)
        selo = caixa
    }

    private fun mostrarResultado(a: Avaliacao) {
        criarSelo()
        val (cor, rot) = if (a.cor == Cor.VERDE) Color.parseColor("#1B8A3A") to "BOA"
                         else Color.parseColor("#C62828") to "RUIM"
        (selo!!.background as GradientDrawable).setColor(cor)
        titulo!!.text = "$rot  •  R$ ${br(a.reaisPorHora)}/h"
        val h = linhaHora()
        detalhe!!.text = "R$ ${br(a.oferta.valor)}  •  ${br(a.oferta.kmTotal)} km  •  ~${a.minutosEstimados.toInt()} min  •  R$ ${br(a.reaisPorKm)}/km" +
            (if (h.isNotBlank()) "\n$h" else "") +
            linhaBairro(a.oferta.bairro) +
            "\n👉 Toque aqui quando aceitar"
    }

    /** Mostrado quando uma corrida é FINALIZADA e contada, com o valor real recebido. */
    private fun mostrarFim(valor: Double) {
        criarSelo()
        (selo!!.background as GradientDrawable).setColor(Color.parseColor("#1B8A3A"))
        val h = dados.horaAtual()
        val falta = (h.meta - h.ganho).coerceAtLeast(0.0)
        mostrarSomadaAte = System.currentTimeMillis() + 6_000
        titulo!!.text = "✓ Corrida contada +R$ ${br(valor)}"
        detalhe!!.text = "${h.numero}ª hora: R$ ${br(h.ganho)} de R$ ${br(h.meta)}" +
            (if (falta > 0) " • falta R$ ${br(falta)}" else " • meta batida!") +
            "\nHoje: R$ ${br(dados.total)} em ${dados.corridas} " + (if (dados.corridas == 1) "corrida" else "corridas")
    }

    /** Aviso curto (corrida guardada, cancelada, etc.). */
    private fun mostrarAviso(msg: String) {
        criarSelo()
        (selo!!.background as GradientDrawable).setColor(Color.parseColor("#374151"))
        mostrarSomadaAte = System.currentTimeMillis() + 4_000
        titulo!!.text = "Corrida Verde"
        detalhe!!.text = msg
    }

    private fun mostrarEmCorrida() {
        if (System.currentTimeMillis() < mostrarSomadaAte) return
        criarSelo()
        (selo!!.background as GradientDrawable).setColor(Color.parseColor("#1E3A8A"))
        titulo!!.text = "Em corrida"
        detalhe!!.text = linhaHora().ifBlank { "Boa corrida!" }
    }

    private fun mostrarProcurando(linhas: Int, valores: Int, erro: String) {
        if (System.currentTimeMillis() < mostrarSomadaAte) return // mantém o "Somada" por alguns segundos
        criarSelo()
        (selo!!.background as GradientDrawable).setColor(Color.parseColor("#374151"))
        titulo!!.text = "Corrida Verde ativo"
        detalhe!!.text = when {
            erro == "tela protegida" -> "A 99 está bloqueando a leitura desta tela"
            erro.isNotBlank() -> "procurando… ($erro)"
            dados.emJornada -> linhaHora()
            else -> "procurando corrida…  (li $linhas linhas, $valores valores R$)"
        }
    }

    private fun esconderSelo() {
        selo?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        selo = null; titulo = null; detalhe = null; ultimaAssinatura = null
    }
}
