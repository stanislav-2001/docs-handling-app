package svec.stanislav.docshandlingapp

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface DocumentUiState {
    object Initial : DocumentUiState
    data class Success(val file: File) : DocumentUiState
}

class DocumentViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<DocumentUiState>(DocumentUiState.Initial)
    val uiState: StateFlow<DocumentUiState> = _uiState.asStateFlow()

    private var pendingPhotoUri: Uri? = null

    fun createPhotoUri(context: Context): Uri {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val imageFile = File(context.cacheDir, "JPEG_${timeStamp}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
        pendingPhotoUri = uri
        return uri
    }

    fun onPhotoCaptured(context: Context, success: Boolean) {
        if (!success) {
            _uiState.value = DocumentUiState.Initial
            return
        }
        val uri = pendingPhotoUri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val file = getFileFromUri(context, uri)
            if (file != null && file.exists()) {
                _uiState.value = DocumentUiState.Success(file)
            } else {
                _uiState.value = DocumentUiState.Initial
            }
        }
    }

    fun getFileFromUri(context: Context, uri: Uri): File? {
        return try {
            if (uri.scheme == "file") {
                uri.path?.let { return File(it) }
            }

            val fileName = getFileName(context, uri) ?: "temp_${System.currentTimeMillis()}.jpg"
            val destinationFile = File(context.cacheDir, fileName)

            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                destinationFile.outputStream().use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            destinationFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        var name: String? = null
        if (uri.scheme == "content") {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index != -1) {
                        name = it.getString(index)
                    }
                }
            }
        }
        if (name == null) {
            name = uri.path?.let { path ->
                val cut = path.lastIndexOf('/')
                if (cut != -1) path.substring(cut + 1) else path
            }
        }
        return name
    }
}
