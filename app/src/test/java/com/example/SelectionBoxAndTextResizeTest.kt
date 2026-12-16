package com.example

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.example.model.Layer
import com.example.model.LayerType
import com.example.ui.canvas.CanvasHandle
import com.example.ui.canvas.SelectionBoxGeometry
import com.example.viewmodel.EditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SelectionBoxAndTextResizeTest {

    private fun sampleTextLayer(
        x: Float = 100f,
        y: Float = 200f,
        width: Float = 300f,
        height: Float = 100f,
        rotation: Float = 0f,
        fontSize: Float = 48f
    ): Layer = Layer(
        id = "text-1",
        name = "Sample Text",
        type = LayerType.TEXT,
        x = x,
        y = y,
        width = width,
        height = height,
        rotation = rotation,
        text = "Hello World",
        fontSize = fontSize
    )

    @Test
    fun hitTest_recognizesAllCornersEdgesRotateAndBodyWithGenerousTouchRadius() {
        val center = Offset(400f, 400f)
        val w = 240f
        val h = 120f
        val cornerRadius = 64f
        val edgeRadius = 56f
        val rotateStem = 68f

        // Direct corner hits and slightly outside the corner (generous finger margin)
        assertEquals(
            CanvasHandle.TOP_LEFT,
            SelectionBoxGeometry.hitTestSelectionHandles(
                Offset(center.x - w / 2f - 24f, center.y - h / 2f - 20f),
                center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )
        assertEquals(
            CanvasHandle.BOTTOM_RIGHT,
            SelectionBoxGeometry.hitTestSelectionHandles(
                Offset(center.x + w / 2f + 22f, center.y + h / 2f + 22f),
                center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )

        // Edge midpoints and along interior edge segment
        assertEquals(
            CanvasHandle.RIGHT,
            SelectionBoxGeometry.hitTestSelectionHandles(
                Offset(center.x + w / 2f + 16f, center.y),
                center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )
        assertEquals(
            CanvasHandle.BOTTOM,
            SelectionBoxGeometry.hitTestSelectionHandles(
                Offset(center.x + 25f, center.y + h / 2f + 14f),
                center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )

        // Rotation handle above top edge
        assertEquals(
            CanvasHandle.ROTATE,
            SelectionBoxGeometry.hitTestSelectionHandles(
                Offset(center.x, center.y - h / 2f - rotateStem),
                center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )

        // Center body drag
        assertEquals(
            CanvasHandle.BODY,
            SelectionBoxGeometry.hitTestSelectionHandles(
                center,
                center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )

        // Far outside returns NONE
        assertEquals(
            CanvasHandle.NONE,
            SelectionBoxGeometry.hitTestSelectionHandles(
                Offset(center.x + 300f, center.y + 300f),
                center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )
    }

    @Test
    fun hitTest_rotatedSelectionBoxTracksRotatedHandlesAccurately() {
        val center = Offset(500f, 500f)
        val w = 220f
        val h = 100f
        val angle = 90f
        val cornerRadius = 56f
        val edgeRadius = 48f
        val rotateStem = 64f

        // At 90 degrees clockwise, local TOP (0, -h/2 - stem) rotates to (+h/2 + stem, 0)
        val rotPt = Offset(center.x + h / 2f + rotateStem, center.y)
        assertEquals(
            CanvasHandle.ROTATE,
            SelectionBoxGeometry.hitTestSelectionHandles(
                rotPt, center, w, h, angle, cornerRadius, edgeRadius, rotateStem
            )
        )

        // Local BOTTOM_RIGHT (+w/2, +h/2) rotated 90 deg -> (-h/2, +w/2)
        val brScreen = Offset(center.x - h / 2f, center.y + w / 2f)
        assertEquals(
            CanvasHandle.BOTTOM_RIGHT,
            SelectionBoxGeometry.hitTestSelectionHandles(
                brScreen, center, w, h, angle, cornerRadius, edgeRadius, rotateStem
            )
        )
    }

    @Test
    fun hitTest_compactBoxPicksNearestHandleAndKeepsCenterDraggable() {
        val center = Offset(300f, 300f)
        val w = 70f
        val h = 50f
        val cornerRadius = 56f
        val edgeRadius = 48f
        val rotateStem = 60f

        // Dead center of a compact box still allows dragging the body
        assertEquals(
            CanvasHandle.BODY,
            SelectionBoxGeometry.hitTestSelectionHandles(
                center, center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )

        // Touch near bottom-right corner picks BOTTOM_RIGHT, never hijacked by TOP_LEFT
        val nearBottomRight = Offset(center.x + w / 2f + 10f, center.y + h / 2f + 10f)
        assertEquals(
            CanvasHandle.BOTTOM_RIGHT,
            SelectionBoxGeometry.hitTestSelectionHandles(
                nearBottomRight, center, w, h, 0f, cornerRadius, edgeRadius, rotateStem
            )
        )
    }

    @Test
    fun cornerProportionalResize_automaticallyScalesTextFontSize() {
        val layer = sampleTextLayer(width = 300f, height = 100f, fontSize = 50f)

        // Drag bottom-right corner by (+150, +50) -> exact 1.5x scale along diagonal
        val enlarged = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = layer,
            handle = CanvasHandle.BOTTOM_RIGHT,
            localDeltaX = 150f,
            localDeltaY = 50f,
            maintainAspectRatio = true
        )

        assertEquals(450f, enlarged.width, 0.5f)
        assertEquals(150f, enlarged.height, 0.5f)
        assertEquals(75f, enlarged.fontSize, 0.5f)
        // Top-left anchor stays fixed
        assertEquals(layer.x, enlarged.x, 0.5f)
        assertEquals(layer.y, enlarged.y, 0.5f)

        // Shrink by half (-150, -50) -> 0.5x scale
        val shrunk = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = layer,
            handle = CanvasHandle.BOTTOM_RIGHT,
            localDeltaX = -150f,
            localDeltaY = -50f,
            maintainAspectRatio = true
        )
        assertEquals(150f, shrunk.width, 0.5f)
        assertEquals(50f, shrunk.height, 0.5f)
        assertEquals(25f, shrunk.fontSize, 0.5f)
    }

    @Test
    fun cornerFreeResize_usesGeometricMeanForSmoothFontAutoScaling() {
        val layer = sampleTextLayer(width = 200f, height = 100f, fontSize = 40f)

        // 2x width (400), 2x height (200) -> sqrt(2 * 2) = 2x font size (80)
        val res = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = layer,
            handle = CanvasHandle.BOTTOM_RIGHT,
            localDeltaX = 200f,
            localDeltaY = 100f,
            maintainAspectRatio = false
        )
        assertEquals(400f, res.width, 0.5f)
        assertEquals(200f, res.height, 0.5f)
        assertEquals(80f, res.fontSize, 0.5f)

        // 4x width (800), 1x height (100) -> sqrt(4 * 1) = 2x font size (80)
        val stretched = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = layer,
            handle = CanvasHandle.BOTTOM_RIGHT,
            localDeltaX = 600f,
            localDeltaY = 0f,
            maintainAspectRatio = false
        )
        assertEquals(80f, stretched.fontSize, 0.5f)
    }

    @Test
    fun edgeResize_scalesTextFontSizeAndClampsSafely() {
        val layer = sampleTextLayer(width = 300f, height = 100f, fontSize = 40f)

        // Vertical edge drag doubles height -> doubles font size to 80
        val taller = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = layer,
            handle = CanvasHandle.BOTTOM,
            localDeltaX = 0f,
            localDeltaY = 100f,
            maintainAspectRatio = true
        )
        assertEquals(200f, taller.height, 0.5f)
        assertEquals(80f, taller.fontSize, 0.5f)

        // Horizontal edge drag widens box -> scales font up but respects comfortable height cap (88f)
        val muchWider = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = layer,
            handle = CanvasHandle.RIGHT,
            localDeltaX = 900f,
            localDeltaY = 0f,
            maintainAspectRatio = true
        )
        assertEquals(1200f, muchWider.width, 0.5f)
        assertEquals(88f, muchWider.fontSize, 0.5f)

        // Extreme shrink clamps font size to MIN_TEXT_FONT_SIZE
        val tiny = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = layer,
            handle = CanvasHandle.TOP,
            localDeltaX = 0f,
            localDeltaY = 95f,
            maintainAspectRatio = true
        )
        assertTrue(tiny.fontSize >= SelectionBoxGeometry.MIN_TEXT_FONT_SIZE)
    }

    @Test
    fun imageLayerResize_neverModifiesFontSize() {
        val imgLayer = Layer(
            id = "img-1",
            name = "Photo",
            type = LayerType.IMAGE,
            x = 0f,
            y = 0f,
            width = 400f,
            height = 300f,
            fontSize = 48f
        )

        val resized = SelectionBoxGeometry.calculateResizedLayerTransform(
            initial = imgLayer,
            handle = CanvasHandle.BOTTOM_RIGHT,
            localDeltaX = 400f,
            localDeltaY = 300f,
            maintainAspectRatio = true
        )

        assertEquals(800f, resized.width, 0.5f)
        assertEquals(600f, resized.height, 0.5f)
        assertEquals(48f, resized.fontSize, 0.01f)
    }

    @Test
    fun editorViewModel_autoScalesTextFontOnResizeAndRestoresOnUndo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = EditorViewModel(app)
        vm.addTextLayer(
            text = "Easy Editor",
            color = 0xFFFFFFFFL,
            fontSize = 50f,
            fontFamily = "Default"
        )

        val initial = vm.uiState.value.selectedLayer
        assertNotNull(initial)
        requireNotNull(initial)
        val initW = initial.width
        val initH = initial.height
        val initFont = initial.fontSize

        // Simulate canvas drag start snapshot + explicit auto-scaled transform update
        vm.pushUndoSnapshot()
        vm.updateLayerTransform(
            layerId = initial.id,
            x = initial.x,
            y = initial.y,
            width = initW * 1.5f,
            height = initH * 1.5f,
            rotation = initial.rotation,
            fontSize = initFont * 1.5f
        )

        val afterCanvasResize = vm.uiState.value.selectedLayer!!
        assertEquals(initW * 1.5f, afterCanvasResize.width, 0.5f)
        assertEquals(initFont * 1.5f, afterCanvasResize.fontSize, 0.5f)

        // Simulate Transform panel resize (fontSize = null triggers automatic dimension-ratio scaling)
        vm.updateLayerTransform(
            layerId = initial.id,
            x = afterCanvasResize.x,
            y = afterCanvasResize.y,
            width = afterCanvasResize.width * 2f,
            height = afterCanvasResize.height * 2f,
            rotation = afterCanvasResize.rotation
        )
        val afterPanelResize = vm.uiState.value.selectedLayer!!
        assertEquals(initFont * 3f, afterPanelResize.fontSize, 1.0f)

        // Undo restores original box dimensions and original font size
        vm.undo()
        val restored = vm.uiState.value.selectedLayer!!
        assertEquals(initW, restored.width, 0.5f)
        assertEquals(initH, restored.height, 0.5f)
        assertEquals(initFont, restored.fontSize, 0.5f)
    }
}
