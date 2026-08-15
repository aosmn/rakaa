package com.rakaa.wear.debug

enum class Wrist { LEFT, RIGHT }

enum class StrapFit { SNUG, LOOSE }

data class TraceMetadata(
    val wrist: Wrist,
    val strapFit: StrapFit,
)
