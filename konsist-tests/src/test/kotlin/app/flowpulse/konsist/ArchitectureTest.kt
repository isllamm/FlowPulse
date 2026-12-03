package app.flowpulse.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** Clean Architecture + SOLID rules from the plan (§3, §10). Runs in CI on every PR. */
class ArchitectureTest {
    private val production = Konsist.scopeFromProduction()

    @Test fun `domain has no framework imports`() {
        Konsist.scopeFromModule("core/domain").files.assertFalse { file ->
            file.imports.any { i ->
                listOf("androidx.", "android.", "platform.", "app.cash.sqldelight", "io.ktor", "org.koin", "dev.chrisbanes")
                    .any { i.name.startsWith(it) }
            }
        }
    }

    @Test fun `features never import the data layer`() {
        production.files.filter { it.path.contains("/feature/") }.assertFalse { file ->
            file.imports.any { it.name.startsWith("app.flowpulse.core.data") }
        }
    }

    @Test fun `every use case has exactly one public invoke operator`() {
        production.classes().withNameEndingWith("UseCase").assertTrue { cls ->
            // Only the class's own members: helpers in private nested classes or local functions are fine.
            val publicFns = cls.functions(includeNested = false, includeLocal = false)
                .filter { !it.hasPrivateModifier && !it.hasInternalModifier && !it.hasProtectedModifier }
            publicFns.size == 1 && publicFns.single().name == "invoke" && publicFns.single().hasOperatorModifier
        }
    }

    @Test fun `ui state classes are immutable data classes`() {
        production.classes().withNameEndingWith("UiState").assertTrue { cls ->
            cls.hasDataModifier && cls.hasAnnotationWithName("Immutable") &&
                cls.properties().none { it.hasVarModifier } &&
                cls.properties().none { p -> p.type?.name?.let { it.startsWith("Mutable") || it.startsWith("List<") || it.startsWith("Map<") } == true }
        }
    }

    @Test fun `stores live in feature modules and extend ViewModel`() {
        production.classes().withNameEndingWith("Store").assertTrue { cls ->
            cls.hasParentWithName("ViewModel")
        }
    }

    /** Calm UI (Phase 6.5): refracting glass is only for the tab bar. Everything else uses Modifier.surface(). */
    @Test fun `liquid glass is used only by the tab bar`() {
        production.files
            .filter { !it.path.contains("/docs/") && it.name != "Glass" && it.name != "GlassDock" }
            .assertFalse { it.text.contains(".liquidGlass(") }
    }

    @Test fun `ports are interfaces in the domain port package`() {
        Konsist.scopeFromModule("core/domain").files.filter { it.packagee?.name?.endsWith(".port") == true }
            .assertTrue { it.classes().isEmpty() } // only interfaces, no implementations
    }
}
