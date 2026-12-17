package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.AdaptiveDuaApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.local.prefs.WidgetConfig
import com.example.data.local.prefs.WidgetFontWeight
import com.example.data.local.prefs.WidgetTextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

enum class ResponsiveWidgetTier {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

data class WidgetLayoutSpec(
    val tier: ResponsiveWidgetTier,
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val arabicFontSizeSp: Float,
    val bodyFontSizeSp: Float,
    val titleFontSizeSp: Float,
    val arabicMaxLines: Int,
    val bengaliMaxLines: Int,
    val showPronunciation: Boolean,
    val showEnglish: Boolean,
    val showSourceReference: Boolean,
    val showDecorativeMoon: Boolean,
    val showBottomActions: Boolean,
    val showLikeDislikeControls: Boolean,
) {
    companion object {
        fun fromSize(size: DpSize, config: WidgetConfig): WidgetLayoutSpec {
            val w = size.width.value
            val h = size.height.value
            val tier = when {
                w < 190f || h < 120f -> ResponsiveWidgetTier.COMPACT
                h >= 200f && w >= 220f -> ResponsiveWidgetTier.EXPANDED
                else -> ResponsiveWidgetTier.MEDIUM
            }
            return when (tier) {
                ResponsiveWidgetTier.COMPACT -> WidgetLayoutSpec(
                    tier = tier,
                    horizontalPaddingDp = if (w < 145f) 8 else 10,
                    verticalPaddingDp = if (h < 115f) 7 else 9,
                    arabicFontSizeSp = min(config.arabicTextSizeSp, if (w < 145f) 14.5f else 17f),
                    bodyFontSizeSp = min(config.textSizeSp, 11f),
                    titleFontSizeSp = 10.5f,
                    arabicMaxLines = if (h < 115f) 1 else 2,
                    bengaliMaxLines = 1,
                    showPronunciation = false,
                    showEnglish = false,
                    showSourceReference = false,
                    showDecorativeMoon = false,
                    showBottomActions = !(h < 115f && w < 145f),
                    showLikeDislikeControls = false,
                )
                ResponsiveWidgetTier.MEDIUM -> WidgetLayoutSpec(
                    tier = tier,
                    horizontalPaddingDp = 14,
                    verticalPaddingDp = 12,
                    arabicFontSizeSp = min(config.arabicTextSizeSp, if (w >= 280f) 22f else 19.5f),
                    bodyFontSizeSp = config.textSizeSp.coerceIn(11f, 14.5f),
                    titleFontSizeSp = 12f,
                    arabicMaxLines = if (h < 135f) 2 else 3,
                    bengaliMaxLines = 2,
                    showPronunciation = false,
                    showEnglish = w >= 280f && h >= 140f && config.effectiveShowEnglish(),
                    showSourceReference = false,
                    showDecorativeMoon = true,
                    showBottomActions = true,
                    showLikeDislikeControls = w >= 220f,
                )
                ResponsiveWidgetTier.EXPANDED -> WidgetLayoutSpec(
                    tier = tier,
                    horizontalPaddingDp = 16,
                    verticalPaddingDp = 14,
                    arabicFontSizeSp = if (h >= 250f) config.arabicTextSizeSp else min(config.arabicTextSizeSp, 23f),
                    bodyFontSizeSp = config.textSizeSp,
                    titleFontSizeSp = 12.5f,
                    arabicMaxLines = 4,
                    bengaliMaxLines = if (h >= 250f) 4 else 3,
                    showPronunciation = config.effectiveShowBengali() && config.showBengaliPronunciation,
                    showEnglish = config.effectiveShowEnglish(),
                    showSourceReference = true,
                    showDecorativeMoon = true,
                    showBottomActions = true,
                    showLikeDislikeControls = true,
                )
            }
        }
    }
}

class AdaptiveDuaGlanceWidget : GlanceAppWidget() {

