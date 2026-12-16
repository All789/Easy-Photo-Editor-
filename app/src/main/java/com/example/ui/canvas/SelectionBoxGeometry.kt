package com.example.ui.canvas

import androidx.compose.ui.geometry.Offset
import com.example.model.Layer
import com.example.model.LayerType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class LayerTransformResult(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val fontSize: Float
)

object SelectionBoxGeometry {
    const val MIN_LAYER_SIZE = 24f
    const val MIN_TEXT_FONT_SIZE = 8f
    const val MAX_TEXT_FONT_SIZE = 360f

    fun rotatedOffset(dx: Float, dy: Float, angleDeg: Float): Offset {
        if (angleDeg == 0f) return Offset(dx, dy)
        val rad = Math.toRadians(angleDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Offset(dx * c - dy * s, dx * s + dy * c)
    }

    fun unrotatedOffset(dx: Float, dy: Float, angleDeg: Float): Offset {
        return rotatedOffset(dx, dy, -angleDeg)
    }

    /**
     * Nearest-handle Euclidean hit testing with generous touch targets and corner priority.
     * Prevents adjacent handles from hijacking touches on compact/rotated text boxes while
     * keeping the inner core draggable for moving small layers.
     */
    fun hitTestSelectionHandles(
        screenPt: Offset,
        layerCenterScreen: Offset,
        layerWidthScreen: Float,
        layerHeightScreen: Float,
        rotationDeg: Float,
        cornerHitRadiusPx: Float,
        edgeHitRadiusPx: Float,
        rotateStemPx: Float,
        rotateHitRadiusPx: Float = cornerHitRadiusPx
    ): CanvasHandle {
        val local = unrotatedOffset(
            screenPt.x - layerCenterScreen.x,
            screenPt.y - layerCenterScreen.y,
            rotationDeg
        )
        val halfW = (layerWidthScreen / 2f).coerceAtLeast(1f)
        val halfH = (layerHeightScreen / 2f).coerceAtLeast(1f)

        var bestHandle = CanvasHandle.NONE
        var bestScore = Float.MAX_VALUE
        var bestRawDistance = Float.MAX_VALUE

        fun consider(handle: CanvasHandle, dist: Float, maxRadius: Float, priorityBiasPx: Float = 0f) {
            if (dist <= maxRadius) {
                val score = dist - priorityBiasPx
                if (score < bestScore) {
                    bestScore = score
                    bestRawDistance = dist
                    bestHandle = handle
                }
            }
        }

        // Rotation handle sits above the top edge midpoint
        val rotDist = hypot(local.x, local.y - (-halfH - rotateStemPx))
        consider(CanvasHandle.ROTATE, rotDist, rotateHitRadiusPx, priorityBiasPx = 4f)

        // Four corner handles (highest priority near corners)
        consider(CanvasHandle.TOP_LEFT, hypot(local.x + halfW, local.y + halfH), cornerHitRadiusPx, priorityBiasPx = 4f)
        consider(CanvasHandle.TOP_RIGHT, hypot(local.x - halfW, local.y + halfH), cornerHitRadiusPx, priorityBiasPx = 4f)
        consider(CanvasHandle.BOTTOM_LEFT, hypot(local.x + halfW, local.y - halfH), cornerHitRadiusPx, priorityBiasPx = 4f)
        consider(CanvasHandle.BOTTOM_RIGHT, hypot(local.x - halfW, local.y - halfH), cornerHitRadiusPx, priorityBiasPx = 4f)

        // Four edge handles: hittable along the edge segment between corners as well as the midpoint pill
        val edgeTrimX = min(halfW * 0.35f, cornerHitRadiusPx * 0.6f)
        val edgeMaxX = (halfW - edgeTrimX).coerceAtLeast(0f)
        val edgeTrimY = min(halfH * 0.35f, cornerHitRadiusPx * 0.6f)
        val edgeMaxY = (halfH - edgeTrimY).coerceAtLeast(0f)

        val topDist = hypot(local.x - local.x.coerceIn(-edgeMaxX, edgeMaxX), local.y + halfH)
        val bottomDist = hypot(local.x - local.x.coerceIn(-edgeMaxX, edgeMaxX), local.y - halfH)
        val leftDist = hypot(local.x + halfW, local.y - local.y.coerceIn(-edgeMaxY, edgeMaxY))
        val rightDist = hypot(local.x - halfW, local.y - local.y.coerceIn(-edgeMaxY, edgeMaxY))

        consider(CanvasHandle.TOP, topDist, edgeHitRadiusPx)
        consider(CanvasHandle.BOTTOM, bottomDist, edgeHitRadiusPx)
        consider(CanvasHandle.LEFT, leftDist, edgeHitRadiusPx)
        consider(CanvasHandle.RIGHT, rightDist, edgeHitRadiusPx)

        // If the touch is well inside the center core of a compact box, allow dragging the body
        // instead of forcing a handle grab from the dead center.
        val insideBox = abs(local.x) <= halfW && abs(local.y) <= halfH
        if (bestHandle != CanvasHandle.NONE && insideBox) {
            val inInnerCore = abs(local.x) <= halfW * 0.45f && abs(local.y) <= halfH * 0.45f
            val minHalfDim = min(halfW, halfH)
            if (inInnerCore && bestRawDistance > minHalfDim * 0.55f) {
                return CanvasHandle.BODY
            }
        }

        if (bestHandle != CanvasHandle.NONE) {
            return bestHandle
        }

        return if (insideBox) CanvasHandle.BODY else CanvasHandle.NONE
    }

    /**
     * Computes updated position, dimensions, and auto-scaled font size (for text layers)
     * from an initial layer snapshot and local unrotated drag delta.
     */
    fun calculateResizedLayerTransform(
        initial: Layer,
        handle: CanvasHandle,
        localDeltaX: Float,
        localDeltaY: Float,
        maintainAspectRatio: Boolean
    ): LayerTransformResult {
        val initW = initial.width.coerceAtLeast(MIN_LAYER_SIZE)
        val initH = initial.height.coerceAtLeast(MIN_LAYER_SIZE)
        val initCx = initial.x + initW / 2f
        val initCy = initial.y + initH / 2f

        return when (handle) {
            CanvasHandle.LEFT,
            CanvasHandle.RIGHT,
            CanvasHandle.TOP,
            CanvasHandle.BOTTOM -> {
                var newW = initW
                var newH = initH
                var cx = initCx
                var cy = initCy

                when (handle) {
                    CanvasHandle.RIGHT -> {
                        newW = (initW + localDeltaX).coerceAtLeast(MIN_LAYER_SIZE)
                        val shift = rotatedOffset((newW - initW) / 2f, 0f, initial.rotation)
                        cx += shift.x
                        cy += shift.y
                    }
                    CanvasHandle.LEFT -> {
                        newW = (initW - localDeltaX).coerceAtLeast(MIN_LAYER_SIZE)
                        val shift = rotatedOffset(-(newW - initW) / 2f, 0f, initial.rotation)
                        cx += shift.x
                        cy += shift.y
                    }
                    CanvasHandle.BOTTOM -> {
                        newH = (initH + localDeltaY).coerceAtLeast(MIN_LAYER_SIZE)
                        val shift = rotatedOffset(0f, (newH - initH) / 2f, initial.rotation)
                        cx += shift.x
                        cy += shift.y
                    }
                    CanvasHandle.TOP -> {
                        newH = (initH - localDeltaY).coerceAtLeast(MIN_LAYER_SIZE)
                        val shift = rotatedOffset(0f, -(newH - initH) / 2f, initial.rotation)
                        cx += shift.x
                        cy += shift.y
                    }
                    else -> Unit
                }

                val newFontSize = if (initial.type == LayerType.TEXT) {
                    when (handle) {
                        CanvasHandle.TOP, CanvasHandle.BOTTOM -> {
                            val scaleH = newH / initH
                            (initial.fontSize * scaleH).coerceIn(MIN_TEXT_FONT_SIZE, MAX_TEXT_FONT_SIZE)
                        }
                        CanvasHandle.LEFT, CanvasHandle.RIGHT -> {
                            val scaleW = newW / initW
                            val maxComfortableFont = max(initial.fontSize, newH * 0.88f)
                                .coerceAtMost(MAX_TEXT_FONT_SIZE)
                            (initial.fontSize * scaleW).coerceIn(MIN_TEXT_FONT_SIZE, maxComfortableFont)
                        }
                        else -> initial.fontSize
                    }
                } else {
                    initial.fontSize
                }

                LayerTransformResult(
                    x = cx - newW / 2f,
                    y = cy - newH / 2f,
                    width = newW,
                    height = newH,
                    fontSize = newFontSize
                )
            }

            CanvasHandle.TOP_LEFT,
            CanvasHandle.TOP_RIGHT,
            CanvasHandle.BOTTOM_LEFT,
            CanvasHandle.BOTTOM_RIGHT -> {
                val signX = if (handle == CanvasHandle.TOP_RIGHT || handle == CanvasHandle.BOTTOM_RIGHT) 1f else -1f
                val signY = if (handle == CanvasHandle.BOTTOM_LEFT || handle == CanvasHandle.BOTTOM_RIGHT) 1f else -1f

                val newW: Float
                val newH: Float

                if (maintainAspectRatio) {
                    // Smooth diagonal projection eliminates axis-flip jitter when dragging corners
                    val diagX = signX * initW
                    val diagY = signY * initH
                    val diagLenSq = (diagX * diagX + diagY * diagY).coerceAtLeast(1f)
                    val curX = diagX + localDeltaX
                    val curY = diagY + localDeltaY
                    val minScale = max(MIN_LAYER_SIZE / initW, MIN_LAYER_SIZE / initH)
                    val uniScale = ((curX * diagX + curY * diagY) / diagLenSq).coerceAtLeast(minScale)
                    newW = (initW * uniScale).coerceAtLeast(MIN_LAYER_SIZE)
                    newH = (initH * uniScale).coerceAtLeast(MIN_LAYER_SIZE)
                } else {
                    newW = (initW + signX * localDeltaX).coerceAtLeast(MIN_LAYER_SIZE)
                    newH = (initH + signY * localDeltaY).coerceAtLeast(MIN_LAYER_SIZE)
                }

                val localShiftX = signX * (newW - initW) / 2f
                val localShiftY = signY * (newH - initH) / 2f
                val shift = rotatedOffset(localShiftX, localShiftY, initial.rotation)
                val cx = initCx + shift.x
                val cy = initCy + shift.y

                val newFontSize = if (initial.type == LayerType.TEXT) {
                    val scaleW = newW / initW
                    val scaleH = newH / initH
                    val fontScale = if (maintainAspectRatio) scaleH else sqrt((scaleW * scaleH).coerceAtLeast(0.0001f))
                    (initial.fontSize * fontScale).coerceIn(MIN_TEXT_FONT_SIZE, MAX_TEXT_FONT_SIZE)
                } else {
                    initial.fontSize
                }

                LayerTransformResult(
                    x = cx - newW / 2f,
                    y = cy - newH / 2f,
                    width = newW,
                    height = newH,
                    fontSize = newFontSize
                )
            }

            else -> LayerTransformResult(
                x = initial.x,
                y = initial.y,
                width = initial.width,
                height = initial.height,
                fontSize = initial.fontSize
            )
        }
    }

    /**
     * Auto-scales font size when a text layer's width/height is modified programmatically
     * (e.g., via TransformToolPanel sliders or manual pixel entry).
     */
    fun scaleFontSizeForDimensionChange(
        currentFontSize: Float,
        oldWidth: Float,
        oldHeight: Float,
        newWidth: Float,
        newHeight: Float
    ): Float {
        val safeOldW = oldWidth.coerceAtLeast(1f)
        val safeOldH = oldHeight.coerceAtLeast(1f)
        val wChanged = abs(newWidth - safeOldW) > 0.5f
        val hChanged = abs(newHeight - safeOldH) > 0.5f
        if (!wChanged && !hChanged) return currentFontSize

        val scale = when {
            wChanged && hChanged -> sqrt(((newWidth / safeOldW) * (newHeight / safeOldH)).coerceAtLeast(0.0001f))
            hChanged -> newHeight / safeOldH
            else -> {
                val scaleW = newWidth / safeOldW
                val maxComfort = max(currentFontSize, newHeight * 0.88f).coerceAtMost(MAX_TEXT_FONT_SIZE)
                return (currentFontSize * scaleW).coerceIn(MIN_TEXT_FONT_SIZE, maxComfort)
            }
        }
        return (currentFontSize * scale).coerceIn(MIN_TEXT_FONT_SIZE, MAX_TEXT_FONT_SIZE)
    }
}
