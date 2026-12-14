package com.thebluealliance.android.data.repository

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic

// The JVM class holding Room's top-level RoomDatabase extensions, withTransaction among them.
@PublishedApi
internal const val ROOM_DATABASE_KT = "androidx.room.RoomDatabaseKt"

/**
 * A relaxed mock database whose `withTransaction { }` runs its block inline, on the caller's
 * coroutine.
 *
 * Room's real `withTransaction` needs a working database. On a mock it hops to the transaction
 * executor and depends on how mockk fakes Room's internals, which hung forever under mockk 1.14.13
 * (#1783). Call [unmockInlineTransactions] after each test.
 */
inline fun <reified T : RoomDatabase> mockDatabaseWithInlineTransactions(): T {
    mockkStatic(ROOM_DATABASE_KT)
    val db = mockk<T>(relaxed = true)
    coEvery { db.withTransaction(any<suspend () -> Any?>()) } coAnswers {
        secondArg<suspend () -> Any?>().invoke()
    }
    return db
}

fun unmockInlineTransactions() = unmockkStatic(ROOM_DATABASE_KT)
