package com.sudantha1.nexus.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class MenuOptionId {
    // Page 1
    DAY_MODE,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    INCOGNITO_MODE,
    SHARE,
    ADD_BOOKMARK,
    DESKTOP_SITE,
    TOOLS,
    SETTINGS,

    // Page 2
    FIND_IN_PAGE,
    SAVE,
    SAVED_PAGES,
    TRANSLATE,
    VIEW_SOURCE,
    FULL_SCREEN,
    SHOW_IMAGES,
    RESOURCE_SNIFFER,
    USER_AGENT,
    NETWORK_LOG,

    // Page 3
    SCAN_QR,
    ADD_TO_HOME,
    READ_ALOUD,
    AI,
    ORIENTATION,
    AD_BLOCKING,
    MARK_AS_AD,
    TEXT_SIZE,
    CLEAR_DATA,
    CUSTOMIZE_MENU,

    // Page 4
    SCRIPTS,

    // Footer controls
    POWER,
    COLLAPSE
}

object MenuIcons {

    fun createDrawable(id: MenuOptionId, color: Int): Drawable {
        return StrokeIconDrawable(color) { canvas, stroke, fill ->
            when (id) {
                MenuOptionId.DAY_MODE -> drawSun(canvas, stroke)
                MenuOptionId.BOOKMARKS -> drawStar(canvas, stroke, 12f, 12f, 8.2f, 3.6f)
                MenuOptionId.HISTORY -> drawClock(canvas, stroke)
                MenuOptionId.DOWNLOADS -> drawDownload(canvas, stroke)
                MenuOptionId.INCOGNITO_MODE -> drawGhost(canvas, stroke, fill)
                MenuOptionId.SHARE -> drawShare(canvas, stroke)
                MenuOptionId.ADD_BOOKMARK -> drawStarPlus(canvas, stroke)
                MenuOptionId.DESKTOP_SITE -> drawDesktop(canvas, stroke)
                MenuOptionId.TOOLS -> drawTools(canvas, stroke)
                MenuOptionId.SETTINGS -> drawHexSettings(canvas, stroke)

                MenuOptionId.FIND_IN_PAGE -> drawFindInPage(canvas, stroke)
                MenuOptionId.SAVE -> drawSave(canvas, stroke)
                MenuOptionId.SAVED_PAGES -> drawLayers(canvas, stroke)
                MenuOptionId.TRANSLATE -> drawTranslate(canvas, stroke)
                MenuOptionId.VIEW_SOURCE -> drawViewSource(canvas, stroke)
                MenuOptionId.FULL_SCREEN -> drawFullScreen(canvas, stroke)
                MenuOptionId.SHOW_IMAGES -> drawShowImages(canvas, stroke)
                MenuOptionId.RESOURCE_SNIFFER -> drawResourceSniffer(canvas, stroke, fill)
                MenuOptionId.USER_AGENT -> drawUserAgent(canvas, stroke)
                MenuOptionId.NETWORK_LOG -> drawNetworkLog(canvas, stroke)

                MenuOptionId.SCAN_QR -> drawScanQr(canvas, stroke)
                MenuOptionId.ADD_TO_HOME -> drawAddToHome(canvas, stroke)
                MenuOptionId.READ_ALOUD -> drawReadAloud(canvas, stroke)
                MenuOptionId.AI -> drawAi(canvas, stroke, fill)
                MenuOptionId.ORIENTATION -> drawOrientation(canvas, stroke)
                MenuOptionId.AD_BLOCKING -> drawAdBlocking(canvas, stroke)
                MenuOptionId.MARK_AS_AD -> drawMarkAsAd(canvas, stroke)
                MenuOptionId.TEXT_SIZE -> drawTextSize(canvas, stroke)
                MenuOptionId.CLEAR_DATA -> drawClearData(canvas, stroke)
                MenuOptionId.CUSTOMIZE_MENU -> drawCustomizeMenu(canvas, stroke)

                MenuOptionId.SCRIPTS -> drawScripts(canvas, stroke)
                MenuOptionId.POWER -> drawPower(canvas, stroke)
                MenuOptionId.COLLAPSE -> drawCollapse(canvas, stroke)
            }
        }
    }

