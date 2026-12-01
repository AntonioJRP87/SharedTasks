package com.antonio.sharedtasks.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.anuncio_puedes_deshacer
import sharedtasks.designsystem.generated.resources.hoja_cerrar
import sharedtasks.designsystem.generated.resources.ic_check
import sharedtasks.designsystem.generated.resources.ic_close
import sharedtasks.designsystem.generated.resources.ic_error_outline
import sharedtasks.designsystem.generated.resources.ic_group
import sharedtasks.designsystem.generated.resources.ic_person
import sharedtasks.designsystem.generated.resources.ic_schedule
import sharedtasks.designsystem.generated.resources.ic_update
import sharedtasks.designsystem.generated.resources.persona_sin_nombre
import sharedtasks.designsystem.generated.resources.toast_deshacer

@OptIn(ExperimentalTestApi::class)
class ResourcesTest : ComposeTestBase() {

    private val icons = mapOf(
        "check" to Res.drawable.ic_check,
        "schedule" to Res.drawable.ic_schedule,
        "update" to Res.drawable.ic_update,
        "error outline" to Res.drawable.ic_error_outline,
        "person" to Res.drawable.ic_person,
        "group" to Res.drawable.ic_group,
        "close" to Res.drawable.ic_close,
    )

    /** How many pixels of a 48 dp image of the icon end up painted in the tint color. */
    private fun paintedPixels(icon: DrawableResource): Int {
        var painted = 0
        runComposeUiTest {
            setContent {
                Image(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).testTag("icon"),
                    colorFilter = ColorFilter.tint(Color.Red),
                )
            }
            waitUntil(timeoutMillis = 10_000) { capture("icon").countNear(Color.Red, 0f, 47f, 0f, 47f) > 0 }
            painted = capture("icon").countNear(Color.Red, 0f, 47f, 0f, 47f)
        }
        return painted
    }

    @Test
    fun everyIconCanBeReadDrawnAndTinted() {
        icons.forEach { (name, icon) ->
            val painted = paintedPixels(icon)
            assertTrue(painted in 40..1800, "The $name icon should paint part of its square in the tint color, but painted $painted pixels")
        }
    }

    @Test
    fun theTextsOfTheModuleMatchTheCatalogOfTheKit() = runComposeUiTest {
        // design/copy/textos-es.csv: hoja.cerrar, toast.deshacer, anuncio.puedes_deshacer
        var close = ""
        var undo = ""
        var announcement = ""
        setContent {
            close = stringResource(Res.string.hoja_cerrar)
            undo = stringResource(Res.string.toast_deshacer)
            announcement = stringResource(Res.string.anuncio_puedes_deshacer)
        }
        waitForIdle()

        assertEquals("Cerrar", close)
        assertEquals("Deshacer", undo)
        assertEquals("Puedes deshacerlo.", announcement)
    }

    @Test
    fun theTextForAPersonWithoutANameIsTheOneOfTheSpec() = runComposeUiTest {
        // FR-28 of spec 003. It is not in design/copy/textos-es.csv yet: it has to be added there.
        var text = ""
        setContent { text = stringResource(Res.string.persona_sin_nombre) }
        waitForIdle()

        assertEquals("Persona sin nombre", text)
    }
}
