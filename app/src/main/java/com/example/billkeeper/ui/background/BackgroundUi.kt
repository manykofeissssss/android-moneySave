@file:Suppress("DEPRECATION")

package com.example.billkeeper.ui.background

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import com.canhub.cropper.CropImageView
import com.example.billkeeper.background.BackgroundPreferences
import com.example.billkeeper.background.BackgroundImageSampling
import com.example.billkeeper.background.AppearancePreferences
import com.example.billkeeper.background.AppearanceSettings
import com.example.billkeeper.background.BackgroundStyle
import com.example.billkeeper.ui.theme.BillKeeperTheme
import com.example.billkeeper.ui.theme.DefaultLedgerSeed
import com.example.billkeeper.ui.theme.LedgerPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LIGHT_BACKGROUND_ALPHA = 0.45f
private const val DARK_BACKGROUND_ALPHA = 0.52f
private const val LIGHT_SCRIM_ALPHA = 0.08f
private const val DARK_SCRIM_ALPHA = 0.22f

private enum class ColorTarget {
    THEME,
    BACKGROUND
}

@Composable
fun AppBackground(
    preferences: BackgroundPreferences,
    settings: AppearanceSettings,
    darkTheme: Boolean,
    revision: Int,
    modifier: Modifier = Modifier
) {
    val showImage = settings.backgroundStyle == BackgroundStyle.IMAGE && preferences.hasCustomBackground
    val image by rememberFileBitmap(
        preferences = preferences,
        load = showImage,
        revision = revision
    )
    val backgroundColor = if (!darkTheme && settings.backgroundStyle == BackgroundStyle.SOLID_COLOR) {
        settings.backgroundColorArgb?.let(::Color) ?: MaterialTheme.colorScheme.background
    } else {
        MaterialTheme.colorScheme.background
    }
    val imageAlpha = if (darkTheme) DARK_BACKGROUND_ALPHA else LIGHT_BACKGROUND_ALPHA
    val scrimColor = if (darkTheme) {
        Color.Black.copy(alpha = DARK_SCRIM_ALPHA)
    } else {
        Color.White.copy(alpha = LIGHT_SCRIM_ALPHA)
    }

    Box(modifier = modifier.background(backgroundColor)) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = imageAlpha
            )
            Box(Modifier.fillMaxSize().background(scrimColor))
        }
    }
}

