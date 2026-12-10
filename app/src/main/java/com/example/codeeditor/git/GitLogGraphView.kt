package com.example.codeeditor.git

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/**
 * A Custom View that renders precise git log graph segments, nodes, splits, and merges.
 */
class GitLogGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 5f
        style = Paint.Style.STROKE
    }

    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val innerNodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E1E1E")
        style = Paint.Style.FILL
    }

    private val path = Path()
    private var commit: GitLogCommit? = null

    private val defaultColors = listOf(
        Color.parseColor("#4FC3F7"),
        Color.parseColor("#81C784"),
        Color.parseColor("#FFB74D"),
        Color.parseColor("#BA68C8"),
        Color.parseColor("#FF8A65"),
        Color.parseColor("#4DD0E1"),
        Color.parseColor("#AED581"),
        Color.parseColor("#F48FB1")
    )

    fun setCommit(commit: GitLogCommit) {
        this.commit = commit
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val c = commit ?: return
        val colWidth = 18f
        val startX = 14f + c.columnIndex * colWidth
        val centerY = height / 2f

        // 1. Draw all branch graph segments (lines / curves)
        for (seg in c.graphSegments) {
            linePaint.color = try { Color.parseColor(seg.colorHex) } catch (e: Exception) { defaultColors[0] }
            val x1 = 14f + seg.fromCol * colWidth
            val x2 = 14f + seg.toCol * colWidth

            val y1 = if (seg.isTopHalf) 0f else centerY
            val y2 = if (seg.isTopHalf) centerY else height.toFloat()

            if (x1 == x2) {
                // Straight vertical line segment
                canvas.drawLine(x1, y1, x2, y2, linePaint)
            } else {
                // Curved transition line segment for branch splits / merges
                path.reset()
                path.moveTo(x1, y1)
                val midY = (y1 + y2) / 2f
                path.cubicTo(x1, midY, x2, midY, x2, y2)
                canvas.drawPath(path, linePaint)
            }
        }

        // 2. Draw commit node circle at (startX, centerY)
        nodePaint.color = try { Color.parseColor(c.branchColorHex) } catch (e: Exception) { defaultColors[0] }
        canvas.drawCircle(startX, centerY, 7f, nodePaint)
        canvas.drawCircle(startX, centerY, 3.5f, innerNodePaint)
    }
}
