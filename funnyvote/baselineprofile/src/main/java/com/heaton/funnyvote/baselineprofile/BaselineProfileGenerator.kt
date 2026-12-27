package com.heaton.funnyvote.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generateStartupProfile() {
        // 只收冷啟動到 HomeScreen 列表首繪的路徑，避免把整顆 App 塞進主 DEX
        rule.collect(
            packageName = TARGET_PACKAGE,
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.textContains("Android 開發最推薦")), WAIT_TIMEOUT_MS)
            device.waitForIdle()
        }
    }

    @Test
    fun generateJourneyBaselineProfile() {
        rule.collect(
            packageName = TARGET_PACKAGE,
            includeInStartupProfile = false,
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.textContains("Android 開發最推薦")), WAIT_TIMEOUT_MS)

            device.findObject(By.text("最新上架"))?.click()
            device.wait(Until.hasObject(By.textContains("Kotlin")), WAIT_TIMEOUT_MS)

            device.findObject(By.text("熱門排行"))?.click()
            device.wait(Until.hasObject(By.textContains("Android 開發最推薦")), WAIT_TIMEOUT_MS)

            device.findObject(By.textContains("Android 開發最推薦"))?.click()
            device.wait(Until.hasObject(By.textContains("MVI + Jetpack Compose")), WAIT_TIMEOUT_MS)
            device.pressBack()
            device.waitForIdle()
        }
    }

    private companion object {
        const val TARGET_PACKAGE = "com.heaton.funnyvote"
        const val WAIT_TIMEOUT_MS = 10_000L
    }
}
