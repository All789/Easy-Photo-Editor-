package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.text.style.ForegroundColorSpan
import androidx.test.core.app.ApplicationProvider
import com.example.model.CanvasDimensions
import com.example.model.Layer
import com.example.model.LayerType
import com.example.model.MultiColorScope
import com.example.model.TextColorMode
import com.example.processing.ImageProcessor
import com.example.repository.ProjectRepository
import com.example.viewmodel.EditorViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TextMultiColorAndGradientTest {

    @Test
    fun multiColorSpannable_wordsModeCyclesColorsPerWordSkippingSpaces() {
        val palette = listOf(0xFFFF0000L, 0xFF00FF00L, 0xFF0000FFL)
        val spannable = ImageProcessor.buildMultiColorSpannable(
            text = "One  Two Three Four",
            palette = palette,
            scope = MultiColorScope.WORDS,
            alphaScale = 1f
        )

        val spans = spannable.getSpans(0, spannable.length, ForegroundColorSpan::class.java)
            .sortedBy { spannable.getSpanStart(it) }

        assertEquals(4, spans.size)
        assertEquals("One", spannable.substring(spannable.getSpanStart(spans[0]), spannable.getSpanEnd(spans[0])))
        assertEquals(Color.RED, spans[0].foregroundColor)
        assertEquals("Two", spannable.substring(spannable.getSpanStart(spans[1]), spannable.getSpanEnd(spans[1])))
        assertEquals(Color.GREEN, spans[1].foregroundColor)
        assertEquals("Three", spannable.substring(spannable.getSpanStart(spans[2]), spannable.getSpanEnd(spans[2])))
        assertEquals(Color.BLUE, spans[2].foregroundColor)
        // Cycles back to first palette color on 4th word
        assertEquals("Four", spannable.substring(spannable.getSpanStart(spans[3]), spannable.getSpanEnd(spans[3])))
        assertEquals(Color.RED, spans[3].foregroundColor)
    }

    @Test
    fun multiColorSpannable_charactersModePreservesGraphemesAndSkipsSpaces() {
        val palette = listOf(0xFFFF0000L, 0xFF00FF00L)
        val text = "A B C"
        val spannable = ImageProcessor.buildMultiColorSpannable(
            text = text,
            palette = palette,
            scope = MultiColorScope.CHARACTERS,
            alphaScale = 0.5f
        )

        val spans = spannable.getSpans(0, spannable.length, ForegroundColorSpan::class.java)
            .sortedBy { spannable.getSpanStart(it) }

        // Only 3 non-whitespace characters get colored
        assertEquals(3, spans.size)
        assertEquals(128, Color.alpha(spans[0].foregroundColor))
        assertEquals(255, Color.red(spans[0].foregroundColor))
        assertEquals(255, Color.green(spans[1].foregroundColor))
        assertEquals(255, Color.red(spans[2].foregroundColor))
    }

    @Test
    fun drawTextLayer_rendersGradientAndMultiColorModesWithOutlineAndShadowWithoutErrors() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val gradientLayer = Layer(
            name = "Grad",
            type = LayerType.TEXT,
            x = 20f,
            y = 20f,
            width = 360f,
            height = 120f,
            text = "Gradient Text",
            textColorMode = TextColorMode.GRADIENT,
            textGradientColors = listOf(0xFFFF512FL, 0xFFF09819L, 0xFF4CC9F0L),
            textGradientAngle = 45f,
            fontSize = 48f,
            hasOutline = true,
            hasShadow = true,
            opacity = 0.9f
        )

        val multiColorLayer = Layer(
            name = "Multi",
            type = LayerType.TEXT,
            x = 20f,
            y = 160f,
            width = 360f,
            height = 120f,
            text = "Colorful Design বাংলা",
            textColorMode = TextColorMode.MULTI_COLOR,
            textMultiColors = listOf(0xFFFF4D6DL, 0xFFFFB703L, 0xFF06D6A0L),
            textMultiColorScope = MultiColorScope.WORDS,
            fontSize = 44f,
            hasOutline = true
        )

        val bmp = Bitmap.createBitmap(400, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        ImageProcessor.drawTextLayer(canvas, gradientLayer, app, applyLayerOpacity = true)
        ImageProcessor.drawTextLayer(canvas, multiColorLayer, app, applyLayerOpacity = true)

        val rendered = ImageProcessor.renderComposition(
            dimensions = CanvasDimensions(400, 320, isTransparent = false, backgroundColor = 0xFF000000L),
            layers = listOf(gradientLayer, multiColorLayer),
            context = app
        )
        assertEquals(400, rendered.width)
        assertEquals(320, rendered.height)
    }

    @Test
    fun projectRepository_persistsAndRestoresGradientAndMultiColorTextProperties() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val repo = ProjectRepository(app)
            val projectId = "test-multicolor-grad-project"
            val gradLayer = Layer(
                id = "layer-grad",
                name = "Neon Title",
                type = LayerType.TEXT,
                text = "NEON GLOW",
                textColorMode = TextColorMode.GRADIENT,
                textGradientColors = listOf(0xFFF72585L, 0xFF7209B7L, 0xFF4CC9F0L),
                textGradientAngle = 135f
            )
            val multiLayer = Layer(
                id = "layer-multi",
                name = "Party",
                type = LayerType.TEXT,
                text = "Happy Day",
                textColorMode = TextColorMode.MULTI_COLOR,
                textMultiColors = listOf(0xFF006A4EL, 0xFFF42A41L, 0xFFFFD166L),
                textMultiColorScope = MultiColorScope.CHARACTERS
            )

            val saved = repo.saveProject(
                projectId = projectId,
                name = "Gradient Test",
                dimensions = CanvasDimensions(800, 600),
                layers = listOf(gradLayer, multiLayer),
                thumbnail = null
            )
            assertTrue(saved)

            val loaded = repo.loadProject(projectId)
            assertNotNull(loaded)
            val loadedLayers = loaded!!.second
            assertEquals(2, loadedLayers.size)

            val restoredGrad = loadedLayers[0]
            assertEquals(TextColorMode.GRADIENT, restoredGrad.textColorMode)
            assertEquals(listOf(0xFFF72585L, 0xFF7209B7L, 0xFF4CC9F0L), restoredGrad.textGradientColors)
            assertEquals(135f, restoredGrad.textGradientAngle, 0.01f)

            val restoredMulti = loadedLayers[1]
            assertEquals(TextColorMode.MULTI_COLOR, restoredMulti.textColorMode)
            assertEquals(listOf(0xFF006A4EL, 0xFFF42A41L, 0xFFFFD166L), restoredMulti.textMultiColors)
            assertEquals(MultiColorScope.CHARACTERS, restoredMulti.textMultiColorScope)

            repo.deleteProject(projectId)
        }
    }

    @Test
    fun editorViewModel_updatesTextColorStyleAndSupportsUndo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = EditorViewModel(app)
        vm.addTextLayer(
            text = "Stylish Headline",
            color = 0xFFFFFFFFL,
            fontSize = 60f,
            fontFamily = "Default",
            colorMode = TextColorMode.GRADIENT,
            gradientColors = listOf(0xFF00C6FFL, 0xFF0072FFL),
            gradientAngle = 45f
        )

        val created = vm.uiState.value.selectedLayer!!
        assertEquals(TextColorMode.GRADIENT, created.textColorMode)
        assertEquals(listOf(0xFF00C6FFL, 0xFF0072FFL), created.textGradientColors)
        assertEquals(45f, created.textGradientAngle, 0.01f)

        // Switch to Multi-Color with Undo recorded and verify negative angle normalization
        vm.updateTextColorStyle(
            layerId = created.id,
            colorMode = TextColorMode.MULTI_COLOR,
            solidColor = 0xFFFFFFFFL,
            gradientColors = listOf(0xFFFF512FL, 0xFFF09819L),
            gradientAngle = -45f,
            multiColors = listOf(0xFFFF4D6DL, 0xFF06D6A0L, 0xFF3A86FFL),
            multiColorScope = MultiColorScope.CHARACTERS,
            recordUndo = true
        )

        val updated = vm.uiState.value.selectedLayer!!
        assertEquals(TextColorMode.MULTI_COLOR, updated.textColorMode)
        assertEquals(315f, updated.textGradientAngle, 0.01f)
        assertEquals(MultiColorScope.CHARACTERS, updated.textMultiColorScope)
        assertEquals(3, updated.textMultiColors.size)

        // Undo restores original Gradient mode
        vm.undo()
        val restored = vm.uiState.value.selectedLayer!!
        assertEquals(TextColorMode.GRADIENT, restored.textColorMode)
        assertEquals(45f, restored.textGradientAngle, 0.01f)
    }
}
