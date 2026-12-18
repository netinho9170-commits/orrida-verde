package br.com.corridaverde

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var dados: Dados
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var btnAtivar: Button
    private lateinit var campoMeta: EditText
    private lateinit var campoMinKm: EditText
    private lateinit var campoHoras: EditText
    private lateinit var campoFbUrl: EditText
    private lateinit var locStatus: TextView
    private lateinit var btnPermLoc: Button
    private lateinit var btnPermBg: Button
    private lateinit var locSwitch: Switch
    private lateinit var campoFbCod: EditText
    private lateinit var hoje: TextView
    private lateinit var btnPausar: Button

    private fun br(v: Double) = String.format(Locale("pt", "BR"), "%.0f", v)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        dados = Dados(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(32))
        }
        TextView(this).apply {
            text = "Corrida Verde"; textSize = 28f; setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B8A3A"))
        }.also { col.addView(it) }
        TextView(this).apply {
            text = "Lê a corrida da 99 e mostra uma bolinha verde (boa) ou vermelha (ruim). Não aceita nada sozinho."
            textSize = 14f; setPadding(0, dp(4), 0, dp(16))
        }.also { col.addView(it) }

        status = TextView(this).apply { textSize = 15f; setPadding(0, 0, 0, dp(8)) }.also { col.addView(it) }
        btnAtivar = Button(this).apply {
            text = "Ativar o leitor"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }.also { col.addView(it) }

        TextView(this).apply {
            text = "A corrida é VERDE a partir de (R$ por hora):"; textSize = 15f; setPadding(0, dp(20), 0, dp(4))
        }.also { col.addView(it) }
        campoMeta = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(br(dados.config.metaHora))
        }.also { col.addView(it) }
        TextView(this).apply {
            text = "Mínimo por km (R$/km, busca + viagem):"; textSize = 15f; setPadding(0, dp(12), 0, dp(2))
        }.also { col.addView(it) }
        campoMinKm = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(br(dados.config.minPorKm))
        }.also { col.addView(it) }
        TextView(this).apply {
            text = "Horas por dia (8 ou 10):"; textSize = 15f; setPadding(0, dp(12), 0, dp(2))
        }.also { col.addView(it) }
        campoHoras = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(br(dados.horasDia))
        }.also { col.addView(it) }
        Button(this).apply {
            text = "Salvar"
            setOnClickListener {
                val v = campoMeta.text.toString().replace(',', '.').toDoubleOrNull()
                val km = campoMinKm.text.toString().replace(',', '.').toDoubleOrNull()
                val h = campoHoras.text.toString().replace(',', '.').toDoubleOrNull()
                if (v != null && v > 0) dados.config = dados.config.copy(metaHora = v,
                    minPorKm = km?.takeIf { it >= 0 } ?: dados.config.minPorKm)
                if (h != null && h > 0) dados.horasDia = h
                atualizar()
                Toast.makeText(this@MainActivity, "Salvo", Toast.LENGTH_SHORT).show()
            }
        }.also { col.addView(it) }

        TextView(this).apply {
            text = "Localização e km rodados"; textSize = 17f; setTypeface(null, Typeface.BOLD); setPadding(0, dp(18), 0, dp(2))
        }.also { col.addView(it) }
        TextView(this).apply {
            text = "Registra sua rota a cada 1 min e soma os km rodados. Aparece no painel. Precisa do Link do resumo preenchido abaixo."
            textSize = 12f; setTextColor(Color.parseColor("#666666"))
        }.also { col.addView(it) }
        locStatus = TextView(this).apply { textSize = 14f; setPadding(0, dp(8), 0, dp(4)) }.also { col.addView(it) }
        btnPermLoc = Button(this).apply {
            text = "Permitir localização"
            setOnClickListener {
                requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION), 5)
            }
        }.also { col.addView(it) }
        btnPermBg = Button(this).apply {
            text = "Permitir o tempo todo"
            setOnClickListener {
                if (android.os.Build.VERSION.SDK_INT >= 30)
                    requestPermissions(arrayOf(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION), 6)
            }
        }.also { col.addView(it) }
        locSwitch = Switch(this).apply {
            text = "Ligar localização e km"
            isChecked = dados.locAtiva
            setOnCheckedChangeListener { _, v ->
                if (v) {
                    if (!LocalizacaoService.temPermissao(this@MainActivity)) {
                        Toast.makeText(this@MainActivity, "Permita a localização primeiro", Toast.LENGTH_LONG).show()
                        isChecked = false; return@setOnCheckedChangeListener
                    }
                    if (dados.fbUrl.isBlank()) {
                        Toast.makeText(this@MainActivity, "Preencha o Link do resumo abaixo primeiro", Toast.LENGTH_LONG).show()
                        isChecked = false; return@setOnCheckedChangeListener
                    }
                    dados.locAtiva = true; LocalizacaoService.iniciar(this@MainActivity)
                } else { dados.locAtiva = false; LocalizacaoService.parar(this@MainActivity) }
                atualizar()
            }
        }.also { col.addView(it) }

        TextView(this).apply {
            text = "Link do resumo (opcional)"; textSize = 17f; setTypeface(null, Typeface.BOLD); setPadding(0, dp(18), 0, dp(2))
        }.also { col.addView(it) }
        TextView(this).apply {
            text = "Para ver num link quantas corridas você aceitou e o valor total. Use o mesmo Firebase do mapa."
            textSize = 12f; setTextColor(Color.parseColor("#666666"))
        }.also { col.addView(it) }
        TextView(this).apply { text = "Link do Firebase"; textSize = 14f; setPadding(0, dp(8), 0, dp(2)) }.also { col.addView(it) }
        campoFbUrl = EditText(this).apply { setText(dados.fbUrl); hint = "https://...firebaseio.com" }.also { col.addView(it) }
        TextView(this).apply { text = "Código secreto (o mesmo no link)"; textSize = 14f; setPadding(0, dp(8), 0, dp(2)) }.also { col.addView(it) }
        if (dados.fbCodigo.isBlank()) dados.fbCodigo = "" + (100000..999999).random() + "" + (100000..999999).random()
        campoFbCod = EditText(this).apply { setText(dados.fbCodigo) }.also { col.addView(it) }
        Button(this).apply {
            text = "Salvar link"
            setOnClickListener {
                dados.fbUrl = campoFbUrl.text.toString(); dados.fbCodigo = campoFbCod.text.toString()
                Sync.enviar(dados)
                Toast.makeText(this@MainActivity, "Link salvo. Abra o painel para ver o total.", Toast.LENGTH_LONG).show()
            }
        }.also { col.addView(it) }

        TextView(this).apply {
            text = "\nHoje\n"; textSize = 17f; setTypeface(null, Typeface.BOLD)
        }.also { col.addView(it) }
        hoje = TextView(this).apply { textSize = 15f; setLineSpacing(0f, 1.2f) }.also { col.addView(it) }
        val linha = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnPausar = Button(this).apply {
            setOnClickListener {
                if (dados.emJornada) dados.pausarJornada() else dados.iniciarJornada(); atualizar()
            }
        }
        val btnDesf = Button(this).apply {
            text = "Desfazer última"
            setOnClickListener {
                val ok = dados.desfazerUltima()
                Toast.makeText(this@MainActivity, if (ok) "Última corrida removida" else "Nenhuma corrida hoje", Toast.LENGTH_SHORT).show()
                atualizar()
            }
        }
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        linha.addView(btnPausar, lp); linha.addView(btnDesf, lp)
        col.addView(linha)
        Button(this).apply {
            text = "Zerar contagem (recomeçar)"
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("Zerar a contagem de hoje?")
                    .setMessage("Vai apagar as corridas, a hora e os km de hoje, para você recomeçar.")
                    .setPositiveButton("Zerar") { _, _ -> dados.zerarDia(); Sync.enviar(dados); atualizar(); Toast.makeText(this@MainActivity, "Contagem zerada", Toast.LENGTH_SHORT).show() }
                    .setNegativeButton("Cancelar", null).show()
            }
        }.also { col.addView(it) }
        Button(this).apply {
            text = "Desligar leitor (abrir banco)"
            setOnClickListener {
                if (ativo()) { LeitorService.pedidoDesligar = true; Toast.makeText(this@MainActivity, "Desligando o leitor…", Toast.LENGTH_SHORT).show() }
                else Toast.makeText(this@MainActivity, "O leitor já está desligado", Toast.LENGTH_SHORT).show()
            }
        }.also { col.addView(it) }

        TextView(this).apply {
            text = "\nComo usar\n"; textSize = 17f; setTypeface(null, Typeface.BOLD)
        }.also { col.addView(it) }
        TextView(this).apply {
            text = "1. Toque em \"Ativar o leitor\" e ligue o Corrida Verde na Acessibilidade.\n" +
                "2. Em Configurações > Apps > Corrida Verde > Bateria, escolha \"Sem restrições\".\n" +
                "3. Abra a 99 e fique online.\n\n" +
                "Enquanto a 99 estiver aberta aparece um selo no alto da tela:\n" +
                "• Cinza \"procurando corrida…\": o leitor está vivo e lendo.\n" +
                "• Verde / Vermelho: quando lê uma corrida.\n" +
                "• \"A 99 está bloqueando a leitura\": a 99 não deixa ler aquela tela.\n\n" +
                "Se o selo não aparecer de jeito nenhum na 99, o leitor foi desligado (veja o passo 2) ou precisa ser reativado na Acessibilidade."
            textSize = 14f
        }.also { col.addView(it) }

        setContentView(ScrollView(this).apply { addView(col) })
    }

    private fun ativo(): Boolean {
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val meu = ComponentName(this, LeitorService::class.java).flattenToString()
        return on.split(':').any { it.equals(meu, ignoreCase = true) }
    }

    private fun atualizar() {
        val a = ativo()
        status.text = if (a) "✅ Leitor ligado. Abra a 99 e fique online." else "❌ Leitor desligado. Toque abaixo e ative \"Corrida Verde\"."
        status.setTextColor(Color.parseColor(if (a) "#1B8A3A" else "#C62828"))
        btnAtivar.visibility = if (a) View.GONE else View.VISIBLE

        val c = dados.config
        val horas = dados.horasTrabalhadas
        val media = if (horas > 0.05) dados.total / horas else 0.0
        val h = dados.horaAtual()
        val falta = (h.meta - h.ganho).coerceAtLeast(0.0)
        val hh = horas.toInt(); val mm = ((horas - hh) * 60).toInt()
        hoje.text = buildString {
            append("${h.numero}ª hora: R$ ${br2(h.ganho)} de R$ ${br2(h.meta)}")
            append(if (falta > 0) " • falta R$ ${br2(falta)}" else " • batida ✓")
            append(" • ${h.minutosRestantes.toInt()} min restantes\n")
            val metaDia = c.metaHora * dados.horasDia
            val faltaDia = (metaDia - dados.total).coerceAtLeast(0.0)
            append("Faturado: R$ ${br2(dados.total)} (${dados.corridas} corridas)\n")
            append("Meta do dia (${dados.horasDia.toInt()}h): R$ ${br2(metaDia)} • falta R$ ${br2(faltaDia)}\n")
            append("Tempo: ${hh}h${"%02d".format(mm)} • Média: R$ ${br2(media)}/h")
        }
        btnPausar.text = if (dados.emJornada) "Pausar jornada" else "Iniciar jornada"

        val temLoc = LocalizacaoService.temPermissao(this)
        val temBg = android.os.Build.VERSION.SDK_INT < 30 ||
            checkSelfPermission(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        locStatus.text = (if (temLoc) "✅" else "❌") + " Localização permitida" +
            (if (temLoc && !temBg) " (falta 'o tempo todo')" else "") +
            "\n" + (if (LocalizacaoService.rodando) "📍 Ligada • " else "⏸ Desligada • ") +
            "km hoje: ${br2(dados.kmHoje)}"
        btnPermLoc.visibility = if (temLoc) View.GONE else View.VISIBLE
        btnPermBg.visibility = if (temLoc && !temBg) View.VISIBLE else View.GONE
        if (dados.locAtiva && !LocalizacaoService.rodando && temLoc) try { LocalizacaoService.iniciar(this) } catch (_: Exception) {}
    }

    private fun br2(v: Double) = String.format(Locale("pt", "BR"), "%.2f", v)

    private val relogio = object : Runnable { override fun run() { atualizar(); handler.postDelayed(this, 3000) } }
    override fun onResume() { super.onResume(); handler.post(relogio) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(relogio) }
}
