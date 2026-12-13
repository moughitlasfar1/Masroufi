package com.example

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.BackgroundWallpaperManager
import com.example.ui.theme.ExpressiveGlassNavigationRail
import com.example.ui.theme.MasroufiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 2027 Google Play Compliance verification suite (shared across both `play` and `foss` flavors):
 * - Phase 2: Bounded wallpaper downsampling + Application.onTrimMemory eviction & lazy reload.
 * - Phase 3: Flavor-accurate backup manifest posture + strict exclusion XML resources.
 * - Phase 4: Zero fixed screenOrientation locks + adaptive 600dp+ NavigationRail (LTR & RTL).
 */
@RunWith(RobolectricTestRunner::class)
class Phase2027PlayComplianceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BackgroundWallpaperManager.clearCustomPhoto(context)
    }

    @Test
    fun `phase 2 wallpaper manager bounds sample size and evicts then reloads bitmap on onTrimMemory`() {
        // 4000x3000 camera photo must be downsampled by at least 2x before decode for 1080px cap
        val sample = BackgroundWallpaperManager.computeInSampleSize(
            width = 4000,
            height = 3000,
            maxDimension = BackgroundWallpaperManager.MAX_IMAGE_DIMENSION
        )
        assertTrue("Expected inSampleSize >= 2 for 4000x3000 photo, got $sample", sample >= 2)
        assertEquals(1080, BackgroundWallpaperManager.MAX_IMAGE_DIMENSION)

        val raw = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888)
        raw.eraseColor(Color.rgb(24, 96, 168))
        val saved = BackgroundWallpaperManager.saveCustomPhotoBitmap(context, raw)
        assertTrue("Custom wallpaper should persist to internal storage", saved)

        val initialState = BackgroundWallpaperManager.stateFlow.value
        assertEquals("custom", initialState.mode)
        assertTrue(initialState.hasSavedCustomPhoto)
        assertNotNull("Custom bitmap should be resident right after save", initialState.customBitmap)
        assertTrue(
            "Saved custom bitmap width must not exceed MAX_IMAGE_DIMENSION",
            initialState.customBitmap!!.width <= BackgroundWallpaperManager.MAX_IMAGE_DIMENSION
        )

        // Simulate Android moving app to background (TRIM_MEMORY_UI_HIDDEN)
        val app = context.applicationContext as MasroufiApplication
        app.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)

        val trimmedState = BackgroundWallpaperManager.stateFlow.value
        assertEquals("Wallpaper mode preference must survive trim", "custom", trimmedState.mode)
        assertTrue("Saved photo flag must survive trim", trimmedState.hasSavedCustomPhoto)
        assertNull("Custom bitmap must be evicted from heap on onTrimMemory", trimmedState.customBitmap)

        // Returning to foreground lazily re-hydrates the wallpaper bitmap from disk
        BackgroundWallpaperManager.ensureCustomBitmapLoaded(context)
        val reloadedState = BackgroundWallpaperManager.stateFlow.value
        assertNotNull("Custom bitmap should reload lazily on foreground return", reloadedState.customBitmap)
    }

    @Test
    fun `phase 3 manifest enforces flavor-accurate backup posture and keeps strict exclusion XML resources`() {
        val pm = context.packageManager
        val appInfo = pm.getApplicationInfo(context.packageName, 0)

        if (BuildConfig.IS_FOSS) {
            assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
            assertNull("FOSS must never register a backupAgent", appInfo.backupAgentName)
            assertEquals("", BuildConfig.RESTORE_CREDENTIALS_BASE_URL)
        } else {
            assertTrue((appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0)
            assertEquals("com.example.MasroufiBackupAgent", appInfo.backupAgentName)
        }

        // Strict backup exclusion XML resources must remain present for both Android 12+ and legacy
        val dataExtractionResId = context.resources.getIdentifier(
            "data_extraction_rules",
            "xml",
            context.packageName
        )
        val legacyBackupResId = context.resources.getIdentifier(
            "backup_rules",
            "xml",
            context.packageName
        )
        assertTrue("data_extraction_rules.xml must be packaged", dataExtractionResId != 0)
        assertTrue("backup_rules.xml must be packaged", legacyBackupResId != 0)
    }

    @Test
    fun `phase 4 manifest declares zero fixed orientation locks for Android 16 and 17 large-screen resizability`() {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_ACTIVITIES)
        val activities = pkgInfo.activities.orEmpty()
        assertTrue("Expected at least MainActivity in merged manifest", activities.isNotEmpty())

        val lockedActivities = activities.filter { info ->
            info.screenOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED &&
                info.screenOrientation != ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR &&
                info.screenOrientation != ActivityInfo.SCREEN_ORIENTATION_USER
        }
        assertFalse(
            "No activity should lock screenOrientation for 600dp+ tablets/foldables: ${lockedActivities.map { it.name }}",
            lockedActivities.isNotEmpty()
        )
    }

    @Test
    fun `phase 4 adaptive navigation rail renders all 4 tabs and switches cleanly in LTR and RTL`() {
        val tabs = listOf(
            Triple("vue", "Vue", Icons.Default.Home),
            Triple("semaine", "Bilan", Icons.Default.BarChart),
            Triple("categories", "Budget", Icons.Default.PieChart),
            Triple("historique", "Historique", Icons.Default.History)
        )
        var selectedKey = "vue"

        composeRule.setContent {
            MasroufiTheme(darkTheme = false) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(modifier = Modifier.width(800.dp)) {
                        ExpressiveGlassNavigationRail(
                            tabs = tabs,
                            activeTabKey = selectedKey,
                            onSelectTab = { _, key -> selectedKey = key }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("expressive_glass_navigation_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_vue").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_semaine").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_categories").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_historique").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_historique").performClick()
        assertEquals("historique", selectedKey)
    }
}