@Composable
fun BackgroundSettingsScreen(
    preferences: BackgroundPreferences,
    appearancePreferences: AppearancePreferences,
    settings: AppearanceSettings,
    darkTheme: Boolean,
    onBackgroundChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var removeStoredImage by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var pendingThemeColorArgb by remember(settings) { mutableStateOf(settings.themeSeedArgb) }
    var pendingBackgroundStyle by remember(settings) { mutableStateOf(settings.backgroundStyle) }
    var pendingBackgroundColorArgb by remember(settings) { mutableStateOf(settings.backgroundColorArgb) }
    var colorTarget by remember { mutableStateOf(ColorTarget.THEME) }
    val defaultBackgroundColor = MaterialTheme.colorScheme.background.toArgb()
    val activeColor = when (colorTarget) {
        ColorTarget.THEME -> Color(pendingThemeColorArgb ?: DefaultLedgerSeed)
        ColorTarget.BACKGROUND -> Color(pendingBackgroundColorArgb ?: defaultBackgroundColor)
    }

    val cropColors = MaterialTheme.colorScheme
    val cropLauncher = rememberLauncherForActivityResult(CropImageContract()) { result ->
        if (result.isSuccessful) {
            pendingUri = result.uriContent
            pendingBackgroundStyle = BackgroundStyle.IMAGE
            removeStoredImage = false
            errorMessage = null
        } else if (result.error != null) {
            errorMessage = result.error?.localizedMessage ?: "图片裁剪失败"
        }
    }
    val imagePicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        uri?.let {
            cropLauncher.launch(
                CropImageContractOptions(
                    uri = it,
                    cropImageOptions = CropImageOptions(
                        fixAspectRatio = true,
                        aspectRatioX = 9,
                        aspectRatioY = 16,
                        guidelines = CropImageView.Guidelines.ON,
                        multiTouchEnabled = true,
                        outputCompressFormat = Bitmap.CompressFormat.JPEG,
                        outputCompressQuality = 90,
                        outputRequestWidth = 1080,
                        outputRequestHeight = 1920,
                        outputRequestSizeOptions = CropImageView.RequestSizeOptions.RESIZE_EXACT,
                        activityTitle = "裁剪背景图",
                        cropMenuCropButtonTitle = "完成",
                        toolbarColor = cropColors.surface.toArgb(),
                        toolbarTitleColor = cropColors.onSurface.toArgb(),
                        toolbarBackButtonColor = cropColors.primary.toArgb(),
                        toolbarTintColor = cropColors.primary.toArgb(),
                        activityMenuIconColor = cropColors.primary.toArgb(),
                        activityMenuTextColor = cropColors.primary.toArgb(),
                        activityBackgroundColor = cropColors.surfaceContainerLow.toArgb(),
                        progressBarColor = cropColors.primary.toArgb()
                    )
                )
            )
        }
    }

    val preview by rememberUriBitmap(pendingUri)
    val currentBackground by rememberFileBitmap(
        preferences = preferences,
        load = preferences.hasCustomBackground && !removeStoredImage && pendingUri == null,
        revision = 0,
        maxWidth = 1024,
        maxHeight = 1024
    )
    val displayedPreview = preview ?: currentBackground

    fun selectColor(color: Color) {
        when (colorTarget) {
            ColorTarget.THEME -> pendingThemeColorArgb = color.toArgb()
            ColorTarget.BACKGROUND -> {
                pendingBackgroundColorArgb = color.toArgb()
                pendingBackgroundStyle = BackgroundStyle.SOLID_COLOR
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!darkTheme) {
                LedgerPanel {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AppearanceOptions(
                            options = listOf("主题色", "背景色"),
                            selectedIndex = colorTarget.ordinal,
                            onSelect = { colorTarget = ColorTarget.entries[it] }
                        )
                        ColorSwatches(
                            selectedColor = activeColor,
                            onColorSelected = ::selectColor
                        )
                        HsvColorPicker(
                            color = activeColor,
                            onColorChange = ::selectColor
                        )
                        AppearancePreview(
                            themeSeed = pendingThemeColorArgb,
                            background = pendingBackgroundColorArgb.takeIf {
                                pendingBackgroundStyle == BackgroundStyle.SOLID_COLOR
                            }
                        )
                    }
                }
            }

            LedgerPanel {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("背景样式", style = MaterialTheme.typography.titleMedium)
                    AppearanceOptions(
                        options = listOf("纯色", "图片"),
                        selectedIndex = pendingBackgroundStyle.ordinal,
                        onSelect = { pendingBackgroundStyle = BackgroundStyle.entries[it] }
                    )
                    if (pendingBackgroundStyle == BackgroundStyle.IMAGE) {
                        ImageBackgroundPreview(
                            image = displayedPreview,
                            darkTheme = darkTheme
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            imagePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(
                            Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (preferences.hasCustomBackground || pendingUri != null) "重新选择图片" else "选择背景图片")
                    }
                    if (preferences.hasCustomBackground || pendingUri != null) {
                        TextButton(
                            onClick = {
                                pendingUri = null
                                removeStoredImage = true
                                pendingBackgroundStyle = BackgroundStyle.SOLID_COLOR
                            },
                            enabled = !isSaving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("移除背景图片", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (darkTheme) {
                        Text(
                            "切换到浅色模式后，可调整主题色和背景色。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        errorMessage?.let { message ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    pendingThemeColorArgb = null
                    pendingBackgroundStyle = BackgroundStyle.SOLID_COLOR
                    pendingBackgroundColorArgb = null
                    pendingUri = null
                },
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface)
            ) { Text("恢复默认外观", style = MaterialTheme.typography.titleSmall) }
            Button(
                onClick = {
                    if (pendingBackgroundStyle == BackgroundStyle.IMAGE &&
                        pendingUri == null &&
                        (!preferences.hasCustomBackground || removeStoredImage)
                    ) {
                        errorMessage = "请先选择背景图片"
                        return@Button
                    }
                    isSaving = true
                    scope.launch {
                        runCatching {
                            pendingUri?.let { uri ->
                                preferences.saveBackground(uri)
                            }
                            if (removeStoredImage) {
                                preferences.clearBackground()
                            }
                            appearancePreferences.update(
                                AppearanceSettings(
                                    themeSeedArgb = pendingThemeColorArgb,
                                    backgroundStyle = pendingBackgroundStyle,
                                    backgroundColorArgb = pendingBackgroundColorArgb
                                )
                            )
                        }.onSuccess {
                            isSaving = false
                            onBackgroundChanged()
                        }.onFailure {
                            errorMessage = it.localizedMessage ?: "外观设置保存失败"
                            isSaving = false
                        }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isSaving) "应用中" else "应用", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun AppearanceOptions(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.surfaceContainerLow, RoundedCornerShape(14.dp))
            .selectableGroup()
            .padding(3.dp)
    ) {
        options.forEachIndexed { index, title ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) scheme.primaryContainer else Color.Transparent)
                    .selectable(selected, role = Role.RadioButton, onClick = { onSelect(index) })
                    .heightIn(min = 42.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selected) {
                        Icon(
                            Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = scheme.primary
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HsvColorPicker(
    color: Color,
    onColorChange: (Color) -> Unit
) {
    val hsv = remember(color) {
        FloatArray(3).also { AndroidColor.colorToHSV(color.toArgb(), it) }
    }
    val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], 1f, 1f)))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(146.dp)
                .clip(RoundedCornerShape(12.dp))
                .colorDrag { position, size ->
                    val saturation = (position.x / size.width).coerceIn(0f, 1f)
                    val value = (1f - position.y / size.height).coerceIn(0f, 1f)
                    onColorChange(Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], saturation, value))))
                }
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val inset = minOf(12.dp.toPx(), size.minDimension / 2)
            val selector = Offset(
                (hsv[1] * size.width).coerceIn(inset, size.width - inset),
                ((1f - hsv[2]) * size.height).coerceIn(inset, size.height - inset)
            )
            drawCircle(Color.Black.copy(alpha = 0.7f), 10.dp.toPx(), selector, style = Stroke(4.dp.toPx()))
            drawCircle(Color.White, 8.dp.toPx(), selector, style = Stroke(3.dp.toPx()))
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(12.dp))
                .colorDrag { position, size ->
                    val hue = (position.x / size.width).coerceIn(0f, 1f) * 360f
                    onColorChange(Color(AndroidColor.HSVToColor(floatArrayOf(hue, hsv[1], hsv[2]))))
                }
        ) {
            drawRect(
                Brush.horizontalGradient(
                    listOf(
                        Color.Red,
                        Color.Yellow,
                        Color.Green,
                        Color.Cyan,
                        Color.Blue,
                        Color.Magenta,
                        Color.Red
                    )
                )
            )
            val inset = minOf(4.dp.toPx(), size.width / 2)
            val x = (hsv[0] / 360f * size.width).coerceIn(inset, size.width - inset)
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
            drawLine(Color.Black.copy(alpha = 0.6f), Offset(x - 2.dp.toPx(), 0f), Offset(x - 2.dp.toPx(), size.height), 1.dp.toPx())
            drawLine(Color.Black.copy(alpha = 0.6f), Offset(x + 2.dp.toPx(), 0f), Offset(x + 2.dp.toPx(), size.height), 1.dp.toPx())
        }
    }
}

