package io.github.antonldev.radiodroid3.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(
            packageName = "io.github.antonldev.radiodroid3",
            includeInStartupProfile = true
        ) {
            pressHome()
            startActivityAndWait()

            device.wait(Until.hasObject(By.text("Favorites")), 5_000)

            // 1. Stations tab + sub-tabs + scrolling
            clickText("Stations")
            listOf("Top Click", "Top Vote", "Tags", "Countries/Regions", "Languages", "Local").forEach { tab ->
                clickText(tab)
                scrollFirst(Direction.DOWN, 0.5f)
            }

            // 2. Search flow (core discovery path)
            val searchBtn = device.findObject(By.res(packageName, "action_search"))
                ?: device.findObject(By.desc("Search"))
            if (searchBtn != null) {
                searchBtn.click()
                device.waitForIdle()
            } else {
                clickText("Search")
            }
            val searchInput = device.findObject(By.clazz("android.widget.EditText"))
            if (searchInput != null) {
                searchInput.click()
                searchInput.text = "jazz"
                device.pressEnter()
                device.wait(Until.hasObject(By.scrollable(true)), 3_000)
                scrollFirst(Direction.DOWN, 0.4f)
            }
            val collapse = device.findObject(By.desc("Collapse"))
                ?: device.findObject(By.desc("Navigate up"))
                ?: device.findObject(By.desc("Clear"))
            if (collapse != null) {
                collapse.click()
                device.waitForIdle()
            }

            // 3. Play a station and exercise Full Player + Equalizer + Player tabs
            clickText("Top Click")
            device.wait(Until.hasObject(By.scrollable(true)), 5_000)
            device.waitForIdle()
            val scrollable = device.findObject(By.scrollable(true))
            val firstCard = scrollable?.children?.firstOrNull { it.isClickable }
            if (firstCard != null) {
                firstCard.click()
                device.wait(Until.hasObject(By.res(packageName, "fragment_player_small")), 5_000)
                val miniPlayer = device.findObject(By.res(packageName, "fragment_player_small"))
                if (miniPlayer != null) {
                    miniPlayer.click()
                    device.waitForIdle()
                    scrollFirst(Direction.DOWN, 0.4f)
                    clickText("Equalizer")
                    device.waitForIdle()
                    device.pressBack()
                    device.waitForIdle()
                    clickText("History")
                    clickText("Recordings")
                    device.pressBack()
                    device.waitForIdle()
                }
            }

            // 4. Favorites tab + folder/reorder + overflow menu
            clickText("Favorites")
            scrollFirst(Direction.DOWN, 0.5f)
            if (device.findObject(By.text("Folder")) != null) {
                clickText("Folder")
                clickText("Cancel")
            }
            device.findObject(By.desc("More options"))?.let {
                it.click()
                device.waitForIdle()
                if (device.findObject(By.text("Reorder")) != null) {
                    clickText("Reorder")
                    clickText("Done")
                } else {
                    device.pressBack()
                    device.waitForIdle()
                }
            }

            // 5. History tab + scrolling
            clickText("History")
            scrollFirst(Direction.DOWN, 0.5f)

            // 6. Sleep timer dialog & Alarms screen
            val sleepTimer = device.findObject(By.res(packageName, "action_set_sleep_timer"))
                ?: device.findObject(By.desc("Sleep timer"))
            if (sleepTimer != null) {
                sleepTimer.click()
                device.waitForIdle()
                if (device.findObject(By.text("Cancel")) != null) {
                    clickText("Cancel")
                } else {
                    device.pressBack()
                    device.waitForIdle()
                }
            }
            clickText("Alarm")

            // 7. Settings tab + scrolling + About
            clickText("Settings")
            scrollFirst(Direction.DOWN, 0.7f)
            if (device.findObject(By.text("About")) != null) {
                clickText("About")
                device.findObject(By.desc("Navigate up"))?.click() ?: device.pressBack()
                device.waitForIdle()
            }
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.clickText(text: String) {
        device.findObject(By.text(text))?.let {
            it.click()
            device.waitForIdle()
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.scrollFirst(
        direction: Direction,
        percent: Float
    ) {
        device.findObject(By.scrollable(true))?.let {
            it.scroll(direction, percent)
            device.waitForIdle()
        }
    }
}
