package com.example.codeeditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.codeeditor.git.ChangeKind
import com.example.codeeditor.git.GitRow
import com.example.codeeditor.git.GitSection
import com.example.codeeditor.git.MarkColor
import com.example.codeeditor.git.letter
import com.example.codeeditor.git.markColor

/** The Git panel's change list: a header per section, then a row per file with its actions. */
class GitChangesAdapter(private val listener: Listener) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    interface Listener {
        fun stage(row: GitRow.File)
        fun unstage(row: GitRow.File)

        /** Asks first: it loses work. */
        fun discard(row: GitRow.File)
        fun stageAll()
        fun unstageAll()

        /** Shows the row's diff. */
        fun open(row: GitRow.File)
    }

    private var rows: List<GitRow> = emptyList()

    fun submit(rows: List<GitRow>) {
        // Refreshes mostly find nothing new; rebinding then could drop a tap that's under way.
        if (rows == this.rows) return
        this.rows = rows
        notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size

    override fun getItemViewType(position: Int) = when (rows[position]) {
        is GitRow.Header -> R.layout.item_git_header
        is GitRow.File -> R.layout.item_git_change
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(viewType, parent, false)
        return object : RecyclerView.ViewHolder(view) {}
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is GitRow.Header -> bindHeader(holder.itemView, row)
            is GitRow.File -> bindFile(holder.itemView, row)
        }
    }

    private fun bindHeader(view: View, row: GitRow.Header) {
        val staged = row.section == GitSection.STAGED
        view.findViewById<TextView>(R.id.gitSectionTitle).text =
            "${if (staged) "Staged Changes" else "Changes"} (${row.count})"
        view.findViewById<TextView>(R.id.gitSectionAction).apply {
            visibility = if (row.count > 0) View.VISIBLE else View.INVISIBLE
            text = if (staged) UNSTAGE else STAGE
            contentDescription = if (staged) "Unstage all" else "Stage all"
            setOnClickListener { if (staged) listener.unstageAll() else listener.stageAll() }
        }
    }

    private fun bindFile(view: View, row: GitRow.File) {
        val kind = row.change.kind
        view.setOnClickListener { listener.open(row) }
        view.findViewById<TextView>(R.id.gitChangeLetter).apply {
            text = kind.letter
            setTextColor(GitColors.of(context, kind.markColor))
        }
        view.findViewById<TextView>(R.id.gitChangeName).text = row.name
        view.findViewById<TextView>(R.id.gitChangeFolder).text = row.folder
        val staged = row.section == GitSection.STAGED
        view.findViewById<TextView>(R.id.gitChangeToggle).apply {
            text = if (staged) UNSTAGE else STAGE
            contentDescription = "${if (staged) "Unstage" else "Stage"} ${row.change.path}"
            setOnClickListener { if (staged) listener.unstage(row) else listener.stage(row) }
        }
        view.findViewById<TextView>(R.id.gitChangeDiscard).apply {
            visibility = if (row.canDiscard) View.VISIBLE else View.GONE
            val untracked = kind == ChangeKind.UNTRACKED
            text = if (untracked) DELETE else RESTORE
            contentDescription = "${if (untracked) "Delete" else "Restore"} ${row.change.path}"
            setOnClickListener { listener.discard(row) }
        }
    }

    private companion object {
        const val STAGE = "+"
        const val UNSTAGE = "−"
        const val RESTORE = "↶"
        const val DELETE = "🗑"
    }
}

/** The theme's colours for Git changes. */
object GitColors {
    @JvmStatic
    fun of(context: Context, color: MarkColor): Int = context.getColor(
        when (color) {
            MarkColor.ADDED -> R.color.git_added
            MarkColor.MODIFIED -> R.color.git_modified
            MarkColor.CONFLICT -> R.color.git_conflict
        }
    )
}

/** A short text, e.g. a status letter, drawn as a drawable: for the end of a button. */
class LetterDrawable(private val letter: String, color: Int, textSizePx: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = textSizePx
        isFakeBoldText = true
    }

    override fun getIntrinsicWidth() = paint.measureText(letter).toInt() + 1
    override fun getIntrinsicHeight() = (paint.fontMetrics.descent - paint.fontMetrics.ascent).toInt() + 1

    override fun draw(canvas: Canvas) {
        val baseline = bounds.exactCenterY() - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2
        canvas.drawText(letter, bounds.left.toFloat(), baseline, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
