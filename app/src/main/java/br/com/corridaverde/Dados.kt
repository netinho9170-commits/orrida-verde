package br.com.corridaverde

import android.content.Context

/** Guarda só a configuração (meta por hora). Simples e leve. */
class Dados(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("corrida_verde", Context.MODE_PRIVATE)

    var config: Config
        get() = Config(
            metaHora = p.getFloat("metaHora", 18f).toDouble(),
            velocidadeMedia = p.getFloat("velocidadeMedia", 25f).toDouble(),
            minutosExtras = p.getFloat("minutosExtras", 2f).toDouble()
        )
        set(c) { p.edit()
            .putFloat("metaHora", c.metaHora.toFloat())
            .putFloat("velocidadeMedia", c.velocidadeMedia.toFloat())
            .putFloat("minutosExtras", c.minutosExtras.toFloat())
            .apply() }
}
