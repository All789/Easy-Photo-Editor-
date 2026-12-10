package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.model.LayerType
import com.example.processing.ImageProcessor
import com.example.ui.EditorScreen
import com.example.ui.camera.CameraCaptureDialog
import com.example.ui.theme.EasyPhotoEditorTheme
import com.example.viewmodel.CameraCaptureViewModel
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.openWithPhotoDirectly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CameraCaptureWorkflowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun context(): Application = ApplicationProvider.getApplicationContext()

    private fun createTestBitmap(width: Int = 800, height: Int = 600, color: Int = Color.BLUE): Bitmap {
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawColor(color)
        }
    }

    private fun createTempJpegFile(
        ctx: Context,
        width: Int = 1200,
        height: Int = 900,
        exifOrientation: Int = ExifInterface.ORIENTATION_NORMAL
    ): File {
        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "test_cap_${System.nanoTime()}.jpg")
        val bmp = createTestBitmap(width, height, Color.GREEN)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bmp.recycle()
        if (exifOrientation != ExifInterface.ORIENTATION_NORMAL) {
            val exif = ExifInterface(file.absolutePath)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation.toString())
            exif.saveAttributes()
        }
        return file
    }

    @Test
    fun fileProviderAndCameraPathsResolveSafely() {
        val ctx = context()
        val cameraVm = CameraCaptureViewModel()
        val tempFile = cameraVm.createTempCaptureFile(ctx)
        tempFile.writeBytes(byteArrayOf(1, 2, 3))

        val uri: Uri = cameraVm.createFileProviderUri(ctx, tempFile)
        assertEquals("content", uri.scheme)
        assertEquals("${ctx.packageName}.fileprovider", uri.authority)
        assertNotNull(FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", tempFile))
        tempFile.delete()
    }

    @Test
    fun manifestDeclaresCameraPermission() {
        val ctx = context()
        val pkgInfo = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertTrue(permissions.contains(Manifest.permission.CAMERA))
    }

    @Test
    fun decodeAndOrientBytesHandlesRotationFrontMirrorAndCorruptData() {
        val vm = CameraCaptureViewModel()
        val src = createTestBitmap(640, 480, Color.CYAN)
        val out = ByteArrayOutputStream()
        src.compress(Bitmap.CompressFormat.JPEG, 90, out)
        src.recycle()
        val jpegBytes = out.toByteArray()

        // Back camera rotated 90 deg -> 480 x 640
        val rotated = vm.decodeAndOrientBytes(
            bytes = jpegBytes,
            isFrontCamera = false,
            rotationDegrees = 90,
            maxDimension = 2048
        )
        assertNotNull(rotated)
        assertEquals(480, rotated!!.width)
        assertEquals(640, rotated.height)
        assertFalse(rotated.isRecycled)

        // Front camera mirrored + capped <= 512px
        val front = vm.decodeAndOrientBytes(
            bytes = jpegBytes,
            isFrontCamera = true,
            rotationDegrees = 0,
            maxDimension = 512
        )
        assertNotNull(front)
        assertTrue(front!!.width <= 512 && front.height <= 512)

        // Empty/corrupt bytes never crash
        val invalid = vm.decodeAndOrientBytes(
            bytes = byteArrayOf(),
            isFrontCamera = false,
            rotationDegrees = 0
        )
        assertNull(invalid)
    }

    @Test
    fun processSavedCaptureFileDecodesExifAndCleansTempFile() {
        val ctx = context()
        val vm = CameraCaptureViewModel()
        val tempFile = createTempJpegFile(
            ctx,
            width = 1600,
            height = 1200,
            exifOrientation = ExifInterface.ORIENTATION_ROTATE_90
        )
        assertTrue(tempFile.exists())

        vm.processSavedCaptureFile(ctx, tempFile, maxDimension = 1024)
        val deadline = System.currentTimeMillis() + 5000L
        while (vm.uiState.value.capturedBitmap == null && vm.uiState.value.errorMessage == null && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val captured = vm.uiState.value.capturedBitmap
        assertNotNull("Expected captured bitmap after file decode", captured)
        assertFalse(captured!!.isRecycled)
        assertTrue(captured.width <= 1024 && captured.height <= 1024)
        // Rotated 90 degrees swaps aspect ratio (landscape 1600x1200 -> portrait)
        assertTrue(captured.height > captured.width)
        assertFalse("Temp capture file should be cleaned up", tempFile.exists())
        assertFalse(vm.uiState.value.isCapturing)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun permissionDeniedShowsPermissionUiWithoutCrashing() {
        val ctx = context()
        Shadows.shadowOf(ctx).denyPermissions(Manifest.permission.CAMERA)
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA)
        )

        val vm = CameraCaptureViewModel()
        var dismissed = false

        composeTestRule.setContent {
            EasyPhotoEditorTheme {
                CameraCaptureDialog(
                    onDismiss = { dismissed = true },
                    onPhotoCaptured = {},
                    viewModel = vm
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Camera Permission Required").assertIsDisplayed()
        composeTestRule.onNodeWithTag("grant_camera_permission_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_camera_permission_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun shutterClickWhenCameraNotReadyShowsSafeErrorAndDoesNotCrash() {
        val ctx = context()
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.CAMERA)
        val vm = CameraCaptureViewModel()

        composeTestRule.setContent {
            EasyPhotoEditorTheme {
                CameraCaptureDialog(
                    onDismiss = {},
                    onPhotoCaptured = {},
                    viewModel = vm
                )
            }
        }
        composeTestRule.waitForIdle()

        // Viewfinder controls are rendered
        composeTestRule.onNodeWithTag("camera_shutter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("camera_grid_toggle_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(vm.uiState.value.showGrid)

        // Tapping Take Photo while camera HAL is unavailable/not bound must NOT crash
        composeTestRule.onNodeWithTag("camera_shutter_button").performClick()
        composeTestRule.waitForIdle()

        assertFalse(vm.uiState.value.isCapturing)
        assertNotNull(vm.uiState.value.errorMessage)
        composeTestRule.onNodeWithTag("camera_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("camera_retry_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("camera_system_fallback_button").assertIsDisplayed()
    }

    @Test
    fun endToEndCapturePreviewRetakeUsePhotoOpensInEditor() {
        val ctx = context()
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.CAMERA)
        val cameraVm = CameraCaptureViewModel()
        val editorVm = EditorViewModel(ctx)
        var deliveredBitmap by mutableStateOf<Bitmap?>(null)

        composeTestRule.setContent {
            EasyPhotoEditorTheme {
                if (deliveredBitmap == null) {
                    CameraCaptureDialog(
                        onDismiss = {},
                        onPhotoCaptured = { bmp ->
                            deliveredBitmap = bmp
                            editorVm.openWithPhotoDirectly(bmp, "Camera Photo")
                        },
                        viewModel = cameraVm
                    )
                } else {
                    EditorScreen(
                        viewModel = editorVm,
                        initialHasCreatedPage = false,
                        onNavigateHome = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Simulate successful capture delivery (as OnImageSavedCallback -> decode does)
        val firstBmp = createTestBitmap(1024, 768, Color.MAGENTA)
        cameraVm.onPhotoCaptured(firstBmp)
        composeTestRule.waitForIdle()

        // Preview dialog is displayed
        composeTestRule.onNodeWithText("Photo Preview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("camera_retake_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("camera_use_photo_button").assertIsDisplayed()

        // Test Retake flow cleanly returns to viewfinder
        composeTestRule.onNodeWithTag("camera_retake_button").performClick()
        composeTestRule.waitForIdle()
        assertNull(cameraVm.uiState.value.capturedBitmap)
        composeTestRule.onNodeWithTag("camera_shutter_button").assertIsDisplayed()

        // Capture second photo and tap Use Photo
        val secondBmp = createTestBitmap(1280, 960, Color.YELLOW)
        cameraVm.onPhotoCaptured(secondBmp)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("camera_use_photo_button").performClick()
        composeTestRule.waitForIdle()

        // Verify photo returned and opened cleanly in EditorScreen + EditorViewModel
        assertNotNull(deliveredBitmap)
        val editorState = editorVm.uiState.value
        assertTrue(editorState.hasActiveProject)
        assertEquals("Camera Photo", editorState.projectName)
        assertEquals(1280, editorState.canvasDimensions.width)
        assertEquals(960, editorState.canvasDimensions.height)
        assertEquals(1, editorState.layers.size)
        assertEquals(LayerType.IMAGE, editorState.layers.first().type)
        assertNotNull(editorState.layers.first().bitmap)
        assertFalse(editorState.layers.first().bitmap!!.isRecycled)

        // Editor screen toolbar/actions render cleanly without crashing
        composeTestRule.onNodeWithTag("editor_back_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_save_button").assertIsDisplayed()
    }

    @Test
    fun homeScreenCameraCardOpensCameraCaptureDialog() {
        val ctx = context()
        Shadows.shadowOf(ctx).denyPermissions(Manifest.permission.CAMERA)
        val editorVm = EditorViewModel(ctx)

        composeTestRule.setContent {
            EasyPhotoEditorTheme {
                com.example.ui.HomeScreen(
                    viewModel = editorVm,
                    onOpenEditor = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_camera_card").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Camera Permission Required").assertIsDisplayed()
        composeTestRule.onNodeWithTag("grant_camera_permission_button").assertIsDisplayed()
    }

    @Test
    fun viewModelCapabilitiesAndFlashSafety() {
        val vm = CameraCaptureViewModel()
        // Flash disabled when no flash unit
        vm.setCameraCapabilities(isReady = true, hasFlashUnit = false, hasMultipleCameras = false)
        vm.cycleFlashMode()
        assertEquals(ImageCapture.FLASH_MODE_OFF, vm.uiState.value.flashMode)

        // Lens toggle ignored when single camera device
        vm.toggleLensFacing()
        assertEquals(CameraSelector.LENS_FACING_BACK, vm.uiState.value.lensFacing)

        // Enabled when flash + dual cameras exist
        vm.setCameraCapabilities(isReady = true, hasFlashUnit = true, hasMultipleCameras = true)
        vm.cycleFlashMode()
        assertEquals(ImageCapture.FLASH_MODE_ON, vm.uiState.value.flashMode)
        vm.toggleLensFacing()
        assertEquals(CameraSelector.LENS_FACING_FRONT, vm.uiState.value.lensFacing)
    }
}
