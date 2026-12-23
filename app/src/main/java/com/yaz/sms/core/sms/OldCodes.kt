package com.yaz.sms.core.sms

import com.yaz.sms.data.settings.SettingsStore
import com.yaz.sms.data.settings.TrashStore
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable

/**
 * How long code messages stay before they go to the Trash. ClearSMS's policy (Apache-2.0), NEVER by default.
 * https://raw.githubusercontent.com/itsluminous/ClearSMS/main/app/src/main/kotlin/app/clearsms/domain/model/OtpAutoDeletePolicy.kt#OtpAutoDeletePolicy
 */
@Serializable
enum class OtpAutoDeletePolicy(val label: String) {
    NEVER("Never"),
    HOURS_24("24 hours"),
    DAYS_3("3 days"),
    DAYS_7("7 days"),
    MONTH_1("1 month"),
    MONTHS_3("3 months"),
}

/**
 * ClearSMS's OtpAutoDeleteWorker (Apache-2.0), run as the app opens and as an SMS arrives: no worker, no alarm.
 * "Delete" here is the app's Trash, never for good. messagesOlderThan answers thread id to the date of its newest
 * message (Messages.messagesOlderThan). A conversation restored by hand is not moved again until a new message comes.
 * https://raw.githubusercontent.com/itsluminous/ClearSMS/main/app/src/main/kotlin/app/clearsms/work/OtpAutoDeleteWorker.kt#doWork
 */
class OtpAutoDeleteWorker(
    private val messagesOlderThan: (cutoffMs: Long) -> Map<Long, Long>,
    private val messageDao: TrashStore,
    private val settingsRepository: SettingsStore,
) {
    fun doWork(nowMs: Long = System.currentTimeMillis()) {
        val policy = settingsRepository.current.otpAutoDeletePolicy
        val cutoff = cutoffFor(policy, nowMs) ?: return
        val moved = settingsRepository.current.oldCodesMoved
        val stale = messagesOlderThan(cutoff)
            .filter { (thread, date) -> moved[thread] != date && (messageDao.items.value[thread]?.cutoff ?: -1L) < date }
        if (stale.isNotEmpty()) {
            messageDao.trash(stale, nowMs)
            settingsRepository.update { it.copy(oldCodesMoved = it.oldCodesMoved + stale) }
        }
    }

    companion object {
        /**
         * Timestamp before which OTP messages should be deleted, or null when the policy is NEVER.
         * https://raw.githubusercontent.com/itsluminous/ClearSMS/main/app/src/main/kotlin/app/clearsms/work/OtpAutoDeleteWorker.kt#cutoffFor
         */
        fun cutoffFor(
            policy: OtpAutoDeletePolicy,
            nowMs: Long,
        ): Long? =
            when (policy) {
                OtpAutoDeletePolicy.NEVER -> null
                OtpAutoDeletePolicy.HOURS_24 -> nowMs - TimeUnit.HOURS.toMillis(24)
                OtpAutoDeletePolicy.DAYS_3 -> nowMs - TimeUnit.DAYS.toMillis(3)
                OtpAutoDeletePolicy.DAYS_7 -> nowMs - TimeUnit.DAYS.toMillis(7)
                OtpAutoDeletePolicy.MONTH_1 -> nowMs - TimeUnit.DAYS.toMillis(30)
                OtpAutoDeletePolicy.MONTHS_3 -> nowMs - TimeUnit.DAYS.toMillis(90)
            }
    }
}
