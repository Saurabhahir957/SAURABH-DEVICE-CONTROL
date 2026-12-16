package com.saurabh.sdc

import android.app.Application
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper

/** Replaces SdcApp in screenshot tests: plain preferences instead of the Android Keystore. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.initWith(getSharedPreferences("sdc_test", MODE_PRIVATE))
        WorkManagerTestInitHelper.initializeTestWorkManager(this, Configuration.Builder().build())
    }
}
