package dev.wristbridge.health

import android.content.Context
import androidx.concurrent.futures.await
import androidx.health.services.client.HealthServices

/** Which passive data types this watch supports; decides whether active calories can be synced. */
suspend fun passiveDataTypes(context: Context): List<String> = runCatching {
    HealthServices.getClient(context).passiveMonitoringClient.getCapabilitiesAsync().await()
        .supportedDataTypesPassiveMonitoring.map { it.name }.sorted()
}.getOrElse { listOf("error: ${it.message}") }
