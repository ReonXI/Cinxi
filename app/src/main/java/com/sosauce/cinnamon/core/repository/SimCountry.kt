package com.sosauce.cinnamon.core.repository

import android.content.Context
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.mutableStateOf
import com.sosauce.cinnamon.core.utils.HomeCountry
import kotlinx.coroutines.*

object SimCountry {
    internal val emergencyLines = mutableStateOf(emptySet<String>())
    private val country = mutableStateOf("")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refresh: Job? = null

    suspend fun awaitReady() {
        while (true) {
            val job = refresh ?: return
            job.join()
            if (job === refresh) return
        }
    }

    fun update(context: Context) {
        val app = context.applicationContext
        HomeCountry.read = { country.value }
        refresh?.cancel()
        refresh = scope.launch {
            emergencyLines.value = emptySet()
            country.value = withContext(Dispatchers.IO) { runCatching { resolve(app) }.getOrDefault("") }
            emergencyLines.value = withContext(Dispatchers.IO) { localEmergencyNumbers(app) }
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun localEmergencyNumbers(context: Context): Set<String> {
        if (android.os.Build.VERSION.SDK_INT < 29) return emptySet()
        return runCatching {
            val manager = context.getSystemService(TelephonyManager::class.java) ?: return emptySet()
            manager.emergencyNumberList.values.flatten().map { it.number }
                .filter { it.length in 2..6 && it.all(Char::isDigit) }.toSet()
        }.getOrDefault(emptySet())
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun resolve(context: Context): String {
        val manager = context.getSystemService(TelephonyManager::class.java) ?: return ""
        val active = runCatching {
            context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
        }.getOrDefault(emptyList())
        fun iso(id: Int): String? {
            if (id < 0 || id == Int.MAX_VALUE) return null
            return active.firstOrNull { it.subscriptionId == id }?.countryIso?.takeIf { it.isNotBlank() }
                ?: runCatching { manager.createForSubscriptionId(id).simCountryIso }.getOrNull()
        }
        return HomeCountry.choose(
            runCatching { iso(SubscriptionManager.getDefaultVoiceSubscriptionId()) }.getOrNull(),
            runCatching { iso(SubscriptionManager.getDefaultSmsSubscriptionId()) }.getOrNull(),
            active.map { it.countryIso.orEmpty() },
            runCatching { manager.simCountryIso }.getOrNull()
        )
    }
}
