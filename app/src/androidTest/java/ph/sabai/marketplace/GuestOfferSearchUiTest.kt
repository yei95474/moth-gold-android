package ph.sabai.marketplace

import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.EditText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

class GuestOfferSearchUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val errorText get() = context.getString(R.string.offer_search_failed)


    @Test
    fun guestSearchShowsMatchingOfferThenEmptyState() {
        launch()
        search("unmatched")
        visible(By.text("No matching offers."))

        search("bamboo")
        visible(By.text("Bamboo basket"))
        visible(By.text("Fixture Maker · Fixture Pilot"))
    }

    @Test
    fun validatesOverlongQueriesAndRecoversFromInvalidOrRejectedResponses() {
        launch()
        search("a".repeat(101), submit = false)
        visible(By.text("Use 100 characters or fewer."))
        check(generateSequence(visible(By.text("Search"))) { it.parent }.any { !it.isEnabled }) {
            "The Search button was enabled for invalid input."
        }

        search("qc-malformed")
        visible(By.text(errorText))
        search("qc-unauthorized")
        visible(By.text(errorText))
        search("qc-slow")
        visible(By.text("Loading offers…"))
        visible(By.text("Bamboo basket"))
    }

    @Test
    fun offlineRetryKeepsTheQueryAndRecoversWhenTheConnectionReturns() {
        awaitFixtureConnection(expected = false)
        launch()
        visible(By.text(errorText))

        search("unmatched")
        visible(By.text("unmatched"))
        visible(By.text(errorText))

        instrumentation.sendStatus(2, Bundle().apply { putString("sabai_fixture_connection", "online") })
        awaitFixtureConnection(expected = true)
        clickButton("Retry")
        visible(By.text("No matching offers."))
        visible(By.text("unmatched"))

        search("bamboo")
        visible(By.text("Bamboo basket"))
    }

    @Test
    fun restoresTheSubmittedQueryAfterRotation() {
        launch()
        search("bamboo")
        visible(By.text("Bamboo basket"))
        val orientation = device.displayRotation
        try {
            device.setOrientationLeft()
            check(device.displayRotation != orientation) { "The test device did not rotate." }
            visible(By.text("bamboo"))
            visible(By.text("Bamboo basket"))
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }

    private fun launch() {
        check(BuildConfig.API_ORIGIN == "http://127.0.0.1:19781") {
            "Use the isolated offer fixture on port 19781 and pass -PsabaiApiOrigin=http://127.0.0.1:19781"
        }
        val launch = device.executeShellCommand(
            "am start -f 0x10008000 -n ${context.packageName}/.MainActivity",
        )
        check("Error" !in launch) { "Could not launch SaBai on the test device: $launch" }
        visible(By.text("SaBai"))
    }

    private fun awaitFixtureConnection(expected: Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        do {
            val reachable = try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", 19781), 250) }
                true
            } catch (_: IOException) {
                false
            }
            if (reachable == expected) return
            SystemClock.sleep(150)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Expected fixture reachability to be $expected. Start this test with the QC runner.")
    }

    private fun search(keyword: String, submit: Boolean = true) {
        visible(By.clazz(EditText::class.java)).text = keyword
        if (submit) clickButton("Search")
    }

    private fun clickButton(label: String) {
        val labelNode = visible(By.text(label))
        try {
            labelNode.click()
        } catch (error: SecurityException) {
            // Some devices disallow injected taps. Activate the exposed accessibility action.
            val root = instrumentation.uiAutomation.rootInActiveWindow
            val button = root?.let { findButton(it, label) }
            if (button?.performAction(AccessibilityNodeInfo.ACTION_CLICK) != true) {
                throw IllegalStateException("Could not activate the visible SaBai button: $label", error)
            }
        }
    }

    private fun findButton(
        node: AccessibilityNodeInfo,
        label: String,
        clickableParent: AccessibilityNodeInfo? = null,
    ): AccessibilityNodeInfo? {
        val button = if (node.isEnabled && node.isClickable) node else clickableParent
        if (node.packageName?.toString() == context.packageName && node.text?.toString() == label) {
            return button
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val match = findButton(child, label, button)
            if (match != null) return match
        }
        return null
    }

    private fun visible(selector: BySelector): UiObject2 {
        return checkNotNull(device.wait(Until.findObject(selector.pkg(context.packageName)), 25_000)) {
            val displayed = device.findObjects(By.pkg(context.packageName)).mapNotNull { it.text }
            "Expected visible SaBai element: $selector. Displayed: $displayed"
        }
    }
}
