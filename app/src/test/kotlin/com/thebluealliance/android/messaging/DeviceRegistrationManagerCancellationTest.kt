package com.thebluealliance.android.messaging

import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import com.thebluealliance.android.data.remote.ClientApi
import com.thebluealliance.android.data.repository.AuthRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import sun.misc.Unsafe

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceRegistrationManagerCancellationTest {
    private val clientApi: ClientApi = mockk()
    private val authRepository: AuthRepository = mockk()
    private val sharedPreferences: SharedPreferences = mockk(relaxed = true)
    private val workManager: WorkManager = mockk(relaxed = true)
    private val manager =
        DeviceRegistrationManager(clientApi, authRepository, sharedPreferences, workManager)

    @BeforeEach
    fun setUp() {
        // The JVM's stub android.jar leaves Build.MODEL null, which the request DTO rejects.
        setBuildModel("Pixel")
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
        every { authRepository.isSignedIn() } returns true
        every { sharedPreferences.getString("device_uuid", null) } returns "uuid"
        coEvery { clientApi.registerDevice(any()) } coAnswers { awaitCancellation() }
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun `cancelling an in-flight registration does not schedule a retry`() =
        runTest {
            val job = launch { manager.onNewToken("token") }
            runCurrent()
            coVerify(exactly = 1) { clientApi.registerDevice(any()) }
            job.cancel()
            job.join()
            verify(
                exactly = 0,
            ) { workManager.enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>()) }
        }

    @Test
    fun `cancelling an in-flight registration stops the caller`() =
        runTest {
            var continuedAfterCancel = false
            val job =
                launch {
                    manager.onNewToken("token")
                    continuedAfterCancel = true
                }
            runCurrent()
            job.cancel()
            job.join()
            assertFalse(continuedAfterCancel)
        }

    private fun setBuildModel(model: String) {
        val field = Build::class.java.getField("MODEL")
        val unsafe =
            Unsafe::class.java
                .getDeclaredField("theUnsafe")
                .apply { isAccessible = true }
                .get(null) as Unsafe
        unsafe.putObject(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field), model)
    }
}
