package com.autounlock.aa.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The Leopard Technical UI (the same look as Appdate and LS Music): big heading, dim subtitle,
 * a slim top bar with LEOPARD / INDUSTRIES that fades in on scroll, uppercase section headers
 * and full-width dividers.
 */
abstract class TechnicalActivity : Activity() {

    private val dividers = mutableListOf<View>()

    protected val Int.dp get() = (this * resources.displayMetrics.density).toInt()

    /**
     * Sets up the page and returns the column that sections go into. Sub-pages pass [back] for a
     * back arrow beside the heading and in the top bar.
     */
    protected fun buildPage(heading: String, subtitle: String, back: Boolean = false): LinearLayout {
        actionBar?.hide() // the page has its own heading
        // clipToPadding off so full-width dividers can draw into the side padding.
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipToPadding = false }
        val scroll = ScrollView(this).apply { addView(column); isVerticalScrollBarEnabled = false }
        val title: View = if (back) {
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(backButton(), LinearLayout.LayoutParams(40.dp, 40.dp).apply { marginStart = (-8).dp; marginEnd = 4.dp })
                addView(text(heading, 30f, bold = true))
            }
        } else {
            text(heading, 30f, bold = true)
        }

        // Slim top bar that fades in once the big heading scrolls up under it.
        // It isn't clickable, so taps pass straight through to the page while it's invisible.
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(themeColor(android.R.attr.colorBackground))
            elevation = 4.dp.toFloat()
            alpha = 0f
            if (back) addView(backButton(), LinearLayout.LayoutParams(40.dp, 40.dp).apply { marginStart = (-8).dp; marginEnd = 4.dp })
            addView(
                text(heading, 20f, bold = true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(LinearLayout(this@TechnicalActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                for (word in listOf("LEOPARD", "INDUSTRIES")) {
                    addView(text(word, 10f, bold = true, dim = true).apply {
                        gravity = Gravity.END
                        letterSpacing = 0.12f
                        includeFontPadding = false
                    })
                }
            })
        }
        fun updateTopBar() {
            val start = (title.bottom - topBar.height).coerceAtLeast(0)
            val progress = (scroll.scrollY - start).toFloat() / title.height.coerceAtLeast(1)
            topBar.alpha = progress.coerceIn(0f, 1f)
            topBar.visibility = if (topBar.alpha > 0f) View.VISIBLE else View.INVISIBLE
        }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> updateTopBar() }

        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            column.setPadding(20.dp + bars.left, 16.dp + bars.top, 20.dp + bars.right, 24.dp + bars.bottom)
            topBar.setPadding(20.dp + bars.left, bars.top, 20.dp + bars.right, 0)
            topBar.layoutParams = topBar.layoutParams.apply { height = bars.top + 56.dp }
            topBar.post { updateTopBar() }
            // Dividers reach past the column's padding to span the full width.
            for (d in dividers) (d.layoutParams as LinearLayout.LayoutParams).apply {
                leftMargin = -column.paddingLeft
                rightMargin = -column.paddingRight
                d.layoutParams = this
            }
            insets
        }

        column.addView(title)
        column.addView(text(subtitle, 15f, dim = true), gap(4))

        setContentView(FrameLayout(this).apply {
            addView(scroll)
            addView(topBar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 56.dp, Gravity.TOP))
        })
        return column
    }

    /** The theme's own back arrow, tinted like the heading. */
    private fun backButton() = ImageButton(this).apply {
        val tv = TypedValue()
        if (theme.resolveAttribute(android.R.attr.homeAsUpIndicator, tv, true) && tv.resourceId != 0) {
            setImageResource(tv.resourceId)
        }
        imageTintList = ColorStateList.valueOf(themeColor(android.R.attr.textColorPrimary))
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
        setBackgroundResource(tv.resourceId)
        contentDescription = "Back"
        setOnClickListener { finish() }
    }

    protected fun text(s: String, size: Float, bold: Boolean = false, dim: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        if (dim) alpha = 0.7f
    }

    protected fun themeColor(attr: Int): Int {
        val tv = TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return if (tv.resourceId != 0) getColor(tv.resourceId) else tv.data
    }

    /** The standard tap ripple for a tappable row. */
    protected fun View.ripple() {
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        setBackgroundResource(tv.resourceId)
    }

    /** A 1dp line; its side margins are set in the insets listener so it spans the full width. */
    protected fun divider(topDp: Int = 0) = View(this).apply {
        setBackgroundColor(0x33888888)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.dp).apply { topMargin = topDp.dp }
        dividers += this
    }

    protected fun header(s: String) = text(s.uppercase(), 13f, bold = true, dim = true).apply { letterSpacing = 0.08f }

    protected fun gap(topDp: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = topDp.dp }

    /** A tappable row that opens another page: its name on the left, [value] dim on the right. */
    protected fun navRow(label: String, value: TextView, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 12.dp, 0, 12.dp)
        addView(text(label, 16f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(value)
        ripple()
        setOnClickListener { onClick() }
    }

    /** A monospace log that never wraps and scrolls sideways (same as Appdate). Returns the box and its text. */
    protected fun logBox(): Pair<View, TextView> {
        val tv = text("", 13f).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setLineSpacing(4.dp.toFloat(), 1f)
        }
        val box = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tv)
        }
        return box to tv
    }

    // ---- Status row: a coloured dot, a label, and a short detail (same as Appdate) ----

    protected enum class Dot(val color: Int) {
        GOOD(0xFF2EB85C.toInt()),
        BAD(0xFFE5484D.toInt()),
        WARN(0xFFF5A524.toInt()),
        UNKNOWN(0xFF8E8E93.toInt()),
    }

    protected inner class StatusRow(label: String) {
        private val dot = View(this@TechnicalActivity).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Dot.UNKNOWN.color) }
        }
        private val detail = text("Checking…", 14f, dim = true)

        val view = LinearLayout(this@TechnicalActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 6.dp, 0, 6.dp)
            addView(dot, LinearLayout.LayoutParams(12.dp, 12.dp).apply { marginEnd = 14.dp })
            addView(LinearLayout(this@TechnicalActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(label, 16f))
                addView(detail)
            })
            ripple()
        }

        fun set(state: Dot, text: String) {
            (dot.background as GradientDrawable).setColor(state.color)
            detail.text = text
        }
    }
}
