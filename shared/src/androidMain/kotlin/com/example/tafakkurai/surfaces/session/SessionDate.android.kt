package com.example.tafakkurai.surfaces.session

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.LocalDate
import java.time.LocalTime

actual fun surfaceSessionLocalDate(epochMs: Long, timezone: String): String =
    Instant.ofEpochMilli(epochMs).atZone(runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneOffset.UTC))
        .toLocalDate().toString()

actual fun surfaceSessionDayTime(dayOffset: Int, minutes: Int): Long =
    LocalDate.now().plusDays(dayOffset.toLong()).atTime(LocalTime.of(minutes / 60, minutes % 60))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
