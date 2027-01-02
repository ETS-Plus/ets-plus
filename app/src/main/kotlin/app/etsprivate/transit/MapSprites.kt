package app.etsprivate.transit

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.etsprivate.transport.Milestone
import org.maplibre.android.MapLibre

fun headingBeam(): Bitmap {
    val size = 192
    val centre = size / 2f
    val reach = size / 2f - 4f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val blue = android.graphics.Color.parseColor("#1A73E8")
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            centre, centre, reach,
            intArrayOf(
                android.graphics.Color.argb(150, android.graphics.Color.red(blue), android.graphics.Color.green(blue), android.graphics.Color.blue(blue)),
                android.graphics.Color.argb(0, android.graphics.Color.red(blue), android.graphics.Color.green(blue), android.graphics.Color.blue(blue)),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
    }

    canvas.drawArc(RectF(centre - reach, centre - reach, centre + reach, centre + reach), -90f - 35f, 70f, true, paint)
    return bitmap
}

enum class RiddenVehicle(val image: String) { BUS("vehicle-bus"), METRO("vehicle-metro"), TRAIN("vehicle-train") }

fun Milestone.riddenVehicle(): RiddenVehicle {
    val type = (vehicleType ?: mode).orEmpty().uppercase()
    return when {
        listOf("METRO", "MÉTRO", "SUBWAY").any { it in type } -> RiddenVehicle.METRO
        listOf("REM", "TRAIN", "RAIL", "TRAM").any { it in type } -> RiddenVehicle.TRAIN
        else -> RiddenVehicle.BUS
    }
}

fun vehicleSprite(kind: RiddenVehicle): Bitmap {
    val size = 224
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    data class Look(val width: Float, val length: Float, val side: Int, val body: Int, val roof: Int, val stripe: Int?, val cars: Int)
    val look = when (kind) {
        RiddenVehicle.BUS -> Look(54f, 124f, 0xFF1557B0.toInt(), 0xFF1A73E8.toInt(), 0xFF5E9BEF.toInt(), null, 1)

        RiddenVehicle.METRO -> Look(46f, 204f, 0xFF0B4FA8.toInt(), 0xFFE9EEF5.toInt(), 0xFFFFFFFF.toInt(), 0xFF1A73E8.toInt(), 3)
        RiddenVehicle.TRAIN -> Look(50f, 176f, 0xFF6B7280.toInt(), 0xFFD7DCE2.toInt(), 0xFFF3F4F6.toInt(), 0xFF2E9C6A.toInt(), 2)
    }
    val left = c - look.width / 2
    val right = c + look.width / 2
    val top = c - look.length / 2
    val bottom = c + look.length / 2
    val radius = look.width * 0.28f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val gap = 7f
    val carLength = (look.length - gap * (look.cars - 1)) / look.cars

    paint.color = 0xFF2B3442.toInt()
    if (look.cars > 1) canvas.drawRect(c - look.width * 0.3f, top + carLength / 2, c + look.width * 0.3f, bottom - carLength / 2, paint)

    repeat(look.cars) { car ->
        val carTop = top + car * (carLength + gap)
        val carBottom = carTop + carLength

        val front = if (car == 0) 22f else 7f

        paint.color = android.graphics.Color.argb(90, 0, 0, 0)
        paint.maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL)
        canvas.drawRoundRect(left + 3f, carTop + 7f, right + 3f, carBottom + 7f, radius, radius, paint)
        paint.maskFilter = null

        paint.color = 0xFF000000.toInt()

        paint.shader = LinearGradient(
            left, 0f, right, 0f,
            intArrayOf(look.side, look.body, look.body, look.side),
            floatArrayOf(0f, 0.3f, 0.7f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(left, carTop, right, carBottom, radius, radius, paint)
        paint.shader = null

        paint.color = android.graphics.Color.argb(170, 20, 28, 40)
        canvas.drawRect(left + 2f, carTop + front + 4f, left + 6f, carBottom - 12f, paint)
        canvas.drawRect(right - 6f, carTop + front + 4f, right - 2f, carBottom - 12f, paint)

        paint.color = look.roof
        val inset = look.width * 0.16f
        canvas.drawRoundRect(left + inset, carTop + front, right - inset, carBottom - 7f, radius * 0.6f, radius * 0.6f, paint)
        look.stripe?.let { stripe ->
            paint.color = stripe
            canvas.drawRect(c - 3f, carTop + front + 2f, c + 3f, carBottom - 9f, paint)
        }
    }

    if (kind == RiddenVehicle.BUS) {
        paint.color = android.graphics.Color.argb(110, 255, 255, 255)
        canvas.drawRoundRect(c - 12f, c - 18f, c + 12f, c + 4f, 4f, 4f, paint)
        canvas.drawRoundRect(c - 10f, c + 22f, c + 10f, c + 38f, 4f, 4f, paint)
    }
    paint.color = 0xFF000000.toInt()

    paint.shader = LinearGradient(
        0f, top, 0f, top + 24f,
        intArrayOf(0xFF3B4C63.toInt(), 0xFF111827.toInt()),
        null,
        Shader.TileMode.CLAMP,
    )
    canvas.drawRoundRect(left + 4f, top + 3f, right - 4f, top + 22f, radius * 0.7f, radius * 0.7f, paint)
    paint.shader = null

    paint.color = 0xFFFFF4C2.toInt()
    canvas.drawCircle(left + 9f, top + 3f, 2.5f, paint)
    canvas.drawCircle(right - 9f, top + 3f, 2.5f, paint)
    return bitmap
}
