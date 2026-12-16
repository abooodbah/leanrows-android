package io.github.abooodbah.leanrows

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The toolbar: the title, then its buttons. When the row is too narrow for
 * every button and the title, as on a phone 320 dp wide or with Chinese
 * labels, buttons give way in [giveWay] order until the title has room for
 * the whole app name, or for [TITLE_MINIMUM_DP] of a file name, which it
 * shortens in the middle as before. The More menu offers the buttons that
 * gave way. On a wider screen every button shows, as before.
 */
class ToolbarLayout(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private lateinit var title: TextView
    private val wanted = HashMap<View, Boolean>()

    /** The buttons that may give way, first to go first. */
    var giveWay: List<View> = emptyList()
        set(value) {
            field = value
            requestLayout()
        }

    /** The buttons that the screen wants but that gave way, in toolbar order. */
    val gaveWay: List<View>
        get() = (1 until childCount).map(::getChildAt).filter { wanted[it] == true && it.visibility == View.GONE }

    override fun onFinishInflate() {
        super.onFinishInflate()
        title = getChildAt(0) as TextView
        for (index in 1 until childCount) getChildAt(index).let { wanted[it] = it.visibility != View.GONE }
    }

    /**
     * Shows [text] as the title, and lets the buttons give way again for it:
     * the app's name needs all of its width, a file name less. The title's
     * width is fixed by its weight, so a new title does not lay out the row
     * again by itself. A text watcher would do it, but it makes the title's
     * text editable, and an editable single line is not shortened in the
     * middle: the name is cut at the side instead.
     */
    fun showTitle(text: CharSequence) {
        title.text = text
        requestLayout()
    }

    /** Shows [button] when the screen has a use for it; it may still give way. */
    fun want(button: View, shown: Boolean) {
        if (wanted[button] == shown) return
        wanted[button] = shown
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val atMost = MeasureSpec.makeMeasureSpec(max(room, 0), MeasureSpec.AT_MOST)
        val widths = HashMap<View, Int>()
        var used = 0
        for (index in 1 until childCount) {
            val child = getChildAt(index)
            if (wanted[child] != true) continue
            val params = child.layoutParams as LayoutParams
            child.measure(
                getChildMeasureSpec(atMost, 0, params.width),
                getChildMeasureSpec(heightMeasureSpec, paddingTop + paddingBottom, params.height),
            )
            val width = child.measuredWidth + params.leftMargin + params.rightMargin
            widths[child] = width
            used += width
        }
        val text = title.text.toString()
        val textWidth = ceil(title.paint.measureText(text)).toInt() + title.compoundPaddingLeft + title.compoundPaddingRight
        val minimum = (TITLE_MINIMUM_DP * resources.displayMetrics.density).roundToInt()
        val need = if (text == resources.getString(R.string.app_name)) textWidth else minOf(textWidth, minimum)
        val gone = HashSet<View>()
        for (button in giveWay) {
            if (used + need <= room) break
            val width = widths[button] ?: continue
            gone += button
            used -= width
        }
        for (index in 1 until childCount) {
            val child = getChildAt(index)
            val visibility = if (wanted[child] == true && child !in gone) View.VISIBLE else View.GONE
            if (child.visibility != visibility) child.visibility = visibility
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private companion object {
        const val TITLE_MINIMUM_DP = 64
    }
}

/**
 * The find bar: the query, Match case, Previous, Next and Close in one row.
 * When that leaves the query less room than its hint needs, as on a phone
 * 320 dp wide in Japanese, Match case moves to a second row under the
 * query. On a wider screen the bar is one row, as before. Its children are,
 * in order: the query, Match case, then the buttons.
 */
class FindBarLayout(context: Context, attrs: AttributeSet?) : ViewGroup(context, attrs) {
    /** Whether Match case has a row of its own. */
    var twoRows = false
        private set

    /**
     * The bar does not scroll, so a touched button shows its press at once,
     * as in a LinearLayout. A ViewGroup waits by default, and on a quick tap
     * the press was drawn only after the tap had started a search.
     */
    override fun shouldDelayChildPressedState() = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val room = max(width - paddingLeft - paddingRight, 0)
        val atMost = MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST)
        val query = getChildAt(0) as TextView
        var others = 0
        for (index in 1 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == View.GONE) continue
            child.measure(
                getChildMeasureSpec(atMost, 0, child.layoutParams.width),
                getChildMeasureSpec(heightMeasureSpec, paddingTop + paddingBottom, child.layoutParams.height),
            )
            if (index > 1) others += child.measuredWidth
        }
        val matchCase = getChildAt(1)
        val hint = query.hint?.toString().orEmpty()
        val queryNeed = ceil(query.paint.measureText(hint)).toInt() + query.compoundPaddingLeft + query.compoundPaddingRight
        twoRows = matchCase.visibility != View.GONE && others + matchCase.measuredWidth + queryNeed > room
        val queryWidth = max(room - others - if (twoRows || matchCase.visibility == View.GONE) 0 else matchCase.measuredWidth, 0)
        query.measure(
            MeasureSpec.makeMeasureSpec(queryWidth, MeasureSpec.EXACTLY),
            getChildMeasureSpec(heightMeasureSpec, paddingTop + paddingBottom, query.layoutParams.height),
        )
        var firstRow = query.measuredHeight
        for (index in 1 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == View.GONE || (index == 1 && twoRows)) continue
            firstRow = max(firstRow, child.measuredHeight)
        }
        val height = paddingTop + firstRow + (if (twoRows) matchCase.measuredHeight else 0) + paddingBottom
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val firstRow = (0 until childCount).map(::getChildAt)
            .filter { it.visibility != View.GONE && !(twoRows && it === getChildAt(1)) }
            .maxOfOrNull { it.measuredHeight } ?: 0
        var x = paddingLeft
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child.visibility == View.GONE || (index == 1 && twoRows)) continue
            val y = paddingTop + (firstRow - child.measuredHeight) / 2
            child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
            x += child.measuredWidth
        }
        if (twoRows) {
            val matchCase = getChildAt(1)
            val y = paddingTop + firstRow
            matchCase.layout(paddingLeft, y, paddingLeft + matchCase.measuredWidth, y + matchCase.measuredHeight)
        }
    }
}
