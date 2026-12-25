package com.antonio.sharedtasks.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.architecture.KoArchitectureCreator.assertArchitecture
import com.lemonappdev.konsist.api.architecture.Layer
import com.lemonappdev.konsist.api.ext.list.withPackage
import com.lemonappdev.konsist.api.verify.assertFalse
import kotlin.test.Test
import kotlin.test.assertTrue

class ArchitectureTest {
    @Test
    fun showFilesFromProject() {
        assertTrue {
            Konsist.scopeFromProject().files.isNotEmpty()
        }
    }

    @Test
    fun cleanArchitectureLayersHaveCorrectDependencies() {
        Konsist.scopeFromProduction().assertArchitecture {
            val domain = Layer("Domain", "com.antonio.sharedtasks.domain..")
            val presentation = Layer("Presentation", "com.antonio.sharedtasks.presentation..")
            val data = Layer("Data", "com.antonio.sharedtasks.data..")
            val designSystem = Layer("DesignSystem", "com.antonio.sharedtasks.designsystem..")

            domain.dependsOnNothing()
            designSystem.dependsOnNothing()
            presentation.dependsOn(domain, designSystem)
            data.dependsOn(domain)
        }
    }

    @Test
    fun designSystemDoesNotDependOnOtherLayers() {
        Konsist.scopeFromProduction().files.withPackage("com.antonio.sharedtasks.designsystem..").assertFalse {
            it.hasImport { koImport ->
                koImport.name.startsWith("com.antonio.sharedtasks.domain.") ||
                    koImport.name.startsWith("com.antonio.sharedtasks.data.") ||
                    koImport.name.startsWith("com.antonio.sharedtasks.presentation.")
            }
        }
    }

    @Test
    fun dataNotDesignSystem() {
        Konsist.scopeFromProduction().files.withPackage("com.antonio.sharedtasks.data..").assertFalse {
            it.hasImport { koImport -> koImport.name.startsWith("com.antonio.sharedtasks.designsystem.") }
        }
    }

    @Test
    fun presentationNotData() {
        Konsist.scopeFromProduction().files.withPackage("com.antonio.sharedtasks.presentation..").assertFalse {
            it.hasImport { koImport -> koImport.name.startsWith("com.antonio.sharedtasks.data.") }
        }
    }

    @Test
    fun dataNotPresentation() {
        Konsist.scopeFromProduction().files.withPackage("com.antonio.sharedtasks.data..").assertFalse {
            it.hasImport { koImport -> koImport.name.startsWith("com.antonio.sharedtasks.presentation.") }
        }
    }

    @Test
    fun domainNotDependencies() {
        Konsist.scopeFromProduction().files.withPackage("com.antonio.sharedtasks.domain..").assertFalse {
            it.hasImport { koImport ->
                koImport.name.startsWith("android.") || koImport.name.startsWith("androidx.") ||
                    koImport.name.startsWith("org.jetbrains.compose.") || koImport.name.startsWith("platform.")
            }
        }
    }

    @Test
    fun domainNotFirebaseNorSerialization() {
        Konsist.scopeFromProduction().files.withPackage("com.antonio.sharedtasks.domain..").assertFalse {
            it.hasImport { koImport ->
                koImport.name.startsWith("dev.gitlive.") || koImport.name.startsWith("kotlinx.serialization.")
            }
        }
    }

    // Spec 006: the pair operations are asked to the server from `data`; `domain` only knows their results.
    @Test
    fun domainDoesNotImportFunctions() {
        Konsist.scopeFromProduction().files.withPackage("com.antonio.sharedtasks.domain..").assertFalse {
            it.hasImport { koImport ->
                koImport.name.startsWith("dev.gitlive.firebase.functions.") ||
                    koImport.name.startsWith("com.google.firebase.")
            }
        }
    }
}
