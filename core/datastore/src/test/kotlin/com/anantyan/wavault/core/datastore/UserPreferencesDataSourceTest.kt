package com.anantyan.wavault.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.anantyan.wavault.core.model.MAX_FONT_SCALE
import com.anantyan.wavault.core.model.MIN_FONT_SCALE
import com.anantyan.wavault.core.model.ThemeMode
import com.anantyan.wavault.core.model.UserPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class UserPreferencesDataSourceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun preferences_defaultsAndUpdatesPersistCorrectly() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "wavault_test.preferences_pb") },
        )
        val source = UserPreferencesDataSource(dataStore)

        assertEquals(UserPreferences(), source.preferences.first())

        source.setThemeMode(ThemeMode.DARK)
        source.setDynamicColor(true)
        source.setFontScale(1.15f)
        source.setBiometricLockEnabled(true)
        source.setOwnerIdentity(" +62 812-3456-7890 ", " Arya ")

        val updated = source.preferences.first()
        assertEquals(ThemeMode.DARK, updated.themeMode)
        assertEquals(true, updated.dynamicColor)
        assertEquals(1.15f, updated.fontScale, 0.001f)
        assertEquals(true, updated.biometricLockEnabled)
        assertEquals("+62 812-3456-7890", updated.ownerPhoneNumber)
        assertEquals("Arya", updated.ownerDisplayName)
    }

    @Test
    fun setFontScale_clampsWithinAllowedRange() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.newFolder(), "wavault_clamp.preferences_pb") },
        )
        val source = UserPreferencesDataSource(dataStore)

        source.setFontScale(0.40f)
        assertEquals(MIN_FONT_SCALE, source.preferences.first().fontScale, 0.001f)

        source.setFontScale(2.50f)
        assertEquals(MAX_FONT_SCALE, source.preferences.first().fontScale, 0.001f)
    }
}
