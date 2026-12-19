package com.pethealth.passport.data.local.model

data class ReactionSummary(
    val counts: Map<Long, Int> = emptyMap(),
    val reactedIds: Set<Long> = emptySet()
)
