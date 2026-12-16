package com.memodeck.flashcards.util

import java.util.Calendar

object TimeUtils {
    fun startOfDay(ts: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun addDays(ts: Long, days: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        c.add(Calendar.DAY_OF_YEAR, days)
        return c.timeInMillis
    }

    fun endOfDay(ts: Long): Long = addDays(startOfDay(ts), 1) - 1
}
