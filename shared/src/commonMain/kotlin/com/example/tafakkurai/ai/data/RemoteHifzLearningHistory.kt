package com.example.tafakkurai.ai.data

import com.example.tafakkurai.ai.domain.LocalLearningKind
import com.example.tafakkurai.ai.domain.LocalLearningObservation
import com.example.tafakkurai.ai.domain.LocalLearningScope
import com.example.tafakkurai.ai.domain.LocalRecallTrainer
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.sync.RemoteHifzReviewProjector

/** Existing API facts become evidence without creating a competing card/review store. */
internal fun mergeRemoteHifzHistory(
    db: TafakkurDb,
    native: LocalLearningHistory,
    ownerId: String,
    at: Long,
): LocalLearningHistory {
    val events = db.localLearningQueries.selectRemoteHifzEvidence(ownerId, at) {
        id, userId, type, entityId, occurredAt, source, schemaVersion, properties ->
        RemoteHifzReviewProjector.Event(id, userId, type, entityId, occurredAt, source, schemaVersion, properties)
    }.executeAsList()
    val reviews = RemoteHifzReviewProjector.project(events, ownerId, at)
    if (reviews.isEmpty()) return native
    val nativeIdentities = native.observations.filter { it.kind == LocalLearningKind.HIFZ }
        .mapTo(hashSetOf()) { Triple(it.sourceId, it.itemId, it.occurredAt) }
    val extra = reviews.filter { Triple(it.surah.toString(), it.ayah.toString(), it.occurredAt) !in nativeIdentities }
        .map { LocalLearningObservation(it.id, LocalLearningKind.HIFZ, it.surah.toString(), it.ayah.toString(),
            it.occurredAt, if (it.rating >= 2) 1.0 else 0.0) }
    val sources = native.sources.associateByTo(linkedMapOf()) { it.key }
    for ((surah, grades) in reviews.groupBy { it.surah }) {
        val key = "HIFZ:$surah"
        val existing = sources[key]
        val nativeItems = existing?.scope?.itemIds.orEmpty().toSet()
        // A native card owns its current schedule. For event-only references use the
        // latest recorded API schedule, never the last event received over the network.
        val eventOnly = grades.filter { it.ayah.toString() !in nativeItems }
            .groupBy { it.ayah }.values.map { it.maxWith(compareBy({ row -> row.occurredAt }, { row -> row.id })) }
        val active = eventOnly.filter { it.state != 0 }
        sources[key] = LocalLearningSource(
            scope = LocalLearningScope(LocalLearningKind.HIFZ, surah.toString(),
                (nativeItems + grades.map { it.ayah.toString() }).sortedBy { it.toInt() }, surahNumber = surah),
            dueItemCount = (existing?.dueItemCount ?: 0) + active.count { it.due <= at },
            nextReviewAt = listOfNotNull(existing?.nextReviewAt, active.minOfOrNull { it.due }).minOrNull(),
        )
    }
    return LocalLearningHistory(sources.values.sortedWith(compareBy({ it.scope.kind.name }, { it.scope.sourceId })),
        LocalRecallTrainer.clean(native.observations + extra))
}
