package dev.wristbridge.health

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.concurrent.futures.await
import dev.wristbridge.pairing.SetupPermissions
import androidx.health.services.client.HealthServices
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.PassiveListenerConfig
import java.time.Instant

/** Receives batched passive readings from Health Services, even while the app isn't running. */
class PassiveCollector : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        val store = HealthStore.get(this)
        val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
        dataPoints.getData(DataType.STEPS).forEach {
            store.insert(HealthSample.STEPS, it.getStartInstant(boot).toEpochMilli(), it.getEndInstant(boot).toEpochMilli(), it.value.toDouble())
        }
        dataPoints.getData(DataType.DISTANCE).forEach {
            store.insert(HealthSample.DISTANCE, it.getStartInstant(boot).toEpochMilli(), it.getEndInstant(boot).toEpochMilli(), it.value)
        }
        dataPoints.getData(DataType.FLOORS).forEach {
            store.insert(HealthSample.FLOORS, it.getStartInstant(boot).toEpochMilli(), it.getEndInstant(boot).toEpochMilli(), it.value)
        }
        dataPoints.getData(DataType.HEART_RATE_BPM).forEach {
            val t = it.getTimeInstant(boot).toEpochMilli()
            store.insert(HealthSample.HEART_RATE, t, t, it.value)
        }
    }

    companion object {
        fun hasPermissions(context: Context) = SetupPermissions.nextStep { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } == null

        /** Idempotent: re-registering replaces the previous registration. */
        suspend fun register(context: Context) {
            if (!hasPermissions(context)) return
            val config = PassiveListenerConfig.builder()
                .setDataTypes(setOf(DataType.STEPS, DataType.DISTANCE, DataType.FLOORS, DataType.HEART_RATE_BPM))
                .build()
            runCatching {
                HealthServices.getClient(context).passiveMonitoringClient
                    .setPassiveListenerServiceAsync(PassiveCollector::class.java, config).await()
            }.onFailure { Log.w("PassiveCollector", "register failed", it) }
        }
    }
}
