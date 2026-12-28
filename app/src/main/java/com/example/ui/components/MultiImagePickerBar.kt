package com.example.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SoundEngine
import com.example.core.ImageUtils
import com.example.i18n.AppStrings
import com.example.ui.theme.LocalNabraawyColors

/**
 * Gemini / ChatGPT style input composer featuring a circular '+' attachment button
 * that opens a luxury bottom sheet with Camera, Multi-Image Gallery, optional Import Last Lesson,
 * and Clear Photos options, plus an attached thumbnail strip right above the text field.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlusAttachmentComposer(
    textValue: String,
    onTextChange: (String) -> Unit,
    placeholder: String,
    bitmaps: List<Bitmap>,
    strings: AppStrings,
    soundEngine: SoundEngine,
    onAddBitmaps: (List<Bitmap>) -> Unit,
    onRemoveBitmapAt: (Int) -> Unit,
    onClearBitmaps: () -> Unit,
    onImportLastLesson: (() -> Unit)? = null,
    minLines: Int = 3,
    maxLines: Int = 7,
    testTagPrefix: String
) {
    val palette = LocalNabraawyColors.current
    val context = LocalContext.current
    var showCamera by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val decoded = uris.mapNotNull { ImageUtils.decodeUriToSafeBitmap(context, it) }
            if (decoded.isNotEmpty()) {
                onAddBitmaps(decoded)
            } else {
                Toast.makeText(context, strings.friendlyErrorGeneric, Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showCamera) {
        CameraCaptureModal(
            strings = strings,
            soundEngine = soundEngine,
            onCaptured = { bmp ->
                onAddBitmaps(listOf(bmp))
                showCamera = false
            },
            onDismiss = { showCamera = false }
        )
    }

    if (showAttachSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = sheetState,
            containerColor = palette.cardBg,
            contentColor = palette.primaryText,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.attachMenuTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.gold
                )
                GoldHairlineDivider(color = palette.gold)

                AttachSheetOptionRow(
                    title = strings.cameraBtn,
                    subtitle = strings.cameraFrameHint,
                    icon = Icons.Filled.CameraAlt,
                    soundEngine = soundEngine,
                    testTagName = "${testTagPrefix}_sheet_camera_button",
                    onClick = {
                        showAttachSheet = false
                        showCamera = true
                    }
                )
                AttachSheetOptionRow(
                    title = strings.galleryBtn,
                    subtitle = if (bitmaps.isEmpty()) "1 - 6" else "${bitmaps.size} / 6",
                    icon = Icons.Filled.PhotoLibrary,
                    soundEngine = soundEngine,
                    testTagName = "${testTagPrefix}_sheet_gallery_button",
                    onClick = {
                        showAttachSheet = false
                        multiPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
                if (onImportLastLesson != null) {
                    AttachSheetOptionRow(
                        title = strings.importLastLesson,
                        subtitle = strings.tabTeacher,
                        icon = Icons.Filled.FileDownload,
                        soundEngine = soundEngine,
                        testTagName = "${testTagPrefix}_sheet_import_button",
                        onClick = {
                            showAttachSheet = false
                            onImportLastLesson()
                        }
                    )
                }
                if (bitmaps.isNotEmpty()) {
                    AttachSheetOptionRow(
                        title = strings.clearPhotosBtn,
                        subtitle = "${bitmaps.size} ${strings.photosAttachedSuffix}",
                        icon = Icons.Filled.DeleteSweep,
                        isDestructive = true,
                        soundEngine = soundEngine,
                        testTagName = "${testTagPrefix}_sheet_clear_button",
                        onClick = {
                            showAttachSheet = false
                            onClearBitmaps()
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Attached image thumbnails preview strip right above the composer
        if (bitmaps.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.gold.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "${bitmaps.size} ${strings.photosAttachedSuffix}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.gold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(bitmaps) { idx, bmp ->
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.2.dp, palette.goldBorder, RoundedCornerShape(14.dp))
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "${strings.cameraBtn} ${idx + 1}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        IconButton(
                            onClick = {
                                soundEngine.playClick()
                                onRemoveBitmapAt(idx)
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(1.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(palette.screenBg.copy(alpha = 0.88f))
                                    .border(1.dp, palette.goldBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = strings.removeImage,
                                    tint = palette.gold,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Sleek Gemini / ChatGPT Style Composer Row: Circular '+' button + Text Input
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LuxuryPressableBox(
                onClick = { showAttachSheet = true },
                soundEngine = soundEngine,
                shape = CircleShape,
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .background(palette.gold.copy(alpha = 0.16f), CircleShape)
                    .border(1.5.dp, palette.gold, CircleShape)
                    .testTag("${testTagPrefix}_plus_attach_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = strings.attachMenuTitle,
                    tint = palette.gold,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(26.dp)
                )
            }

            OutlinedTextField(
                value = textValue,
                onValueChange = onTextChange,
                placeholder = {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.secondaryText
                    )
                },
                minLines = minLines,
                maxLines = maxLines,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.gold,
                    unfocusedBorderColor = palette.cardBorder,
                    focusedTextColor = palette.primaryText,
                    unfocusedTextColor = palette.primaryText,
                    cursorColor = palette.gold
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_source_input")
            )
        }
    }
}

@Composable
private fun AttachSheetOptionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    soundEngine: SoundEngine,
    isDestructive: Boolean = false,
    testTagName: String,
    onClick: () -> Unit
) {
    val palette = LocalNabraawyColors.current
    val tintColor = if (isDestructive) palette.error else palette.gold
    LuxuryPressableBox(
        onClick = onClick,
        soundEngine = soundEngine,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 56.dp)
            .testTag(testTagName)
            .background(palette.elevatedCardBg, RoundedCornerShape(16.dp))
            .border(1.dp, if (isDestructive) palette.error.copy(alpha = 0.5f) else palette.cardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tintColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tintColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isDestructive) palette.error else palette.primaryText
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.secondaryText
                )
            }
        }
    }
}

@Composable
fun SubjectSelectorRow(
    subjects: List<String>,
    selectedSubject: String,
    label: String,
    hint: String,
    soundEngine: SoundEngine,
    onSelectSubject: (String) -> Unit
) {
    val palette = LocalNabraawyColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.gold
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondaryText
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subjects.forEach { subj ->
                val active = subj == selectedSubject
                LuxuryPressableBox(
                    onClick = { onSelectSubject(subj) },
                    soundEngine = soundEngine,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .background(
                            if (active) palette.gold else palette.elevatedCardBg,
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (active) palette.gold else palette.cardBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = subj,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (active) palette.screenBg else palette.primaryText,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
