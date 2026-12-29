package com.thekalpeshpawar.documentscanner.core.model

import com.thekalpeshpawar.documentscanner.core.common.Error
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.model.geometry.NormalizedPoint
import kotlin.time.Instant

fun <T> Result<T, Error>.successValue(): T = (this as? Result.Success)?.data ?: error("expected success but was $this")

fun <E : Error> Result<*, E>.errorValue(): E = (this as? Result.Error)?.error ?: error("expected error but was $this")

fun p(x: Float, y: Float) = NormalizedPoint(x, y)

val T0: Instant = Instant.fromEpochMilliseconds(1_766_400_000_000)
val T1: Instant = Instant.fromEpochMilliseconds(1_766_400_060_000)
