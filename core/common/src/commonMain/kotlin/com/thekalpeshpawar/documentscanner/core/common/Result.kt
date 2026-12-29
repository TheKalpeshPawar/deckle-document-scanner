package com.thekalpeshpawar.documentscanner.core.common

/** Marker for every typed failure an operation can return. */
interface Error

/** Outcome of an operation: either [Success] with data or [Error] with a typed failure. */
sealed interface Result<out D, out E : com.thekalpeshpawar.documentscanner.core.common.Error> {
    /** A successful outcome carrying [data]. */
    data class Success<out D>(val data: D) : Result<D, Nothing>

    /** A failed outcome carrying [error]. */
    data class Error<out E : com.thekalpeshpawar.documentscanner.core.common.Error>(val error: E) : Result<Nothing, E>
}

/** A [Result] that carries no data on success. */
typealias EmptyResult<E> = Result<Unit, E>

/** Transforms the success value, keeping the error unchanged. */
inline fun <T, E : Error, R> Result<T, E>.map(map: (T) -> R): Result<R, E> =
    when (this) {
        is Result.Error -> Result.Error(error)
        is Result.Success -> Result.Success(map(data))
    }

/** Runs [action] on the success value and returns the same result. */
inline fun <T, E : Error> Result<T, E>.onSuccess(action: (T) -> Unit): Result<T, E> {
    if (this is Result.Success) action(data)
    return this
}

/** Runs [action] on the error and returns the same result. */
inline fun <T, E : Error> Result<T, E>.onFailure(action: (E) -> Unit): Result<T, E> {
    if (this is Result.Error) action(error)
    return this
}

/** Drops the success value. */
fun <T, E : Error> Result<T, E>.asEmptyResult(): EmptyResult<E> = map { }

/** The success value, or null on failure. */
fun <T, E : Error> Result<T, E>.getOrNull(): T? = (this as? Result.Success)?.data
