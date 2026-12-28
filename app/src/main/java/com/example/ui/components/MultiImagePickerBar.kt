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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SoundEngine
import com.example.core.ImageUtils
import com.example.i18n.AppStrings
import com.example.ui.theme.LocalNabraawyColors

@Composable
fun MultiImagePickerBar(
    bitmaps: List<Bitmap>,
    strings: AppStrings,
    soundEngine: SoundEngine,
    onAddBitmaps: (List<Bitmap>) -> Unit,
    onRemoveBitmapAt: (Int) -> Unit,
    testTagPrefix: String
) {
    val palette = LocalNabraawyColors.current
    val context = LocalContext.current
    var showCamera by remember { mutableStateOf(false) }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val decoded = uris.mapNotNull { ImageUtils.decodeUriToSafeBitmap(context, it) }
            if (decoded.isNotEmpty()) {
                onAddBitmaps(decoded)
            } else {
                Toast.makeText(context, "Could not load selected images.", Toast.LENGTH_SHORT).show()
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

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LuxuryGoldButton(
                text = if (bitmaps.isEmpty()) strings.cameraBtn else strings.addMorePhotos,
                icon = Icons.Filled.CameraAlt,
                onClick = { showCamera = true },
                soundEngine = soundEngine,
                isPrimary = false,
                testTagName = "${testTagPrefix}_camera_button",
                modifier = Modifier.weight(1f)
            )
            LuxuryGoldButton(
                text = strings.galleryBtn,
                icon = Icons.Filled.PhotoLibrary,
                onClick = {
                    multiPhotoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                soundEngine = soundEngine,
                isPrimary = false,
                testTagName = "${testTagPrefix}_gallery_button",
                modifier = Modifier.weight(1f)
            )
        }

        if (bitmaps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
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
                            .size(116.dp)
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
                                .padding(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(palette.screenBg.copy(alpha = 0.88f))
                                    .border(1.dp, palette.goldBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = strings.removeImage,
                                    tint = palette.gold,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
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
