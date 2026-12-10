/*
 * Copyright (C) 2025-2026 MixTube | A-EDev
 *
 * This file is part of MixTube (https://github.com/GayanChinthaka/MixTube).
 *
 * This recommendation algorithm (MixTubeNeuroEngine) is the intellectual property
 * of the Flow project. Any use of this code in other projects must
 * explicitly credit "Flow Android Client" and link back to the original repository.
 */

package com.pokerlanka.mixtube.data.recommendation

import kotlinx.serialization.json.JsonElement

/** Everything a rank pass reads besides its candidates, as a Home snapshot stores it. */
internal data class NeuroDiagnosticState(
    val brain: JsonElement,
    val categories: NeuroCategoryStore.CategoryIndex,
    val coWatch: NeuroCoWatchStore.CoWatchIndex,
)
