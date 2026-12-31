package com.dashpilotauto.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MicroHudPillView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val statusDot = TextView(context)
    private val primaryMetric = TextView(context)
    private val secondaryMetric = TextView(context)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = dp(14)
        val padV = dp(7)
        setPadding(padH, padV, padH, padV)
        applyStyle(bgColor = Color.parseColor("#E60A0F1C"), borderColor = Color.parseColor("#00E5A3"))

        statusDot.apply {
            text = "●"
            setTextColor(Color.parseColor("#00E5A3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, 0, dp(6), 0)
        }

        primaryMetric.apply {
            text = "$0.00/h"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, dp(8), 0)
        }

        secondaryMetric.apply {
            text = "LISTO"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }

        addView(statusDot)
        addView(primaryMetric)
        addView(secondaryMetric)
    }

    fun updateHud(netPerHourText: String, statusText: String, isActive: Boolean = true) {
        if (primaryMetric.text.toString() != netPerHourText) primaryMetric.text = netPerHourText
        if (secondaryMetric.text.toString() != statusText) secondaryMetric.text = statusText
        val color = if (isActive) Color.parseColor("#00E5A3") else Color.parseColor("#F59E0B")
        if (statusDot.currentTextColor != color) statusDot.setTextColor(color)
    }

    fun applyStyle(bgColor: Int, borderColor: Int, textColor: Int = Color.WHITE) {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(bgColor)
            setStroke(dp(1), borderColor)
        }
        primaryMetric.setTextColor(textColor)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
