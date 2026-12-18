package br.com.corridaverde

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper

/**
 * Pega a localização a cada ~1 minuto, soma os km rodados e envia para o Firebase.
 * Android exige uma notificação fixa quando o GPS roda em segundo plano.
 */
class LocalizacaoService : Service(), LocationListener {

    companion object {
        @Volatile var rodando = false
        private const val CANAL = "localizacao"
        private const val ID = 11
        fun iniciar(ctx: Context) {
            val i = Intent(ctx, LocalizacaoService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
        fun parar(ctx: Context) { ctx.stopService(Intent(ctx, LocalizacaoService::class.java)) }
        fun temPermissao(ctx: Context) =
            ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private lateinit var dados: Dados
    private lateinit var lm: LocationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        dados = Dados(this)
        lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel(CANAL, "Localização", NotificationManager.IMPORTANCE_MIN))
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notif = Notification.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Corrida Verde — localização ligada")
            .setContentText("Registrando sua rota e os km rodados.")
            .setContentIntent(abrir).setOngoing(true)
            .setPriority(Notification.PRIORITY_MIN)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(ID, notif)
        iniciarGps()
        rodando = true
    }

    private fun iniciarGps() {
        if (!temPermissao(this)) return
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 60_000L, 20f, this, Looper.getMainLooper())
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 60_000L, 20f, this, Looper.getMainLooper())
        } catch (_: SecurityException) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onDestroy() { rodando = false; try { lm.removeUpdates(this) } catch (_: Exception) {}; super.onDestroy() }

    override fun onLocationChanged(loc: Location) {
        // soma a distância desde o último ponto
        if (dados.temUltima) {
            val ant = Location("").apply { latitude = dados.ultLat; longitude = dados.ultLng }
            dados.somarKm(loc.distanceTo(ant))
        }
        dados.ultLat = loc.latitude; dados.ultLng = loc.longitude
        Sync.enviarLocal(dados, loc.latitude, loc.longitude)
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}
}
