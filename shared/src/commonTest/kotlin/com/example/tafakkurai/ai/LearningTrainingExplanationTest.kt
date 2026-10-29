package com.example.tafakkurai.ai

import com.example.tafakkurai.ai.data.describeLearning
import com.example.tafakkurai.ai.domain.LocalLearningSnapshot
import com.example.tafakkurai.ai.domain.LocalRecallTrainer
import com.example.tafakkurai.ai.domain.LocalTrainingStatus
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LearningTrainingExplanationTest {
    @Test
    fun insufficientHistoryExplainsActualCountAndRequiredResultsInEveryLanguage() {
        for (language in Language.entries) {
            val strings = Strings.of(language)
            val answer = describeLearning(LocalLearningSnapshot(LocalTrainingStatus.INSUFFICIENT_DATA, sampleCount = 5), strings)
            assertTrue(answer.contains(strings.format("ai.training.samples", 5, LocalRecallTrainer.MINIMUM_SAMPLES)))
            assertTrue(answer.contains(strings.format("ai.training.remaining", LocalRecallTrainer.MINIMUM_SAMPLES - 5)))
            assertFalse(answer.contains("{0}"))
        }
    }

    @Test
    fun storageErrorDoesNotClaimThereAreZeroAvailableResults() {
        val strings = Strings.of(Language.ENGLISH)
        val answer = describeLearning(LocalLearningSnapshot(LocalTrainingStatus.ERROR), strings)
        assertTrue(answer.contains(strings["ai.training.error"]))
        assertFalse(answer.contains(strings.format("ai.training.samples", 0, LocalRecallTrainer.MINIMUM_SAMPLES)))
        assertFalse(answer.contains(strings["ai.learning.empty"]))
    }
}
