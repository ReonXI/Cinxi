package com.sosauce.cinnamon.core.repository

import android.content.Context
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.mutableStateOf
import com.sosauce.cinnamon.core.utils.HomeCountry
import kotlinx.coroutines.*

object SimCountry {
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
            country.value = withContext(Dispatchers.IO) { runCatching { resolve(app) }.getOrDefault("") }
        }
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
