package com.example.tafakkurai.learning.domain

data class StudyProgress(
    val kind: StudyKind,
    val categoryId: String,
    val startedAt: Long,
    val completedItemIds: Set<String>,
    val reviewedToday: Set<String> = emptySet(),
) {
    val key: String get() = "${kind.id}:$categoryId"
}

/** Commands keep identity and civil time stable if a failed write is retried. */
data class StudyCommand(
    val id: String,
    val occurredAt: Long,
    val localDate: String,
    val timezone: String,
)

interface IslamicStudyRepository {
    val revision: Int
    val progress: Map<String, StudyProgress>
    val loadFailed: Boolean
    fun refresh(localDate: String)
    fun start(category: StudyCategory, command: StudyCommand): Boolean
    fun review(category: StudyCategory, itemId: String, learned: Boolean, command: StudyCommand): Boolean
}
