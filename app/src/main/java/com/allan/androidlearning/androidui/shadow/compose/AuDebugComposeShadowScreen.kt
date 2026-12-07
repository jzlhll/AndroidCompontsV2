package com.allan.androidlearning.androidui.shadow.compose

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.allan.androidlearning.R
import com.allan.androidlearning.androidui.shadow.AuDebugShadowPhoto
import com.allan.androidlearning.androidui.shadow.loadAuDebugShadowPhoto
import com.au.module_android.log.logEx
import com.au.module_androiduiex.styles.ComposeBackdropBlurState
import com.au.module_androiduiex.styles.ComposeBackdropBlurWhiteBlock
import com.au.module_androiduiex.styles.ComposeBackdropLiquidGlassLayer
import com.au.module_androiduiex.styles.ComposeTypography
import com.au.module_androiduiex.styles.composeBackdropBlurSource
import com.au.module_androiduiex.styles.composeBlurredCircleBackground
import com.au.module_androiduiex.styles.composeCenteredBlurShadow
import com.au.module_androiduiex.styles.composeLiquidGlass
import com.au.module_androiduiex.styles.composeOffsetBlurShadow
import com.au.module_androiduiex.styles.composeShadowWhiteBlock
import com.au.module_androiduiex.styles.rememberComposeBackdropBlurState
import kotlinx.coroutines.CancellationException

@Composable
fun AuDebugComposeShadowScreen(
    imageUri: Uri,
    onBackClick: () -> Unit,
) {
    val photo = rememberShadowPhoto(imageUri) ?: return
    val image = remember(photo) { photo.image.asImageBitmap() }
    val regularBackdrop = remember(photo) { photo.regularBackdrop?.asImageBitmap() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF6F1)),
    ) {
        AuDebugComposeShadowHeader(onBackClick)
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 24.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(64.dp),
        ) {
            AuDebugShadowSampleColumnItem {
                AuDebugShadowWhiteBlockSample()
            }
            AuDebugShadowSampleColumnItem {
                AuDebugCenteredBlurShadowSample(image = image)
            }
            AuDebugShadowSampleColumnItem {
                AuDebugOffsetBlurShadowSample(image = image)
            }
            AuDebugShadowImageSamples(image)
            if (regularBackdrop != null) {
                AuDebugShadowImageSamples(image, regularBackdrop)
            }
        }
    }
}

@Composable
private fun rememberShadowPhoto(imageUri: Uri): AuDebugShadowPhoto? {
    val context = LocalContext.current.applicationContext
    var photo by remember(imageUri) { mutableStateOf<AuDebugShadowPhoto?>(null) }

    LaunchedEffect(imageUri) {
        photo = try {
            loadAuDebugShadowPhoto(context, imageUri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logEx(throwable = e) { "Load Au debug compose shadow image failed" }
            null
        }
    }

    return photo
}

@Composable
private fun AuDebugComposeShadowHeader(onBackClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_au_debug_shadow_back),
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .clickable(onClick = onBackClick),
        )
        BasicText(
            text = "Compose Shadow",
            style = ComposeTypography.Font20M.copy(
                color = Color(0xFF404040),
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        Spacer(modifier = Modifier.size(36.dp))
    }
}

@Composable
private fun AuDebugShadowSampleColumnItem(
    widthFraction: Float = 0.65f,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.fillMaxWidth(widthFraction)) {
            content()
        }
    }
}

@Composable
private fun AuDebugShadowSampleCard(
    title: String,
    content: @Composable BoxScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        AuDebugShadowText(text = title)
        Spacer(modifier = Modifier.height(48.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
            content = content,
        )
    }
}

@Composable
private fun AuDebugShadowText(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = ComposeTypography.Font12M.copy(color = Color(0xFF404040)),
        modifier = modifier,
    )
}

@Composable
private fun AuDebugShadowWhiteBlockSample() {
    AuDebugShadowSampleCard(title = "composeShadowWhiteBlock") {
        Box(
            modifier = Modifier
                .size(88.dp)
                .composeShadowWhiteBlock(
                    cornerRadius = 16.dp,
                    strokeWidth = 1.dp,
                    shadowColor = Color(0x10000000),
                    shadowBlurRadius = 32.dp,
                    shadowSpread = 1.dp,
                    backgroundColor = Color(0xCCFFFFFF),
                    strokeColor = Color(0xFFFFFFFF),
                ),
            contentAlignment = Alignment.Center,
        ) {
            AuDebugShadowText(text = "White")
        }
    }
}

