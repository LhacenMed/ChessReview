package com.lhacenmed.chessreview.ui.coach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.settings.Change
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The coach's picture: Levy's, the app's own, or one from the phone.
private const val FINN = "finn"
private const val OWN = "own-" // and when it was chosen: the name of its file

/** The picture a setting names, or Levy's if it is not there. */
@Composable
fun coachPicture(id: String): Painter {
    val context = LocalContext.current
    if (id == FINN) return painterResource(R.drawable.coach)
    return remember(id) {
        val own = if (id.startsWith(OWN)) BitmapFactory.decodeFile(File(context.filesDir, id).path) else null
        BitmapPainter((own ?: context.assets.open("coaches/levy.webp").use(BitmapFactory::decodeStream)).asImageBitmap())
    }
}

/** The pictures to choose from, and a place to add one's own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Coaches(settings: Settings, change: Change) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { keep(context, uri) }?.let { own -> change { it.copy(coachImage = own) } } }
    }
    val own = settings.coachImage.takeIf { it.startsWith(OWN) }
    FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
        for ((id, name) in listOfNotNull("" to "Levy", own?.let { it to "Yours" }, FINN to "Finn")) {
            val on = id == settings.coachImage
            Column(Modifier.clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.RadioButton) { change { it.copy(coachImage = id) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Image(coachPicture(id), null, Modifier.size(76.dp).border(3.dp, if (on) Green else Color.Transparent, RoundedCornerShape(12.dp))
                    .padding(5.dp).clip(RoundedCornerShape(8.dp)).background(palette.selected), contentScale = ContentScale.Crop)
                Text(name, style = Type.label, color = if (on) palette.textPrimary else palette.textSecondary, modifier = Modifier.padding(vertical = 4.dp))
            }
        }
        Box(Modifier.size(76.dp).padding(5.dp).clip(RoundedCornerShape(8.dp)).background(palette.selected)
            .clickable(role = Role.Button) { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
            .semantics { contentDescription = "Choose a picture from the phone" }, Alignment.Center) {
            Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(24.dp), tint = palette.icon)
        }
    }
}

/** Keeps the middle square of a picture as the coach's, in place of the one before it; its name, or null if it cannot be read. */
private fun keep(context: Context, uri: Uri): String? = runCatching {
    val image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(maxOf(1, minOf(info.size.width, info.size.height) / 300))
    }
    val side = minOf(image.width, image.height)
    val name = "$OWN${System.currentTimeMillis()}"
    val before = context.filesDir.listFiles().orEmpty().filter { it.name.startsWith(OWN) }
    File(context.filesDir, name).outputStream().use {
        Bitmap.createBitmap(image, (image.width - side) / 2, (image.height - side) / 2, side, side).compress(Bitmap.CompressFormat.PNG, 100, it)
    }
    before.forEach(File::delete)
    name
}.getOrNull()
