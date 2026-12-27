package com.pzverkov.socialapp.core.domain

import com.pzverkov.socialapp.core.model.ErrorType

sealed interface NetworkResult<out T> {
    /** [offline] marks data saved by an earlier run, served because the backend did not answer. */
    data class Success<T>(val data: T, val offline: Boolean = false) : NetworkResult<T>
    data class Error(val type: ErrorType) : NetworkResult<Nothing>
}
