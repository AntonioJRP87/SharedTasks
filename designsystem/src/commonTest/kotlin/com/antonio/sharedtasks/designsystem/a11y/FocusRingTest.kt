package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.theme.DarkColors
import com.antonio.sharedtasks.designsystem.theme.LightColors
import com.antonio.sharedtasks.designsystem.theme.SharedTasksTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The element is a 40 dp square placed at (30, 30) dp inside a 100 dp container. The focus ring must
 * be a 3 dp stroke starting 2 dp outside the element, that is, covering from 5 dp to 2 dp
 * outside its border: 25..28 dp from the container's left edge.
 */
@OptIn(ExperimentalTestApi::class)
class FocusRingTest : ComposeTestBase() {

    private class Scene(val density: Density, val focusManager: FocusManager)

    private fun ComposeUiTest.show(
        dark: Boolean = false,
        shape: Shape = RectangleShape,
    ): Scene {
        var density: Density? = null
        var focusManager: FocusManager? = null
        setContent {
            SharedTasksTheme(darkTheme = dark) {
                density = LocalDensity.current
                focusManager = LocalFocusManager.current
                Box(
                    Modifier
                        .size(100.dp)
                        .testTag("container")
                        .background(if (dark) Color.Black else Color.White),
                ) {
                    Box(
                        Modifier
                            .offset(30.dp, 30.dp)
                            .size(40.dp)
                            .testTag("element")
                            .focusRing(shape)
                            .focusable()
                            .background(Color.Gray),
                    )
                }
            }
        }
        waitForIdle()
        return Scene(density!!, focusManager!!)
    }

    private fun ComposeUiTest.colorAt(scene: Scene, xDp: Float, yDp: Float): Color {
        val pixels = onNodeWithTag("container").captureToImage().toPixelMap()
        return pixels[(xDp * scene.density.density).toInt(), (yDp * scene.density.density).toInt()]
    }

    private fun assertNear(expected: Color, actual: Color, message: String) {
        val close = abs(expected.red - actual.red) < 0.03f &&
            abs(expected.green - actual.green) < 0.03f &&
            abs(expected.blue - actual.blue) < 0.03f
        assertTrue(close, "$message: expected $expected but was $actual")
    }

    @Test
    fun drawsNoRingWhileTheElementIsNotFocused() = runComposeUiTest {
        val scene = show()

        assertNear(Color.White, colorAt(scene, 26.5f, 50f), "ring area before focus")
    }

    @Test
    fun drawsA3dpRingWithA2dpGapInThePrimaryColorWhenFocused() = runComposeUiTest {
        val scene = show()

        onNodeWithTag("element").requestFocus()
        waitForIdle()

        assertNear(LightColors.primary, colorAt(scene, 25.5f, 50f), "outer part of the ring")
        assertNear(LightColors.primary, colorAt(scene, 26.5f, 50f), "middle of the ring")
        assertNear(LightColors.primary, colorAt(scene, 27.5f, 50f), "inner part of the ring")
        assertNear(Color.White, colorAt(scene, 28.5f, 50f), "gap between the ring and the element")
        assertNear(Color.White, colorAt(scene, 29.5f, 50f), "gap between the ring and the element")
        assertNear(Color.White, colorAt(scene, 24.5f, 50f), "outside the ring")
    }

    @Test
    fun usesThePrimaryColorOfTheDarkTheme() = runComposeUiTest {
        val scene = show(dark = true)

        onNodeWithTag("element").requestFocus()
        waitForIdle()

        assertNear(DarkColors.primary, colorAt(scene, 26.5f, 50f), "middle of the ring")
    }

    @Test
    fun removesTheRingWhenTheFocusIsLost() = runComposeUiTest {
        val scene = show()
        onNodeWithTag("element").requestFocus()
        waitForIdle()
        assertNear(LightColors.primary, colorAt(scene, 26.5f, 50f), "ring while focused")

        runOnIdle { scene.focusManager.clearFocus() }
        waitForIdle()

        assertNear(Color.White, colorAt(scene, 26.5f, 50f), "ring after losing focus")
    }

    @Test
    fun followsTheShapeOfTheElement() = runComposeUiTest {
        val scene = show(shape = CircleShape)

        onNodeWithTag("element").requestFocus()
        waitForIdle()

        assertNear(LightColors.primary, colorAt(scene, 26.5f, 50f), "ring at the side of the circle")
        assertNear(Color.White, colorAt(scene, 26.5f, 26.5f), "corner of the bounds, outside a circular ring")
    }
}
