/*
 * Copyright (C) 2025-2026 MixTube | A-EDev
 *
 * This file is part of MixTube (https://github.com/GayanChinthaka/MixTube).
 */

package com.pokerlanka.mixtube.data.recommendation

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.data.recommendation.eval.NeuroLearningBenchmark
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Picks are keyed the way titles key them, so Your taste can show and undo them (#907). */
class NeuroPicksTest {
    @Test
    fun `onboarding picks are keys titles produce, spelled as chosen, and not linked to each other`() =
        runBlocking<Unit> {
            val engine = NeuroLearningBenchmark.engine()
            engine.completeOnboarding(setOf("Machine Learning", "Lo-Fi", "Cooking"))
            val brain = engine.getBrainSnapshot()
            engine.shutdown()

            assertThat(brain.globalVector.topics.keys).containsAtLeast("machine learn", "lofi")
            assertThat(NeuroDisplayForms.label(brain.displayForms, "lofi")).isEqualTo("Lo-Fi")
            assertThat(brain.topicAffinities).isEmpty()
        }

    @Test
    fun `picks made before spellings were kept read as chosen`() =
        runBlocking<Unit> {
            val engine = NeuroLearningBenchmark.engine(UserBrain(preferredTopics = setOf("R&B", "K-Pop", "Guitar", "Call of Duty")))
            val forms = engine.getBrainSnapshot().displayForms
            engine.shutdown()

            assertThat(listOf("rnb", "kpop", "guitar", "call of duty").map { NeuroDisplayForms.label(forms, it) })
                .containsExactly("R&B", "K-Pop", "Guitar", "Call of Duty")
        }
}
