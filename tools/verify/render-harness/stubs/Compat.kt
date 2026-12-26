package androidx.core.content.res
import android.content.Context
import android.graphics.Typeface
object ResourcesCompat {
  fun getFont(c: Context, id: Int): Typeface? {
    val file = when (id) {
    1034 -> "anton.ttf"
    1035 -> "bebas_neue.ttf"
    1036 -> "chango.ttf"
    1037 -> "dotgothic16.ttf"
    1038 -> "poppins_bold.ttf"
    1039 -> "poppins_extralight.ttf"
    1040 -> "poppins_medium.ttf"
    1041 -> "poppins_regular.ttf"
    1042 -> "poppins_semibold.ttf"
    1043 -> "rubik_mono_one.ttf"
    1044 -> "silkscreen_bold.ttf"
      else -> return null
    }
    val f = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, java.io.File("/home/claude/Mote/app/src/main/res/font/" + file))
    return Typeface(f)
  }
}

