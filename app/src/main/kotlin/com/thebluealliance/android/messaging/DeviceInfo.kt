package com.thebluealliance.android.messaging

import android.os.Build
import javax.inject.Inject

/** Device details sent with push registration, injectable so JVM tests can supply them. */
class DeviceInfo
    @Inject
    constructor() {
        val model: String get() = Build.MODEL
    }
