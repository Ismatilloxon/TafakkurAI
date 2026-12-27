package com.example.tafakkurai

/** Product capability policy, shared by both mobile hosts. Public content is separate from user-data APIs. */
object LocalOnlyMode {
    /** Authentication and backend sync are part of the shipped app flow. */
    const val enabled = false // TEMP: restored by screenshot run, revert to the TEMP-LOCAL-CHECK line after
}
