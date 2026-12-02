package com.reputationtenability.scanner.data

import android.content.Context
import android.provider.CallLog

/** A recent call from the phone's own call history, used only to pre-fill a log entry. */
data class PhoneCall(val number: String?, val cachedName: String?, val timeMillis: Long, val outgoing: Boolean, val durationSec: Long)

/** Reads the last calls from the device (needs READ_CALL_LOG, asked for only when the user taps Import). */
fun recentPhoneCalls(context: Context, limit: Int = 40): List<PhoneCall> {
    val projection = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.DURATION)
    val out = mutableListOf<PhoneCall>()
    context.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC")?.use { c ->
        while (c.moveToNext() && out.size < limit) {
            val type = c.getInt(3)
            if (type != CallLog.Calls.INCOMING_TYPE && type != CallLog.Calls.OUTGOING_TYPE && type != CallLog.Calls.MISSED_TYPE) continue
            out += PhoneCall(
                number = c.getString(0)?.takeIf { it.isNotBlank() },
                cachedName = c.getString(1)?.takeIf { it.isNotBlank() },
                timeMillis = c.getLong(2),
                outgoing = type == CallLog.Calls.OUTGOING_TYPE,
                durationSec = c.getLong(4)
            )
        }
    }
    return out
}