    companion object {
        val COMPACT_SQUARE = DpSize(110.dp, 100.dp)
        val COMPACT_WIDE = DpSize(180.dp, 110.dp)
        val MEDIUM_STANDARD = DpSize(240.dp, 130.dp)
        val MEDIUM_WIDE = DpSize(300.dp, 145.dp)
        val EXPANDED_TALL = DpSize(240.dp, 220.dp)
        val EXPANDED_FULL = DpSize(310.dp, 260.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            COMPACT_SQUARE,
            COMPACT_WIDE,
            MEDIUM_STANDARD,
            MEDIUM_WIDE,
            EXPANDED_TALL,
            EXPANDED_FULL,
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as AdaptiveDuaApplication
        val config = app.prefsRepository.getWidgetConfigSnapshot()
        val recommendation = app.recommendationRepository.getOrComputeCurrentDua(
            forceRefresh = false,
            allowAiCall = false,
        )
        val backgroundBitmap = withContext(Dispatchers.IO) {
            renderDownsampledBackgroundBitmap(context, config)
        }

        provideContent {
            WidgetCardContent(
                dua = recommendation?.dua,
                config = config,
                backgroundBitmap = backgroundBitmap,
            )
        }
    }

    @Composable
    private fun WidgetCardContent(
        dua: DuaEntity?,
        config: WidgetConfig,
        backgroundBitmap: Bitmap?,
    ) {
        val size = LocalSize.current
        val spec = WidgetLayoutSpec.fromSize(size, config)
        val isCompact = spec.tier == ResponsiveWidgetTier.COMPACT

        val textColor = Color(config.textColorHex.toInt())
        val secondaryTextColor = textColor.copy(alpha = 0.88f)

        val glanceTextAlign = when (config.textAlign) {
            WidgetTextAlign.START -> TextAlign.Start
            WidgetTextAlign.CENTER -> TextAlign.Center
            WidgetTextAlign.END -> TextAlign.End
        }
        val glanceWeight = when (config.fontWeight) {
            WidgetFontWeight.NORMAL -> FontWeight.Normal
            WidgetFontWeight.MEDIUM -> FontWeight.Medium
            WidgetFontWeight.BOLD -> FontWeight.Bold
        }

        val rootModifier = GlanceModifier
            .fillMaxSize()
            .let { mod ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    mod.cornerRadius(config.cornerRadiusDp.dp)
                } else {
                    mod
                }
            }

        Box(modifier = rootModifier) {
            if (backgroundBitmap != null) {
                Image(
                    provider = ImageProvider(backgroundBitmap),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = GlanceModifier.fillMaxSize(),
                )
            }

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(
                        horizontal = spec.horizontalPaddingDp.dp,
                        vertical = spec.verticalPaddingDp.dp,
                    ),
                verticalAlignment = Alignment.Vertical.CenterVertically,
                horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
            ) {
                if (dua == null) {
                    Text(
                        text = "যাচাইকৃত দোয়া লোড করুন",
                        style = TextStyle(
                            color = ColorProvider(textColor),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                        modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                    )
                } else {
                    // Header Row
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically,
                    ) {
                        if (config.showTitle) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_dome),
                                contentDescription = null,
                                modifier = GlanceModifier.size(if (isCompact) 13.dp else 16.dp),
                            )
                            Spacer(modifier = GlanceModifier.width(5.dp))
                            Text(
                                text = dua.titleBn,
                                style = TextStyle(
                                    color = ColorProvider(secondaryTextColor),
                                    fontSize = spec.titleFontSizeSp.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight(),
                            )
                        } else {
                            Spacer(modifier = GlanceModifier.defaultWeight())
                        }

                        if (spec.showDecorativeMoon) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_moon),
                                contentDescription = null,
                                modifier = GlanceModifier.size(15.dp),
                            )
                            Spacer(modifier = GlanceModifier.width(8.dp))
                        }

                        Box(
                            modifier = GlanceModifier
                                .size(if (isCompact) 28.dp else 32.dp)
                                .clickable(actionRunCallback<RefreshWidgetAction>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_refresh),
                                contentDescription = "নতুন দোয়া",
                                modifier = GlanceModifier.size(if (isCompact) 15.dp else 18.dp),
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.defaultWeight())

