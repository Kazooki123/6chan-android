package com.sixchan.client

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point. Enables Hilt dependency injection everywhere.
 */
@HiltAndroidApp
class SixChanApp : Application()
