// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Splash-screen wiring contract (HuntingDog P6 template, three layers).
 *
 * Guards the manifest <-> theme <-> drawable chain that aapt alone cannot
 * judge: the activity must launch on the branded launcher theme, the
 * launcher theme must inherit the system splash and point its
 * windowBackground at the branded layer-list, the system splash (Layer 2)
 * must keep its animated compass icon and post-splash theme, and the launch
 * background (Layer 1) must be topography + emblem on the dark charcoal —
 * never a plain white/black frame, never an indefinite animation.
 *
 * Parses the source XML directly (no Robolectric, no Android runtime).
 * Resolves the app module by walking up from the working directory until
 * src/main/res exists, so the test runs from the module dir or the repo
 * root alike.
 */
final class SplashScreenWiringTest {

    private fun moduleDir(): File {
        var dir = File(System.getProperty("user.dir")).canonicalFile
        while (true) {
            if (File(dir, "src/main/res").isDirectory) return dir
            dir = dir.parentFile ?: error("Could not locate app module dir from ${System.getProperty("user.dir")}")
        }
    }

    private fun parse(relativePath: String): Document {
        val file = File(moduleDir(), relativePath)
        assertTrue("Expected resource file to exist: $relativePath", file.isFile)
        return DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }.newDocumentBuilder().parse(file)
    }

    private fun styleItems(doc: Document, styleName: String): Map<String, String> {
        val styles = doc.getElementsByTagName("style")
        for (i in 0 until styles.length) {
            val style = styles.item(i) as Element
            if (style.getAttribute("name") == styleName) {
                val items = mutableMapOf<String, String>()
                val children = style.getElementsByTagName("item")
                for (j in 0 until children.length) {
                    val item = children.item(j) as Element
                    items[item.getAttribute("name")] = item.textContent.trim()
                }
                return items
            }
        }
        error("Style not found: $styleName")
    }

    private fun styleParent(doc: Document, styleName: String): String {
        val styles = doc.getElementsByTagName("style")
        for (i in 0 until styles.length) {
            val style = styles.item(i) as Element
            if (style.getAttribute("name") == styleName) return style.getAttribute("parent")
        }
        error("Style not found: $styleName")
    }

    @Test
    fun manifestPointsAtLauncherTheme() {
        val manifest = parse("src/main/AndroidManifest.xml")
        val activities = manifest.getElementsByTagName("activity")
        for (i in 0 until activities.length) {
            val activity = activities.item(i) as Element
            if (activity.getAttribute("android:name") == ".MainActivity") {
                assertEquals(
                    "MainActivity must launch on the branded launcher theme",
                    "@style/Theme.Atlas.Launcher",
                    activity.getAttribute("android:theme"),
                )
                return
            }
        }
        error("MainActivity not found in AndroidManifest.xml")
    }

    @Test
    fun launcherThemeInheritsSplashThemeAndSetsWindowBackground() {
        val themes = parse("src/main/res/values/themes.xml")
        assertEquals(
            "Launcher theme must inherit the system splash theme so " +
                "installSplashScreen() keeps working",
            "Theme.SplashScreen.Atlas",
            styleParent(themes, "Theme.Atlas.Launcher"),
        )
        assertEquals(
            "Launcher theme must show the branded layer-list in the first frame",
            "@drawable/splash_background",
            styleItems(themes, "Theme.Atlas.Launcher")["android:windowBackground"],
        )
    }

    @Test
    fun splashThemeKeepsAnimatedIconAndPostSplashTheme() {
        val themes = parse("src/main/res/values/themes.xml")
        val splash = styleItems(themes, "Theme.SplashScreen.Atlas")
        assertEquals("#10151C", splash["windowSplashScreenBackground"])
        assertEquals("#18222E", splash["windowSplashScreenIconBackgroundColor"])
        assertEquals("@drawable/avd_splash_atlas", splash["windowSplashScreenAnimatedIcon"])
        assertEquals("900", splash["windowSplashScreenAnimationDuration"])
        assertEquals("@style/Theme.Atlas", splash["postSplashScreenTheme"])
    }

    @Test
    fun appThemeWindowBackgroundIsBranded() {
        val themes = parse("src/main/res/values/themes.xml")
        assertEquals(
            "Theme.Atlas must carry the branded layer-list so the frame " +
                "after the system splash exits is branded, not flat",
            "@drawable/splash_background",
            styleItems(themes, "Theme.Atlas")["android:windowBackground"],
        )
    }

    @Test
    fun launchBackgroundIsLayerListWithTopographyAndEmblem() {
        val background = parse("src/main/res/drawable/splash_background.xml")
        assertEquals("layer-list", background.documentElement.tagName)
        val items = background.getElementsByTagName("item")
        assertTrue("Launch background must have a base, topography, and emblem", items.length >= 3)

        var sawTopography = false
        var sawEmblem = false
        for (i in 0 until items.length) {
            val item = items.item(i) as Element
            val bitmaps = item.getElementsByTagName("bitmap")
            if (bitmaps.length > 0) {
                assertEquals(
                    "@drawable/bg_sovereign_topography",
                    (bitmaps.item(0) as Element).getAttribute("android:src"),
                )
                sawTopography = true
            }
            if (item.getAttribute("android:drawable") == "@drawable/ic_atlas_emblem") {
                assertEquals("center", item.getAttribute("android:gravity"))
                sawEmblem = true
            }
        }
        assertTrue("Launch background must layer the topography bitmap", sawTopography)
        assertTrue("Launch background must layer the centred Atlas emblem", sawEmblem)
    }

    @Test
    fun launchBackgroundReferencesExistOnDisk() {
        val res = File(moduleDir(), "src/main/res")
        for (relative in listOf(
            "drawable-nodpi/bg_sovereign_topography.jpg",
            "drawable/ic_atlas_emblem.xml",
            "drawable/avd_splash_atlas.xml",
            "drawable/ic_splash_compass.xml",
            "drawable/splash_background.xml",
        )) {
            assertTrue("Referenced splash asset must exist: $relative", File(res, relative).isFile)
        }
    }

    @Test
    fun animatedVectorDurationsAreSecondsNotIndefinite() {
        val avd = parse("src/main/res/drawable/avd_splash_atlas.xml")
        val animators = avd.getElementsByTagName("objectAnimator")
        assertTrue("Splash AVD must animate something", animators.length > 0)
        for (i in 0 until animators.length) {
            val duration = (animators.item(i) as Element)
                .getAttribute("android:duration").toLong()
            assertTrue("Splash animation step must last seconds, not indefinite: $duration ms", duration in 1..1000)
        }
    }

    @Test
    fun launchBackgroundIsNotPlainWhiteOrBlack() {
        val themes = parse("src/main/res/values/themes.xml")
        val splashBackground = styleItems(themes, "Theme.SplashScreen.Atlas")["windowSplashScreenBackground"]
        assertNotEquals("Splash background must not be plain black", "#000000", splashBackground)
        assertNotEquals("Splash background must not be plain white", "#FFFFFF", splashBackground)
        val background = parse("src/main/res/drawable/splash_background.xml")
        val items = background.getElementsByTagName("item")
        val baseItem = items.item(0) as Element
        val shapes = baseItem.getElementsByTagName("shape")
        assertTrue("Launch background base must be a solid shape", shapes.length > 0)
        val solids = (shapes.item(0) as Element).getElementsByTagName("solid")
        assertTrue("Launch background base shape must have a solid color", solids.length > 0)
        val base = (solids.item(0) as Element).getAttribute("android:color")
        assertNotEquals("Launch background base must not be plain black", "#000000", base)
        assertNotEquals("Launch background base must not be plain white", "#FFFFFF", base)
    }
}
