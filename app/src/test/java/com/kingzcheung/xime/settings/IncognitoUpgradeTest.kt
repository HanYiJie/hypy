package com.kingzcheung.xime.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class IncognitoUpgradeTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun manualIncognitoIsRetired() {
        // 自用裁剪：无痕模式入口已下线，读写恒为关。
        SettingsPreferences.getPrefsPublic(app).edit().putBoolean(SettingsPreferences.KEY_INCOGNITO, true).apply()
        assertFalse(SettingsPreferences.isIncognito(app))
        SettingsPreferences.setIncognito(app, true)
        assertFalse(SettingsPreferences.isIncognito(app))
        SettingsPreferences.initializeIncognitoForVersion(app, 100)
        assertFalse(SettingsPreferences.isIncognito(app))
    }
}
