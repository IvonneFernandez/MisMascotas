package com.example.mascotas

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Notification
import android.content.Context
import android.content.Intent
import androidx.work.*
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

private const val CANAL = "pipetas"

/** Programa y cancela los avisos. WorkManager los conserva aunque se cierre la app o se reinicie el celular. */
object Recordatorios {
    private fun nombre(registroId: Long) = "pipeta_reg_$registroId"
    private fun tag(petId: Long) = "pipeta_pet_$petId"

    /** Aviso a las 9:00 de la fecha en que se cumple un mes desde la colocación. */
    fun programarPipeta(ctx: Context, petId: Long, registroId: Long, fecha: LocalDate) {
        val aviso = fecha.plusMonths(1).atTime(9, 0).atZone(ZoneId.systemDefault())
        val demora = Duration.between(ZonedDateTime.now(), aviso)
        // Si el mes ya se cumplió, el aviso sale enseguida
        val demoraMs = maxOf(0L, demora.toMillis())

        val pedido = OneTimeWorkRequestBuilder<RecordatorioPipetaWorker>()
            .setInitialDelay(demoraMs, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("petId" to petId, "registroId" to registroId))
            .addTag(tag(petId))
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(nombre(registroId), ExistingWorkPolicy.REPLACE, pedido)
    }

    fun cancelar(ctx: Context, registroId: Long) {
        WorkManager.getInstance(ctx).cancelUniqueWork(nombre(registroId))
    }

    fun cancelarDeMascota(ctx: Context, petId: Long) {
        WorkManager.getInstance(ctx).cancelAllWorkByTag(tag(petId))
    }
}

class RecordatorioPipetaWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val dao = AppDatabase.get(applicationContext).petDao()
        val pet = dao.mascotaUna(inputData.getLong("petId", -1)) ?: return Result.success()
        if (dao.registroPorId(inputData.getLong("registroId", -1)) == null) return Result.success()

        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Recordatorio de pipetas", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val abrirApp = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notificacion = Notification.Builder(applicationContext, CANAL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Pipeta de ${pet.nombre}")
            .setContentText("Ya pasó un mes, acordate de comprarle una pipeta y ponerle!!")
            .setContentIntent(abrirApp)
            .setAutoCancel(true)
            .build()
        nm.notify(inputData.getLong("registroId", 0).toInt(), notificacion)
        return Result.success()
    }
}