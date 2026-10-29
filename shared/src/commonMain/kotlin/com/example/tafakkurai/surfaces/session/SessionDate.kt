package com.example.tafakkurai.surfaces.session

/** Interpret the actual completion instant in the session's named timezone, including DST. */
expect fun surfaceSessionLocalDate(epochMs: Long, timezone: String): String

/** Calendar day arithmetic in the device timezone, including short/long DST days. */
expect fun surfaceSessionDayTime(dayOffset: Int, minutes: Int): Long