@Composable
private fun AuDebugCenteredBlurShadowSample(image: ImageBitmap) {
    AuDebugShadowSampleCard(title = "composeCenteredBlurShadow") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .composeCenteredBlurShadow(
                    cornerRadius = 16.dp,
                    shadowColor = Color(0x1A404040),
                    blurRadius = 32.dp,
                )
                .background(Color(0xFFFFFFFF), RoundedCornerShape(16.dp))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            AuDebugShadowText(
                text = "Now Playing",
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun AuDebugOffsetBlurShadowSample(image: ImageBitmap) {
    AuDebugShadowSampleCard(title = "composeOffsetBlurShadow") {
        Column(
            modifier = Modifier.fillMaxWidth(0.75f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AuDebugOffsetBlurShadowPreview(
                image = image,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
            Spacer(modifier = Modifier.height(36.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .composeOffsetBlurShadow(
                        cornerRadius = 24.dp,
                        shadowColor = Color(0x1A404040),
                        blurRadius = 10.dp,
                        offsetY = 12.dp,
                    )
                    .background(Color(0xFFFFFFFF), RoundedCornerShape(24.dp)),
            )
        }
    }
}

@Composable
private fun AuDebugOffsetBlurShadowPreview(
    image: ImageBitmap,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val panelWidth = maxWidth * 0.74f
        val panelHeight = maxHeight * 0.32f
        val horizontalPadding = maxWidth * 0.1f
        val verticalPadding = maxHeight * 0.1f

        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(18.dp)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = horizontalPadding, top = verticalPadding)
                .width(panelWidth)
                .height(panelHeight)
                .composeOffsetBlurShadow(
                    cornerRadius = 18.dp,
                    shadowColor = Color(0x1A404040),
                    blurRadius = 8.dp,
                    offsetY = 2.dp,
                )
                .background(Color(0x94FFFFFF), RoundedCornerShape(18.dp)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = horizontalPadding, bottom = verticalPadding)
                .width(panelWidth)
                .height(panelHeight)
                .composeOffsetBlurShadow(
                    cornerRadius = 18.dp,
                    shadowColor = Color(0x1A404040),
                    blurRadius = 16.dp,
                    offsetY = 4.dp,
                )
                .background(Color(0xBDFFFFFF), RoundedCornerShape(18.dp)),
        )
    }
}

@Composable
private fun AuDebugShadowImageSamples(image: ImageBitmap, regularBackdrop: ImageBitmap? = null) {
    AuDebugShadowSampleColumnItem(widthFraction = 0.85f) {
        AuDebugBackdropBlurSample(image, regularBackdrop)
    }
    AuDebugShadowSampleColumnItem {
        AuDebugBlurredCircleBackgroundSample(regularBackdrop ?: image, liquidGlass = regularBackdrop != null)
    }
}

@Composable
private fun AuDebugBackdropBlurSample(image: ImageBitmap, regularBackdrop: ImageBitmap?) {
    val title = if (regularBackdrop != null) {
        "AGSL Regular 背景液态玻璃\nComposeBackdropLiquidGlassLayer"
    } else "ComposeBackdropBlurWhiteBlock"
    AuDebugShadowSampleCard(title = title) {
        AuDebugBackdropBlurPreview(
            image = image,
            regularBackdrop = regularBackdrop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f / 1.33f),
        )
    }
}

@Composable
private fun AuDebugBackdropBlurPreview(
    image: ImageBitmap,
    regularBackdrop: ImageBitmap?,
    modifier: Modifier,
) {
    val blurState = rememberComposeBackdropBlurState()
    val liquidGlass = regularBackdrop != null
    Box(modifier = modifier) {
        val imageModifier = Modifier.matchParentSize().clip(RoundedCornerShape(16.dp))
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = if (liquidGlass) imageModifier else imageModifier.composeBackdropBlurSource(blurState),
        )
        if (regularBackdrop != null) {
            Image(
                bitmap = regularBackdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageModifier.composeBackdropBlurSource(blurState, drawSource = false),
            )
        }
        AuDebugBackdropBlurBlock(
            state = blurState,
            liquidGlass = liquidGlass,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 18.dp),
        )
        AuDebugBackdropBlurBlock(
            state = blurState,
            liquidGlass = liquidGlass,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 16.dp, top = 18.dp),
        )
        AuDebugBackdropBlurBlock(
            state = blurState,
            liquidGlass = liquidGlass,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
        )
        AuDebugBackdropBlurBlock(
            state = blurState,
            liquidGlass = liquidGlass,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 18.dp),
        )
        AuDebugBackdropBlurBlock(
            state = blurState,
            liquidGlass = liquidGlass,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 18.dp),
        )
    }
}

@Composable
private fun AuDebugBackdropBlurBlock(
    state: ComposeBackdropBlurState,
    liquidGlass: Boolean,
    modifier: Modifier,
) {
    val blockModifier = modifier.size(width = 112.dp, height = 48.dp)
    if (liquidGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Box(
            modifier = blockModifier.composeCenteredBlurShadow(
                cornerRadius = 16.dp,
                shadowColor = Color(0x10000000),
                blurRadius = 32.dp,
            ),
            contentAlignment = Alignment.Center,
        ) {
            ComposeBackdropLiquidGlassLayer(state, Modifier.matchParentSize())
            BasicText(
                text = "Backdrop",
                style = ComposeTypography.Font12M.copy(color = Color.White, fontWeight = FontWeight.Bold),
            )
        }
        return
    }
    ComposeBackdropBlurWhiteBlock(
        state = state,
        modifier = blockModifier,
        cornerRadius = 16.dp,
        backgroundBlurRadius = 16.dp,
        strokeWidth = 1.dp,
        shadowColor = Color(0x10000000),
        shadowBlurRadius = 32.dp,
        shadowSpread = 0.dp,
        backgroundColor = Color(0xCCFFFFFF),
        strokeColor = Color(0xFFFFFFFF),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            AuDebugShadowText(text = "Backdrop")
        }
    }
}

@Composable
private fun AuDebugBlurredCircleBackgroundSample(image: ImageBitmap, liquidGlass: Boolean) {
    val title = if (liquidGlass) "AGSL Regular 圆形液态玻璃\ncomposeLiquidGlass" else "composeBlurredCircleBackground"
    AuDebugShadowSampleCard(title = title) {
        Box(
            modifier = Modifier.size(88.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().then(
                    if (liquidGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Modifier.composeLiquidGlass(cornerRadius = 44.dp)
                    } else {
                        Modifier.composeBlurredCircleBackground(
                            blurRadius = 4.dp,
                            overlayColor = Color(0x80D9D9D9),
                        )
                    },
                ),
            ) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Image(
                painter = painterResource(R.drawable.ic_au_debug_shadow_play),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}