    private class StrokeIconDrawable(
        color: Int,
        private val drawer: (Canvas, Paint, Paint) -> Unit
    ) : Drawable() {

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val scale = minOf(w, h) / 24f
            canvas.save()
            canvas.translate(
                bounds.left + (w - 24f * scale) / 2f,
                bounds.top + (h - 24f * scale) / 2f
            )
            canvas.scale(scale, scale)
            drawer(canvas, strokePaint, fillPaint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            strokePaint.alpha = alpha
            fillPaint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            strokePaint.colorFilter = colorFilter
            fillPaint.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun drawSun(c: Canvas, p: Paint) {
        c.drawCircle(12f, 12f, 4.2f, p)
        for (i in 0 until 8) {
            val rad = i * PI / 4.0
            val sx = (12.0 + 7.2 * cos(rad)).toFloat()
            val sy = (12.0 + 7.2 * sin(rad)).toFloat()
            val ex = (12.0 + 9.2 * cos(rad)).toFloat()
            val ey = (12.0 + 9.2 * sin(rad)).toFloat()
            c.drawLine(sx, sy, ex, ey, p)
        }
    }

    private fun drawStar(c: Canvas, p: Paint, cx: Float, cy: Float, outerR: Float, innerR: Float) {
        val path = Path()
        for (i in 0 until 10) {
            val angle = -PI / 2.0 + i * PI / 5.0
            val r = if (i % 2 == 0) outerR else innerR
            val x = (cx + r * cos(angle)).toFloat()
            val y = (cy + r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        c.drawPath(path, p)
    }

    private fun drawStarPlus(c: Canvas, p: Paint) {
        drawStar(c, p, 11f, 11.2f, 7.2f, 3.2f)
        c.drawLine(17.5f, 15.2f, 17.5f, 20.6f, p)
        c.drawLine(14.8f, 17.9f, 20.2f, 17.9f, p)
    }

    private fun drawClock(c: Canvas, p: Paint) {
        c.drawCircle(12f, 12f, 8.2f, p)
        c.drawLine(12f, 7.6f, 12f, 12.2f, p)
        c.drawLine(12f, 12.2f, 15.2f, 14.3f, p)
    }

    private fun drawDownload(c: Canvas, p: Paint) {
        val path = Path().apply {
            moveTo(9.2f, 4.5f)
            lineTo(14.8f, 4.5f)
            lineTo(14.8f, 11.2f)
            lineTo(18.5f, 11.2f)
            lineTo(12f, 18.8f)
            lineTo(5.5f, 11.2f)
            lineTo(9.2f, 11.2f)
            close()
        }
        c.drawPath(path, p)
    }

    private fun drawGhost(c: Canvas, p: Paint, fill: Paint) {
        val path = Path().apply {
            moveTo(5.5f, 19.2f)
            lineTo(5.5f, 11.5f)
            arcTo(RectF(5.5f, 5f, 18.5f, 18f), 180f, 180f, false)
            lineTo(18.5f, 19.2f)
            lineTo(16.2f, 17.5f)
            lineTo(14f, 19.2f)
            lineTo(12f, 17.5f)
            lineTo(10f, 19.2f)
            lineTo(7.8f, 17.5f)
            close()
        }
        c.drawPath(path, p)
        c.drawCircle(9.8f, 11.2f, 1.0f, fill)
        c.drawCircle(14.2f, 11.2f, 1.0f, fill)
    }

    private fun drawShare(c: Canvas, p: Paint) {
        c.drawCircle(17.5f, 6.2f, 2.2f, p)
        c.drawCircle(6.5f, 12f, 2.2f, p)
        c.drawCircle(17.5f, 17.8f, 2.2f, p)
        c.drawLine(8.5f, 11f, 15.5f, 7.2f, p)
        c.drawLine(8.5f, 13f, 15.5f, 16.8f, p)
    }

    private fun drawDesktop(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(3.5f, 4.8f, 20.5f, 16.2f), 2.2f, 2.2f, p)
        c.drawLine(12f, 16.2f, 12f, 19.4f, p)
        c.drawLine(8.2f, 19.4f, 15.8f, 19.4f, p)
    }

    private fun drawTools(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4f, 7.8f, 20f, 19f), 2.4f, 2.4f, p)
        val handle = Path().apply {
            moveTo(9f, 7.8f)
            lineTo(9f, 6.2f)
            arcTo(RectF(9f, 4.8f, 15f, 7.6f), 180f, 180f, false)
            lineTo(15f, 7.8f)
        }
        c.drawPath(handle, p)
    }

    private fun drawHexSettings(c: Canvas, p: Paint) {
        val path = Path()
        for (i in 0 until 6) {
            val angle = -PI / 2.0 + i * PI / 3.0
            val x = (12.0 + 8.3 * cos(angle)).toFloat()
            val y = (12.0 + 8.3 * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        c.drawPath(path, p)
        c.drawCircle(12f, 12f, 3.1f, p)
    }

    private fun drawFindInPage(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4.5f, 4.5f, 19.5f, 19.5f), 2.6f, 2.6f, p)
        c.drawCircle(11.3f, 11.3f, 3.2f, p)
        c.drawLine(13.7f, 13.7f, 16.6f, 16.6f, p)
    }

    private fun drawSave(c: Canvas, p: Paint) {
        val outer = Path().apply {
            moveTo(5.5f, 4.5f)
            lineTo(16.2f, 4.5f)
            lineTo(19.5f, 7.8f)
            lineTo(19.5f, 18.5f)
            arcTo(RectF(17.5f, 16.5f, 19.5f, 19.5f), 0f, 90f, false)
            lineTo(6.5f, 19.5f)
            arcTo(RectF(4.5f, 17.5f, 6.5f, 19.5f), 90f, 90f, false)
            lineTo(4.5f, 5.5f)
            arcTo(RectF(4.5f, 4.5f, 6.5f, 6.5f), 180f, 90f, false)
            close()
        }
        c.drawPath(outer, p)
        c.drawRect(8f, 4.5f, 15f, 9.2f, p)
        c.drawRect(8f, 13.5f, 16f, 19.5f, p)
    }

    private fun drawLayers(c: Canvas, p: Paint) {
        val top = Path().apply {
            moveTo(12f, 4.8f)
            lineTo(19.5f, 8.8f)
            lineTo(12f, 12.8f)
            lineTo(4.5f, 8.8f)
            close()
        }
        c.drawPath(top, p)
        val mid = Path().apply {
            moveTo(4.5f, 12.4f)
            lineTo(12f, 16.2f)
            lineTo(19.5f, 12.4f)
        }
        c.drawPath(mid, p)
        val bot = Path().apply {
            moveTo(4.5f, 15.8f)
            lineTo(12f, 19.5f)
            lineTo(19.5f, 15.8f)
        }
        c.drawPath(bot, p)
    }

    private fun drawTranslate(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4.5f, 4.5f, 19.5f, 19.5f), 2.6f, 2.6f, p)
        c.drawLine(9f, 16f, 12f, 8f, p)
        c.drawLine(15f, 16f, 12f, 8f, p)
        c.drawLine(10.1f, 13.4f, 13.9f, 13.4f, p)
    }

    private fun drawViewSource(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4.5f, 4.5f, 19.5f, 19.5f), 2.6f, 2.6f, p)
        val left = Path().apply {
            moveTo(10.2f, 9.5f)
            lineTo(7.8f, 12f)
            lineTo(10.2f, 14.5f)
        }
        val right = Path().apply {
            moveTo(13.8f, 9.5f)
            lineTo(16.2f, 12f)
            lineTo(13.8f, 14.5f)
        }
        c.drawPath(left, p)
        c.drawPath(right, p)
    }

    private fun drawFullScreen(c: Canvas, p: Paint) {
        c.drawPath(Path().apply { moveTo(4.8f, 9f); lineTo(4.8f, 4.8f); lineTo(9f, 4.8f) }, p)
        c.drawPath(Path().apply { moveTo(15f, 4.8f); lineTo(19.2f, 4.8f); lineTo(19.2f, 9f) }, p)
        c.drawPath(Path().apply { moveTo(4.8f, 15f); lineTo(4.8f, 19.2f); lineTo(9f, 19.2f) }, p)
        c.drawPath(Path().apply { moveTo(15f, 19.2f); lineTo(19.2f, 19.2f); lineTo(19.2f, 15f) }, p)
    }

    private fun drawShowImages(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4.5f, 4.8f, 19.5f, 19.2f), 2.6f, 2.6f, p)
        val mtn = Path().apply {
            moveTo(6.8f, 16.4f)
            lineTo(10.8f, 11.4f)
            lineTo(13.8f, 14.4f)
            lineTo(15.6f, 12.6f)
            lineTo(17.6f, 16.4f)
        }
        c.drawPath(mtn, p)
    }

    private fun drawResourceSniffer(c: Canvas, p: Paint, fill: Paint) {
        c.drawRoundRect(RectF(4.5f, 4.5f, 19.5f, 19.5f), 2.8f, 2.8f, p)
        c.drawCircle(10.2f, 15.2f, 1.8f, p)
        c.drawLine(12f, 15.2f, 12f, 8.6f, p)
        c.drawLine(12f, 8.6f, 15.8f, 9.8f, p)
        c.drawCircle(10.2f, 15.2f, 0.4f, fill)
    }

    private fun drawUserAgent(c: Canvas, p: Paint) {
        val monitor = Path().apply {
            moveTo(13.5f, 16f)
            lineTo(5.2f, 16f)
            arcTo(RectF(3.6f, 14.4f, 5.6f, 16f), 90f, 90f, false)
            lineTo(3.6f, 6.8f)
            arcTo(RectF(3.6f, 5.2f, 5.6f, 7.2f), 180f, 90f, false)
            lineTo(17.2f, 5.2f)
            arcTo(RectF(16.2f, 5.2f, 18.2f, 7.2f), 270f, 90f, false)
            lineTo(18.2f, 9.6f)
        }
        c.drawPath(monitor, p)
        c.drawLine(7.5f, 19f, 12.5f, 19f, p)
        c.drawRoundRect(RectF(14.8f, 10.6f, 20.4f, 19.2f), 1.4f, 1.4f, p)
    }

    private fun drawNetworkLog(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4.2f, 4.8f, 19.8f, 19.2f), 2.6f, 2.6f, p)
        val wave = Path().apply {
            moveTo(6.8f, 12.5f)
            lineTo(9.4f, 12.5f)
            lineTo(11f, 8.6f)
            lineTo(13.2f, 15.4f)
            lineTo(14.8f, 12.5f)
            lineTo(17.2f, 12.5f)
        }
        c.drawPath(wave, p)
    }

    private fun drawScanQr(c: Canvas, p: Paint) {
        c.drawPath(Path().apply { moveTo(8.5f, 5.2f); lineTo(5.2f, 5.2f); lineTo(5.2f, 18.8f); lineTo(8.5f, 18.8f) }, p)
        c.drawPath(Path().apply { moveTo(15.5f, 5.2f); lineTo(18.8f, 5.2f); lineTo(18.8f, 18.8f); lineTo(15.5f, 18.8f) }, p)
        c.drawLine(8f, 12f, 16f, 12f, p)
    }

    private fun drawAddToHome(c: Canvas, p: Paint) {
        val box = Path().apply {
            moveTo(12.2f, 18.8f)
            lineTo(6.5f, 18.8f)
            arcTo(RectF(4.8f, 16.8f, 6.8f, 18.8f), 90f, 90f, false)
            lineTo(4.8f, 6.8f)
            arcTo(RectF(4.8f, 4.8f, 6.8f, 6.8f), 180f, 90f, false)
            lineTo(16.8f, 4.8f)
            arcTo(RectF(16.8f, 4.8f, 18.8f, 6.8f), 270f, 90f, false)
            lineTo(18.8f, 12.2f)
        }
        c.drawPath(box, p)
        c.drawLine(17.2f, 14.5f, 17.2f, 20f, p)
        c.drawLine(14.5f, 17.2f, 20f, 17.2f, p)
    }

    private fun drawReadAloud(c: Canvas, p: Paint) {
        c.drawCircle(12f, 12f, 8.2f, p)
        c.drawLine(8.8f, 10.2f, 8.8f, 13.8f, p)
        c.drawLine(12f, 8.2f, 12f, 15.8f, p)
        c.drawLine(15.2f, 10.2f, 15.2f, 13.8f, p)
    }

    private fun drawAi(c: Canvas, p: Paint, fill: Paint) {
        val bubble = Path().apply {
            moveTo(6.5f, 5.2f)
            lineTo(17.5f, 5.2f)
            arcTo(RectF(17.5f, 5.2f, 19.5f, 7.2f), 270f, 90f, false)
            lineTo(19.5f, 14.8f)
            arcTo(RectF(17.5f, 14.8f, 19.5f, 16.8f), 0f, 90f, false)
            lineTo(10.5f, 16.8f)
            lineTo(6.5f, 19.6f)
            lineTo(6.5f, 16.8f)
            arcTo(RectF(4.5f, 14.8f, 6.5f, 16.8f), 90f, 90f, false)
            lineTo(4.5f, 7.2f)
            arcTo(RectF(4.5f, 5.2f, 6.5f, 7.2f), 180f, 90f, false)
            close()
        }
        c.drawPath(bubble, p)
        c.drawCircle(10f, 11f, 1.0f, fill)
        c.drawCircle(14f, 11f, 1.0f, fill)
    }

    private fun drawOrientation(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4.8f, 4.5f, 13.2f, 16.5f), 1.8f, 1.8f, p)
        val land = Path().apply {
            moveTo(13.2f, 10.8f)
            lineTo(18.2f, 10.8f)
            arcTo(RectF(17.6f, 10.8f, 19.6f, 12.8f), 270f, 90f, false)
            lineTo(19.6f, 17.4f)
            arcTo(RectF(17.6f, 17.4f, 19.6f, 19.4f), 0f, 90f, false)
            lineTo(9.8f, 19.4f)
            arcTo(RectF(7.8f, 17.4f, 9.8f, 19.4f), 90f, 90f, false)
            lineTo(7.8f, 16.5f)
        }
        c.drawPath(land, p)
    }

    private fun drawAdBlocking(c: Canvas, p: Paint) {
        c.drawCircle(12f, 12f, 8.2f, p)
        c.drawLine(6.5f, 6.5f, 17.5f, 17.5f, p)
    }

    private fun drawMarkAsAd(c: Canvas, p: Paint) {
        val pen = Path().apply {
            moveTo(15.6f, 5.4f)
            lineTo(18.4f, 8.2f)
            lineTo(10.6f, 16f)
            lineTo(7f, 16.8f)
            lineTo(7.8f, 13.2f)
            close()
        }
        c.drawPath(pen, p)
        c.drawLine(5.5f, 19.4f, 18.5f, 19.4f, p)
    }

    private fun drawTextSize(c: Canvas, p: Paint) {
        // Capital A
        c.drawLine(4.8f, 17.5f, 8.8f, 6.8f, p)
        c.drawLine(12.8f, 17.5f, 8.8f, 6.8f, p)
        c.drawLine(6.2f, 14f, 11.4f, 14f, p)
        // Lowercase a
        c.drawCircle(16.8f, 14.8f, 2.5f, p)
        c.drawLine(19.3f, 12.3f, 19.3f, 17.5f, p)
    }

    private fun drawClearData(c: Canvas, p: Paint) {
        c.drawLine(5.2f, 7.2f, 18.8f, 7.2f, p)
        c.drawLine(9.5f, 4.8f, 14.5f, 4.8f, p)
        c.drawRoundRect(RectF(6.8f, 7.2f, 17.2f, 19.4f), 1.8f, 1.8f, p)
        c.drawLine(10.2f, 10.6f, 10.2f, 16.2f, p)
        c.drawLine(13.8f, 10.6f, 13.8f, 16.2f, p)
    }

    private fun drawCustomizeMenu(c: Canvas, p: Paint) {
        c.drawRoundRect(RectF(4.8f, 4.8f, 10.8f, 10.8f), 1.6f, 1.6f, p)
        c.drawRoundRect(RectF(13.2f, 4.8f, 19.2f, 10.8f), 1.6f, 1.6f, p)
        c.drawRoundRect(RectF(4.8f, 13.2f, 10.8f, 19.2f), 1.6f, 1.6f, p)
        c.drawRoundRect(RectF(13.2f, 13.2f, 19.2f, 19.2f), 1.6f, 1.6f, p)
    }

    private fun drawScripts(c: Canvas, p: Paint) {
        c.drawPath(Path().apply { moveTo(8.5f, 8.2f); lineTo(4.8f, 12f); lineTo(8.5f, 15.8f) }, p)
        c.drawPath(Path().apply { moveTo(15.5f, 8.2f); lineTo(19.2f, 12f); lineTo(15.5f, 15.8f) }, p)
        c.drawLine(13.4f, 6.8f, 10.6f, 17.2f, p)
    }

    private fun drawPower(c: Canvas, p: Paint) {
        c.drawArc(RectF(5.5f, 6.2f, 18.5f, 19.2f), -50f, 280f, false, p)
        c.drawLine(12f, 4.4f, 12f, 11.2f, p)
    }

    private fun drawCollapse(c: Canvas, p: Paint) {
        val chevron = Path().apply {
            moveTo(6.5f, 9.2f)
            lineTo(12f, 14.8f)
            lineTo(17.5f, 9.2f)
        }
        c.drawPath(chevron, p)
    }
}
