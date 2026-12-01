package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.theme.Sizes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TouchTargetTest : ComposeTestBase() {

    @Test
    fun aSmallElementIsEnlargedToTheMinimumTouchTarget() = runComposeUiTest {
        setContent {
            Box(Modifier.testTag("target").minimumTouchTarget()) { Box(Modifier.size(20.dp)) }
        }

        onNodeWithTag("target")
            .assertWidthIsEqualTo(Sizes.minTouchTarget)
            .assertHeightIsEqualTo(Sizes.minTouchTarget)
    }

    @Test
    fun aLargeElementKeepsItsSize() = runComposeUiTest {
        setContent {
            Box(Modifier.testTag("target").minimumTouchTarget()) { Box(Modifier.size(80.dp)) }
        }

        onNodeWithTag("target").assertWidthIsEqualTo(80.dp).assertHeightIsEqualTo(80.dp)
    }

    @Test
    fun theSmallContentStaysCenteredInTheTouchTarget() = runComposeUiTest {
        setContent {
            Box(Modifier.testTag("target").minimumTouchTarget()) {
                Box(Modifier.testTag("content").size(20.dp))
            }
        }

        val target = onNodeWithTag("target").getBoundsInRoot()
        val content = onNodeWithTag("content").getBoundsInRoot()

        assertEquals((target.left + target.right).value, (content.left + content.right).value, 1f)
        assertEquals((target.top + target.bottom).value, (content.top + content.bottom).value, 1f)
    }

    @Test
    fun aTapOnTheEnlargedAreaReachesTheElement() = runComposeUiTest {
        var clicks = 0
        setContent {
            Box(Modifier.testTag("target").clickable { clicks++ }.minimumTouchTarget()) {
                Box(Modifier.size(20.dp))
            }
        }

        // Near the corner of the touch target, far from the 20 dp content in its center
        onNodeWithTag("target").performTouchInput { click(Offset(2f, 2f)) }

        assertEquals(1, clicks)
    }

    @Test
    fun neighbouringTargetsKeepTheMinimumSeparation() = runComposeUiTest {
        setContent {
            Row(horizontalArrangement = Arrangement.spacedBy(Sizes.minTouchTargetGap)) {
                repeat(2) { index ->
                    Box(Modifier.testTag("target$index").minimumTouchTarget()) { Box(Modifier.size(20.dp)) }
                }
            }
        }

        val first = onNodeWithTag("target0").getBoundsInRoot()
        val second = onNodeWithTag("target1").getBoundsInRoot()

        assertTrue(second.left - first.right >= 8.dp, "The targets are closer than 8 dp")
    }

    @Test
    fun aTargetInsideASmallerParentDoesNotOverflowIt() = runComposeUiTest {
        setContent {
            Box(Modifier.size(30.dp)) {
                Box(Modifier.testTag("target").minimumTouchTarget()) { Box(Modifier.size(20.dp)) }
            }
        }

        onNodeWithTag("target").assertWidthIsEqualTo(30.dp).assertHeightIsEqualTo(30.dp)
    }
}
