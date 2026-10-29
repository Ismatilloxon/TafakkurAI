package com.example.tafakkurai.ai.domain

data class LocalActivityCount(val feature: String, val count: Long, val fromDate: String, val toDate: String)

/** Aggregate recorded facts only; no journal text, amounts, health measurements or private source content. */
interface LocalActivityContext {
    fun counts(): List<LocalActivityCount>
}