@Composable
private fun ColorSwatches(
    selectedColor: Color,
    onColorSelected: (Color) -> Unit
) {
    val colors = remember {
        listOf(
            DefaultLedgerSeed.toLong(),
            0xFF1B5E20,
            0xFF1565C0,
            0xFF00695C,
            0xFF6A1B9A,
            0xFFC62828,
            0xFFEF6C00,
            0xFF37474F,
            0xFF7B1FA2
        ).map { Color(it) }
    }
    LazyRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(colors) { swatch ->
            val selected = swatch.toArgb() == selectedColor.toArgb()
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "颜色 #%06X".format(swatch.toArgb() and 0xFFFFFF) }
                    .selectable(selected, role = Role.RadioButton, onClick = { onColorSelected(swatch) })
                    .border(
                        width = 2.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = CircleShape
                    )
                    .padding(4.dp)
                    .background(swatch, CircleShape)
            )
        }
    }
}

@Composable
private fun AppearancePreview(
    themeSeed: Int?,
    background: Int?
) {
    BillKeeperTheme(
        darkTheme = false,
        themeSeedArgb = themeSeed,
        backgroundColorArgb = background
    ) {
        val scheme = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = scheme.background,
            contentColor = scheme.onBackground,
            border = BorderStroke(1.dp, scheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("外观预览", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(scheme.surface, scheme.primaryContainer, scheme.primary).forEach { color ->
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(1.dp, scheme.outlineVariant, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageBackgroundPreview(
    image: ImageBitmap?,
    darkTheme: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (image == null) {
            Text("尚未选择背景图片")
        } else {
            Image(
                bitmap = image,
                contentDescription = "背景预览",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = if (darkTheme) DARK_BACKGROUND_ALPHA else LIGHT_BACKGROUND_ALPHA
            )
            Box(
                Modifier.fillMaxSize().background(
                    if (darkTheme) Color.Black.copy(alpha = DARK_SCRIM_ALPHA)
                    else Color.White.copy(alpha = LIGHT_SCRIM_ALPHA)
                )
            )
        }
    }
}

@Composable
private fun Modifier.colorDrag(onPosition: (Offset, IntSize) -> Unit): Modifier {
    // Changing the preview color should not restart the gesture in progress.
    val update by rememberUpdatedState(onPosition)
    return this
        .pointerInput(Unit) {
            detectTapGestures { position -> update(position, size) }
        }
        .pointerInput(Unit) {
            detectDragGestures { change, _ ->
                update(change.position, size)
                change.consume()
            }
        }
}

@Composable
private fun rememberFileBitmap(
    preferences: BackgroundPreferences,
    load: Boolean,
    revision: Int,
    maxWidth: Int = 1080,
    maxHeight: Int = 1920
) = produceState<ImageBitmap?>(
    initialValue = null,
    key1 = preferences,
    key2 = load,
    key3 = Triple(revision, maxWidth, maxHeight)
) {
    value = if (load) {
        preferences.loadBackgroundBitmap(maxWidth, maxHeight)?.asImageBitmap()
    } else {
        null
    }
}

@Composable
private fun rememberUriBitmap(uri: Uri?) = run {
    val context = LocalContext.current
    produceState<ImageBitmap?>(initialValue = null, key1 = uri) {
        value = uri?.let {
            withContext(Dispatchers.IO) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(it).use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                val options = BitmapFactory.Options().apply {
                    inSampleSize = BackgroundImageSampling.sampleSize(
                        bounds.outWidth, bounds.outHeight, 1024, 1024
                    )
                }
                context.contentResolver.openInputStream(it).use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
                }
            }
        }
    }
}
