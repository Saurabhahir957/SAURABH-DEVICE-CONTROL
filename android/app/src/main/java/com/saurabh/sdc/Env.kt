package com.saurabh.sdc

/** Runtime API base URL. Defaults to the build setting; screenshot tests point it at a local sample server. */
object Env {
    @Volatile var apiUrl: String = BuildConfig.API_URL
}
