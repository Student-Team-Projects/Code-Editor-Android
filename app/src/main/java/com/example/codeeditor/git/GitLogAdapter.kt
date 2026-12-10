package com.example.codeeditor.git

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.codeeditor.R

class GitLogAdapter : RecyclerView.Adapter<GitLogAdapter.LogViewHolder>() {

    private val commits = mutableListOf<GitLogCommit>()

    fun submitList(list: List<GitLogCommit>) {
        commits.clear()
        commits.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LogViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_git_commit_log, parent, false)
        return LogViewHolder(view)
    }

    override fun onBindViewHolder(holder: LogViewHolder, position: Int) {
        holder.bind(commits[position])
    }

    override fun getItemCount(): Int = commits.size

    class LogViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val graphView: GitLogGraphView = itemView.findViewById(R.id.graphView)
        private val txtRefs: TextView = itemView.findViewById(R.id.txtRefs)
        private val txtMessage: TextView = itemView.findViewById(R.id.txtCommitMessage)
        private val txtHash: TextView = itemView.findViewById(R.id.txtHash)
        private val txtAuthorDate: TextView = itemView.findViewById(R.id.txtAuthorDate)

        fun bind(commit: GitLogCommit) {
            graphView.setCommit(commit)
            txtMessage.text = commit.message
            txtHash.text = commit.hash
            txtAuthorDate.text = "${commit.author} · ${commit.date}"

            if (commit.refs.isNotEmpty()) {
                txtRefs.visibility = View.VISIBLE
                txtRefs.text = commit.refs.joinToString(", ")
            } else {
                txtRefs.visibility = View.GONE
            }
        }
    }
}
