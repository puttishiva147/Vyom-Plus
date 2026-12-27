package com.shiva.vyomplus.space

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.widget.RemoteViews
import com.shiva.vyomplus.R

/** The person's name and, if drawn, their own signature: strokes as points between 0 and 1. */
object Signature {
    /** Width of the signing area divided by its height. */
    const val SHAPE = 2.5f

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vyomplus_signature", Context.MODE_PRIVATE)
    fun name(ctx: Context): String = prefs(ctx).getString("name", "").orEmpty()

    fun strokes(ctx: Context): List<List<Pair<Float, Float>>> = prefs(ctx).getString("strokes", "").orEmpty()
        .split('|').mapNotNull { line ->
            line.split(' ').mapNotNull { point ->
                val x = point.substringBefore(',').toFloatOrNull()
                val y = point.substringAfter(',', "").toFloatOrNull()
                if (x != null && y != null) x to y else null
            }.takeIf { it.isNotEmpty() }
        }

    fun save(ctx: Context, name: String, strokes: List<List<Pair<Float, Float>>>) {
        prefs(ctx).edit().putString("name", name.trim().take(30))
            .putString("strokes", strokes.joinToString("|") { s -> s.joinToString(" ") { "${it.first},${it.second}" } }).apply()
        SignatureWidget.refresh(ctx)
    }

    /** The drawn signature, or the name in a handwriting font, on nothing. */
    fun picture(ctx: Context, width: Int, ink: Int): Bitmap {
        val height = (width / SHAPE).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        val drawn = strokes(ctx)
        if (drawn.isEmpty()) {
            paint.typeface = Typeface.create("cursive", Typeface.BOLD)
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = height * .6f
            val text = name(ctx).ifBlank { "My Space" }
            val wide = paint.measureText(text)
            if (wide > width * .94f) paint.textSize *= width * .94f / wide
            canvas.drawText(text, width / 2f, height / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = height * .035f
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            drawn.forEach { s ->
                val path = Path()
                path.moveTo(s[0].first * width, s[0].second * height)
                s.forEach { path.lineTo(it.first * width, it.second * height) }
                canvas.drawPath(path, paint)
            }
        }
        return bitmap
    }
}

/** The signature on the home screen; a tap opens the Space, which asks for the PIN. */
class SignatureWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_signature)
            views.setImageViewBitmap(R.id.signature, Signature.picture(context, 600, 0xFFFFFFFF.toInt()))
            views.setOnClickPendingIntent(
                R.id.signature,
                PendingIntent.getActivity(context, 0, Intent(context, SpaceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE),
            )
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        fun refresh(ctx: Context) {
            val manager = AppWidgetManager.getInstance(ctx)
            val ids = manager.getAppWidgetIds(ComponentName(ctx, SignatureWidget::class.java))
            if (ids.isNotEmpty()) SignatureWidget().onUpdate(ctx, manager, ids)
        }
    }
}