                    // Main Dua Content adapted to available bounds
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(actionStartActivity<MainActivity>()),
                        horizontalAlignment = when (config.textAlign) {
                            WidgetTextAlign.START -> Alignment.Horizontal.Start
                            WidgetTextAlign.CENTER -> Alignment.Horizontal.CenterHorizontally
                            WidgetTextAlign.END -> Alignment.Horizontal.End
                        },
                    ) {
                        if (config.effectiveShowArabic()) {
                            Text(
                                text = dua.arabicText,
                                style = TextStyle(
                                    color = ColorProvider(textColor),
                                    fontSize = spec.arabicFontSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = spec.arabicMaxLines,
                            )
                        }

                        val displayPron = dua.primaryDisplayPronunciation()
                        if (spec.showPronunciation && displayPron.isNotBlank()) {
                            Spacer(modifier = GlanceModifier.height(4.dp))
                            Text(
                                text = displayPron,
                                style = TextStyle(
                                    color = ColorProvider(secondaryTextColor),
                                    fontSize = max(10.5f, spec.bodyFontSizeSp - 1f).sp,
                                    fontWeight = FontWeight.Normal,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = 2,
                            )
                        }

                        val primaryMeaning = dua.primaryDisplayMeaning(preferEnglishIfNoBengali = true)
                        if (config.effectiveShowBengali() && config.showBengaliMeaning && primaryMeaning.isNotBlank()) {
                            Spacer(modifier = GlanceModifier.height(3.dp))
                            Text(
                                text = primaryMeaning,
                                style = TextStyle(
                                    color = ColorProvider(secondaryTextColor),
                                    fontSize = spec.bodyFontSizeSp.sp,
                                    fontWeight = glanceWeight,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = spec.bengaliMaxLines,
                            )
                        }

                        if (spec.showEnglish &&
                            dua.englishTranslation.isNotBlank() &&
                            primaryMeaning != dua.englishTranslation
                        ) {
                            Spacer(modifier = GlanceModifier.height(4.dp))
                            Text(
                                text = dua.englishTranslation,
                                style = TextStyle(
                                    color = ColorProvider(secondaryTextColor),
                                    fontSize = max(10.5f, spec.bodyFontSizeSp - 1f).sp,
                                    fontWeight = FontWeight.Normal,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = if (spec.tier == ResponsiveWidgetTier.EXPANDED) 3 else 2,
                            )
                        }

                        if (spec.showSourceReference) {
                            Spacer(modifier = GlanceModifier.height(4.dp))
                            Text(
                                text = dua.sourceReference,
                                style = TextStyle(
                                    color = ColorProvider(textColor.copy(alpha = 0.72f)),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    if (spec.showBottomActions) {
                        Spacer(modifier = GlanceModifier.defaultWeight())

                        // Bottom Action Bar
                        val params = actionParametersOf(WidgetActionParams.KEY_DUA_ID to dua.id)
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                            verticalAlignment = Alignment.Vertical.CenterVertically,
                        ) {
                            if (spec.showLikeDislikeControls) {
                                Box(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .height(32.dp)
                                        .clickable(actionRunCallback<LikeDuaWidgetAction>(params)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_widget_thumb_up),
                                        contentDescription = "পছন্দ",
                                        modifier = GlanceModifier.size(17.dp),
                                    )
                                }
                                Box(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .height(32.dp)
                                        .clickable(actionRunCallback<DislikeDuaWidgetAction>(params)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_widget_thumb_down),
                                        contentDescription = "অপছন্দ",
                                        modifier = GlanceModifier.size(17.dp),
                                    )
                                }
                            }
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(if (isCompact) 28.dp else 32.dp)
                                    .clickable(actionRunCallback<FavoriteDuaWidgetAction>(params)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    provider = ImageProvider(
                                        if (dua.isFavorite) R.drawable.ic_widget_heart_filled
                                        else R.drawable.ic_widget_heart_outline,
                                    ),
                                    contentDescription = "প্রিয়",
                                    modifier = GlanceModifier.size(if (isCompact) 15.dp else 17.dp),
                                )
                            }
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(if (isCompact) 28.dp else 32.dp)
                                    .clickable(actionStartActivity<MainActivity>()),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_more),
                                    contentDescription = "আরও দেখুন",
                                    modifier = GlanceModifier.size(if (isCompact) 15.dp else 17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Safely produces a downsampled background bitmap bounded strictly under RemoteViews bitmap limits.
     */
    private fun renderDownsampledBackgroundBitmap(context: Context, config: WidgetConfig): Bitmap {
        val targetW = 360
        val targetH = 240
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val alphaInt = (config.backgroundAlpha.coerceIn(0.35f, 1.0f) * 255).toInt()
        val rect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())
        val radiusPx = config.cornerRadiusDp * 1.4f

        when (config.backgroundType) {
            WidgetBackgroundType.SOLID -> {
                val base = config.solidColorHex.toInt()
                paint.color = (alphaInt shl 24) or (base and 0x00FFFFFF)
                canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
            }
            WidgetBackgroundType.GRADIENT -> {
                val start = (alphaInt shl 24) or (config.gradientStartHex.toInt() and 0x00FFFFFF)
                val end = (alphaInt shl 24) or (config.gradientEndHex.toInt() and 0x00FFFFFF)
                paint.shader = LinearGradient(
                    0f, 0f, targetW.toFloat(), targetH.toFloat(),
                    intArrayOf(start, end),
                    null,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
            }
            WidgetBackgroundType.SCENIC_TWILIGHT,
            WidgetBackgroundType.SCENIC_DAWN,
            WidgetBackgroundType.CUSTOM_IMAGE -> {
                val rawBmp = decodeBoundedSourceBitmap(context, config, targetW, targetH)
                if (rawBmp != null) {
                    val path = android.graphics.Path().apply {
                        addRoundRect(rect, radiusPx, radiusPx, android.graphics.Path.Direction.CW)
                    }
                    canvas.save()
                    canvas.clipPath(path)
                    paint.alpha = alphaInt
                    canvas.drawBitmap(rawBmp, null, rect, paint)
                    rawBmp.recycle()

                    val scrimPaint = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, targetH.toFloat(),
                            0x4A0D2235.toInt(),
                            0x80091724.toInt(),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawRect(rect, scrimPaint)
                    canvas.restore()
                } else {
                    paint.shader = LinearGradient(
                        0f, 0f, 0f, targetH.toFloat(),
                        intArrayOf(0xFF123B59.toInt(), 0xFF244B68.toInt(), 0xFF55536E.toInt()),
                        null,
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
                }
            }
        }
        return out
    }

    private fun decodeBoundedSourceBitmap(
        context: Context,
        config: WidgetConfig,
        reqW: Int,
        reqH: Int,
    ): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (config.backgroundType == WidgetBackgroundType.CUSTOM_IMAGE && !config.customImagePath.isNullOrBlank()) {
                val file = File(config.customImagePath)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
                    opts.inJustDecodeBounds = false
                    opts.inPreferredConfig = Bitmap.Config.RGB_565
                    return BitmapFactory.decodeFile(file.absolutePath, opts)
                }
                val uri = Uri.parse(config.customImagePath)
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
                opts.inJustDecodeBounds = false
                opts.inPreferredConfig = Bitmap.Config.RGB_565
                return context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }

            val resId = when (config.backgroundType) {
                WidgetBackgroundType.SCENIC_DAWN -> R.drawable.img_hero_mosque_dawn
                else -> R.drawable.img_widget_twilight
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)
            opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
            opts.inJustDecodeBounds = false
            opts.inPreferredConfig = Bitmap.Config.RGB_565
            BitmapFactory.decodeResource(context.resources, resId, opts)
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }
}
