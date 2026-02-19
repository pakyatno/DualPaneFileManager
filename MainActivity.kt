package com.example.dualpane

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.client.extensions.android.http.AndroidHttp
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.FileList
import java.io.File
import java.io.FileOutputStream
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var recyclerLeft: RecyclerView
    private lateinit var recyclerRight: RecyclerView
    private lateinit var pathLeft: TextView
    private lateinit var pathRight: TextView
    private lateinit var searchBox: EditText

    private lateinit var btnCopy: Button
    private lateinit var btnMove: Button
    private lateinit var btnDelete: Button
    private lateinit var btnRename: Button
    private lateinit var btnSelectAll: Button
    private lateinit var btnClear: Button
    private lateinit var btnSort: Button
    private lateinit var btnDriveUpload: Button
    private lateinit var btnDriveDownload: Button
    private lateinit var btnDriveLogin: Button

    private lateinit var adapterLeft: FileAdapter
    private lateinit var adapterRight: FileAdapter

    private var currentDirLeft: File = Environment.getExternalStorageDirectory()
    private var currentDirRight: File = Environment.getExternalStorageDirectory()

    private var activePane: Pane = Pane.LEFT

    enum class Pane { LEFT, RIGHT }

    private lateinit var googleSignInClient: GoogleSignInClient
    private var driveService: Drive? = null
    private val RC_SIGN_IN = 9001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Dark mode otomatis
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

        setContentView(R.layout.activity_main)

        recyclerLeft = findViewById(R.id.recyclerLeft)
        recyclerRight = findViewById(R.id.recyclerRight)
        pathLeft = findViewById(R.id.pathLeft)
        pathRight = findViewById(R.id.pathRight)
        searchBox = findViewById(R.id.searchBox)

        btnCopy = findViewById(R.id.btnCopy)
        btnMove = findViewById(R.id.btnMove)
        btnDelete = findViewById(R.id.btnDelete)
        btnRename = findViewById(R.id.btnRename)
        btnSelectAll = findViewById(R.id.btnSelectAll)
        btnClear = findViewById(R.id.btnClear)
        btnSort = findViewById(R.id.btnSort)
        btnDriveUpload = findViewById(R.id.btnDriveUpload)
        btnDriveDownload = findViewById(R.id.btnDriveDownload)
        btnDriveLogin = findViewById(R.id.btnDriveLogin)

        recyclerLeft.layoutManager = LinearLayoutManager(this)
        recyclerRight.layoutManager = LinearLayoutManager(this)

        adapterLeft = FileAdapter(listFiles(currentDirLeft)) { file ->
            activePane = Pane.LEFT
            onFileClickedLeft(file)
        }

        adapterRight = FileAdapter(listFiles(currentDirRight)) { file ->
            activePane = Pane.RIGHT
            onFileClickedRight(file)
        }

        recyclerLeft.adapter = adapterLeft
        recyclerRight.adapter = adapterRight

        recyclerLeft.setOnTouchListener { _, _ ->
            activePane = Pane.LEFT
            false
        }

        recyclerRight.setOnTouchListener { _, _ ->
            activePane = Pane.RIGHT
            false
        }

        updatePathLabels()
        setupButtons()
        setupSearch()
        setupGoogleDrive()
    }

    private fun listFiles(dir: File): List<File> {
        return dir.listFiles()?.toList() ?: emptyList()
    }

    private fun onFileClickedLeft(file: File) {
        if (file.isDirectory) {
            currentDirLeft = file
            adapterLeft.updateFiles(listFiles(file))
            updatePathLabels()
        }
    }

    private fun onFileClickedRight(file: File) {
        if (file.isDirectory) {
            currentDirRight = file
            adapterRight.updateFiles(listFiles(file))
            updatePathLabels()
        }
    }

    private fun setupButtons() {
        btnCopy.setOnClickListener { copyOrMove(false) }
        btnMove.setOnClickListener { copyOrMove(true) }
        btnDelete.setOnClickListener { deleteSelected() }
        btnRename.setOnClickListener { renameSelected() }
        btnSelectAll.setOnClickListener { getActiveAdapter().selectAll() }
        btnClear.setOnClickListener { getActiveAdapter().clearSelection() }
        btnSort.setOnClickListener { showSortDialog() }

        btnDriveLogin.setOnClickListener { signInToGoogleDrive() }
        btnDriveUpload.setOnClickListener { uploadSelectedToDrive() }
        btnDriveDownload.setOnClickListener { downloadFromDrive() }
    }

    private fun setupSearch() {
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun afterTextChanged(s: Editable?) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                adapterLeft.filter(s.toString())
                adapterRight.filter(s.toString())
            }
        })
    }

    private fun getActiveAdapter(): FileAdapter {
        return if (activePane == Pane.LEFT) adapterLeft else adapterRight
    }

    // ---------------- FILE OPERATIONS ----------------

    private fun copyOrMove(move: Boolean) {
        val sourceAdapter = getActiveAdapter()
        val targetDir = if (activePane == Pane.LEFT) currentDirRight else currentDirLeft

        val selected = sourceAdapter.selectedFiles.toList()
        if (selected.isEmpty()) {
            Toast.makeText(this, "Tidak ada file dipilih", Toast.LENGTH_SHORT).show()
            return
        }

        for (file in selected) {
            val dest = File(targetDir, file.name)
            if (file.isDirectory) {
                copyDirectory(file, dest)
                if (move) file.deleteRecursively()
            } else {
                file.copyTo(dest, overwrite = true)
                if (move) file.delete()
            }
        }

        refreshBothPanes()
        sourceAdapter.clearSelection()
        Toast.makeText(this, if (move) "Move selesai" else "Copy selesai", Toast.LENGTH_SHORT).show()
    }

    private fun deleteSelected() {
        val adapter = getActiveAdapter()
        val selected = adapter.selectedFiles.toList()
        if (selected.isEmpty()) {
            Toast.makeText(this, "Tidak ada file dipilih", Toast.LENGTH_SHORT).show()
            return
        }

        for (file in selected) {
            if (file.isDirectory) file.deleteRecursively() else file.delete()
        }

        refreshBothPanes()
        adapter.clearSelection()
        Toast.makeText(this, "Delete selesai", Toast.LENGTH_SHORT).show()
    }

    private fun renameSelected() {
        val adapter = getActiveAdapter()
        val selected = adapter.selectedFiles.toList()
        if (selected.size != 1) {
            Toast.makeText(this, "Pilih satu file/folder untuk rename", Toast.LENGTH_SHORT).show()
            return
        }

        val file = selected.first()
        val input = EditText(this)
        input.setText(file.name)

        AlertDialog.Builder(this)
            .setTitle("Rename")
            .setView(input)
            .setPositiveButton("OK") { _, _ ->
                val newName = input.text.toString()
                if (newName.isNotBlank()) {
                    val newFile = File(file.parent, newName)
                    if (file.renameTo(newFile)) {
                        refreshBothPanes()
                        Toast.makeText(this, "Rename berhasil", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Rename gagal", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun copyDirectory(src: File, dest: File) {
        if (!dest.exists()) dest.mkdirs()
        src.listFiles()?.forEach { file ->
            val target = File(dest, file.name)
            if (file.isDirectory) copyDirectory(file, target)
            else file.copyTo(target, overwrite = true)
        }
    }

    private fun refreshBothPanes() {
        adapterLeft.updateFiles(listFiles(currentDirLeft))
        adapterRight.updateFiles(listFiles(currentDirRight))
        updatePathLabels()
    }

    private fun updatePathLabels() {
        pathLeft.text = "Left: ${currentDirLeft.absolutePath}"
        pathRight.text = "Right: ${currentDirRight.absolutePath}"
    }

    private fun showSortDialog() {
        val sortOptions = arrayOf("Nama", "Ukuran", "Tanggal", "Tipe")
        val orderOptions = arrayOf("Ascending", "Descending")

        var selectedSort = 0
        var selectedOrder = 0

        AlertDialog.Builder(this)
            .setTitle("Sort By")
            .setSingleChoiceItems(sortOptions, 0) { _, which ->
                selectedSort = which
            }
            .setPositiveButton("Next") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("Order")
                    .setSingleChoiceItems(orderOptions, 0) { _, which ->
                        selectedOrder = which
                    }
                    .setPositiveButton("Apply") { _, _ ->
                        val mode = when (selectedSort) {
                            0 -> FileAdapter.SortMode.NAME
                            1 -> FileAdapter.SortMode.SIZE
                            2 -> FileAdapter.SortMode.DATE
                            else -> FileAdapter.SortMode.TYPE
                        }
                        val asc = selectedOrder == 0
                        getActiveAdapter().setSort(mode, asc)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------------- GOOGLE DRIVE ----------------

    private fun setupGoogleDrive() {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DriveScopes.DRIVE_FILE))
            .build()

        googleSignInClient = GoogleSignIn.getClient(this, gso)
    }

    private fun signInToGoogleDrive() {
        val signInIntent = googleSignInClient.signInIntent
        startActivityForResult(signInIntent, RC_SIGN_IN)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == RC_SIGN_IN) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            if (task.isSuccessful) {
                val account = task.result
                val credential = GoogleAccountCredential.usingOAuth2(
                    this, listOf(DriveScopes.DRIVE_FILE)
                )
                credential.selectedAccount = account.account

                driveService = Drive.Builder(
                    AndroidHttp.newCompatibleTransport(),
                    GsonFactory.getDefaultInstance(),
                    credential
                ).setApplicationName("DualPane File Manager").build()

                Toast.makeText(this, "Terhubung ke Google Drive", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Gagal login Google Drive", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------------- UPLOAD TO DRIVE ----------------

    private fun uploadSelectedToDrive() {
        if (driveService == null) {
            Toast.makeText(this, "Silakan login Google Drive terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val adapter = getActiveAdapter()
        val selected = adapter.selectedFiles.toList()
        if (selected.isEmpty()) {
            Toast.makeText(this, "Tidak ada file dipilih untuk upload", Toast.LENGTH_SHORT).show()
            return
        }

        Thread {
            try {
                for (file in selected) {
                    if (file.isFile) {
                        val fileMetadata = com.google.api.services.drive.model.File()
                        fileMetadata.name = file.name

                        val content = com.google.api.client.http.FileContent(
                            "application/octet-stream", file
                        )

                        driveService!!.files().create(fileMetadata, content)
                            .setFields("id")
                            .execute()
                    }
                }
                runOnUiThread {
                    Toast.makeText(this, "Upload ke Google Drive selesai", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Upload gagal: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // ---------------- DOWNLOAD FROM DRIVE ----------------

    private fun downloadFromDrive() {
        if (driveService == null) {
            Toast.makeText(this, "Silakan login Google Drive terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        Thread {
            try {
                val result: FileList = driveService!!.files().list()
                    .setPageSize(50)
                    .setFields("files(id, name)")
                    .execute()

                val files = result.files
                if (files == null || files.isEmpty()) {
                    runOnUiThread {
                        Toast.makeText(this, "Tidak ada file di Google Drive", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }

                val fileNames = files.map { it.name }.toTypedArray()

                runOnUiThread {
                    AlertDialog.Builder(this)
                        .setTitle("Pilih file untuk download")
                        .setItems(fileNames) { _, which ->
                            val file = files[which]
                            downloadDriveFile(file.id, file.name)
                        }
                        .show()
                }

            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Gagal mengambil daftar file Drive: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun downloadDriveFile(fileId: String, fileName: String) {
        Thread {
            try {
                val outputFile = File(currentDirLeft, fileName)
                val outputStream = FileOutputStream(outputFile)

                driveService!!.files().get(fileId)
                    .executeMediaAndDownloadTo(outputStream)

                outputStream.flush()
                outputStream.close()

                runOnUiThread {
                    refreshBothPanes()
                    Toast.makeText(this, "Download selesai: $fileName", Toast.LENGTH_SHORT).show()
                }

            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Download gagal: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    override fun onBackPressed() {
        var handled = false

        if (currentDirLeft.parentFile != null) {
            currentDirLeft = currentDirLeft.parentFile!!
            adapterLeft.updateFiles(listFiles(currentDirLeft))
            handled = true
        }

        if (currentDirRight.parentFile != null) {
            currentDirRight = currentDirRight.parentFile!!
            adapterRight.updateFiles(listFiles(currentDirRight))
            handled = true
        }

        if (!handled) super.onBackPressed()
        else updatePathLabels()
    }
}