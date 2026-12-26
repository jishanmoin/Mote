package androidx.core.content
import android.content.Context
import android.net.Uri
import java.io.File
class FileProvider {
    companion object { @JvmStatic fun getUriForFile(c: Context, authority: String, f: File): Uri = Uri.EMPTY }
}
