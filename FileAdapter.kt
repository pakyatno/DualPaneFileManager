package com.example.dualpane

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class FileAdapter(
    private var allFiles: List<File>,
    private val onClick: (File) -> Unit
) : RecyclerView.Adapter<FileAdapter.FileViewHolder>() {

    private var filteredFiles: List<File> = allFiles
    val selectedFiles = mutableSetOf<File>()

    enum class SortMode { NAME, SIZE, DATE, TYPE }
    private var sortMode = SortMode.NAME
    private var ascending = true

    class FileViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.icon)
        val name: TextView = view.findViewById(R.id.name)
        val info: TextView = view.findViewById(R.id.info)
        val checkBox: CheckBox = view.findViewById(R.id.checkBox)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FileViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_file, parent, false)
        return FileViewHolder(view)
    }

    override fun onBindViewHolder(holder: FileViewHolder, position: Int) {
        val file = filteredFiles[position]
        holder.name.text = file.name

        val sdf = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
        val sizeText = if (file.isDirectory) "Folder" else "${file.length() / 1024} KB"
        holder.info.text = "$sizeText • ${sdf.format(Date(file.lastModified()))}"

        if (file.isFile && isImage(file)) {
            val bmp = decodeThumbnail(file)
            if (bmp != null) holder.icon.setImageBitmap(bmp)
            else holder.icon.setImageResource(android.R.drawable.ic_menu_report_image)
        } else if (file.isDirectory) {
            holder.icon.setImageResource(android.R.drawable.ic_menu_agenda)
        } else {
            holder.icon.setImageResource(android.R.drawable.ic_menu_save)
        }

        holder.checkBox.setOnCheckedChangeListener(null)
        holder.checkBox.isChecked = selectedFiles.contains(file)
        holder.checkBox.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) selectedFiles.add(file) else selectedFiles.remove(file)
        }

        holder.itemView.setOnClickListener {
            onClick(file)
        }
    }

    override fun getItemCount(): Int = filteredFiles.size

    fun updateFiles(newFiles: List<File>) {
        allFiles = newFiles
        applySort()
        filteredFiles = allFiles
        selectedFiles.clear()
        notifyDataSetChanged()
    }

    fun filter(query: String) {
        filteredFiles = if (query.isBlank()) allFiles
        else allFiles.filter { it.name.contains(query, ignoreCase = true) }
        notifyDataSetChanged()
    }

    fun selectAll() {
        selectedFiles.clear()
        selectedFiles.addAll(filteredFiles)
        notifyDataSetChanged()
    }

    fun clearSelection() {
        selectedFiles.clear()
        notifyDataSetChanged()
    }

    fun setSort(mode: SortMode, asc: Boolean) {
        sortMode = mode
        ascending = asc
        applySort()
        filteredFiles = allFiles
        notifyDataSetChanged()
    }

    private fun applySort() {
        allFiles = when (sortMode) {
            SortMode.NAME -> allFiles.sortedBy { it.name.lowercase() }
            SortMode.SIZE -> allFiles.sortedBy { if (it.isDirectory) 0L else it.length() }
            SortMode.DATE -> allFiles.sortedBy { it.lastModified() }
            SortMode.TYPE -> allFiles.sortedBy { it.extension.lowercase() }
        }
        if (!ascending) allFiles = allFiles.reversed()
    }

    private fun isImage(file: File): Boolean {
        return file.extension.lowercase() in listOf("jpg", "jpeg", "png", "webp", "gif")
    }

    private fun decodeThumbnail(file: File): Bitmap? {
        return try {
            val options = BitmapFactory.Options()
            options.inSampleSize = 8
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (e: Exception) {
            null
        }
    }
}