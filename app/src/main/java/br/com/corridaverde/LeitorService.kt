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

    private val poll = object : Runnable {
        override fun run() {
            try { lerTela() } catch (_: Exception) {}
            handler.postDelayed(this, 1_000)
        }
    }

    override fun onServiceConnected() {
        dados = Dados(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        handler.post(poll)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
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

        // 1) tenta pelo texto
        if (analisar(textos)) return
        // 2) tela protegida? OCR não vai funcionar; mas tenta mesmo assim
        if (Ocr.disponivel) lerImagem(textos)
        else mostrarProcurando(textos.size, LeitorOferta.contarValores(textos), "Android antigo (sem leitura de imagem)")
    }

    private fun analisar(linhas: List<String>): Boolean {
        val o = LeitorOferta.ler(linhas) ?: return false
        val a = LeitorOferta.avaliar(o, dados.config)
        ultimaAssinatura = o.assinatura
        mostrarResultado(a)
        return true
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
                if (!analisar(linhas)) {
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
        caixa.setOnLongClickListener { esconderSelo(); true }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(70) }
        wm.addView(caixa, lp)
        selo = caixa
    }

    private fun mostrarResultado(a: Avaliacao) {
        criarSelo()
        val (cor, rot) = if (a.cor == Cor.VERDE) Color.parseColor("#1B8A3A") to "BOA"
                         else Color.parseColor("#C62828") to "RUIM"
        (selo!!.background as GradientDrawable).setColor(cor)
        titulo!!.text = "$rot  •  R$ ${br(a.reaisPorHora)}/h"
        detalhe!!.text = "R$ ${br(a.oferta.valor)}  •  ${br(a.oferta.kmTotal)} km  •  ~${a.minutosEstimados.toInt()} min  •  R$ ${br(a.reaisPorKm)}/km"
    }

    private fun mostrarProcurando(linhas: Int, valores: Int, erro: String) {
        criarSelo()
        (selo!!.background as GradientDrawable).setColor(Color.parseColor("#374151"))
        titulo!!.text = "Corrida Verde ativo"
        detalhe!!.text = when {
            erro == "tela protegida" -> "A 99 está bloqueando a leitura desta tela"
            erro.isNotBlank() -> "procurando… ($erro)"
            else -> "procurando corrida…  (li $linhas linhas, $valores valores R$)"
        }
    }

    private fun esconderSelo() {
        selo?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        selo = null; titulo = null; detalhe = null; ultimaAssinatura = null
    }
}
