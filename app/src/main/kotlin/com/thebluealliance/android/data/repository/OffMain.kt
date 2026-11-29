package com.thebluealliance.android.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/**
 * Maps Room rows to domain models on Default instead of the collector's thread, which is main for
 * every `stateIn(viewModelScope)`. Room re-queries on any write to an observed table, so equal
 * results are dropped before they reach the UI.
 */
internal fun <T> Flow<T>.mappedOffMain(): Flow<T> =
    distinctUntilChanged().flowOn(Dispatchers.Default)
