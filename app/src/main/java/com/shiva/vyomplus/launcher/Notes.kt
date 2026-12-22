package com.shiva.vyomplus.launcher

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private data class VyomNote(val id:String,val title:String,val body:String,val color:Int,val pinned:Boolean,val updated:Long)

private object VyomNotesVault {
    private const val alias = "vyom_private_notes_aes"
    private const val prefs = "vyom_private_notes"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return kg.generateKey()
    }
    fun read(ctx:Context):List<VyomNote> {
        return try {
            val packed = ctx.getSharedPreferences(prefs, Context.MODE_PRIVATE).getString("blob", null) ?: return emptyList()
            val bytes = Base64.decode(packed, Base64.NO_WRAP)
            val bb = ByteBuffer.wrap(bytes)
            val iv = ByteArray(12).also { bb.get(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), javax.crypto.spec.GCMParameterSpec(128, iv))
            val arr = JSONArray(String(cipher.doFinal(ByteArray(bb.remaining()).also { bb.get(it) }), Charsets.UTF_8))
            (0 until arr.length()).map { n -> arr.getJSONObject(n).let { o ->
                VyomNote(o.optString("id"),o.optString("title"),o.optString("body"),o.optInt("color"),o.optBoolean("pin"),o.optLong("time"))
            } }
        } catch (_:Exception) { emptyList() }
    }
    fun write(ctx:Context, notes:List<VyomNote>) {
        val arr=JSONArray()
        notes.forEach { arr.put(JSONObject().put("id",it.id).put("title",it.title).put("body",it.body).put("color",it.color).put("pin",it.pinned).put("time",it.updated)) }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val data=cipher.doFinal(arr.toString().toByteArray(Charsets.UTF_8))
        val packed=ByteBuffer.allocate(cipher.iv.size+data.size).put(cipher.iv).put(data).array()
        ctx.getSharedPreferences(prefs,Context.MODE_PRIVATE).edit().putString("blob",Base64.encodeToString(packed,Base64.NO_WRAP)).apply()
    }
}

@Composable
internal fun PrivateNotesApp(onClose:()->Unit) {
    val ctx=LocalContext.current
    val notes=remember { mutableStateListOf<VyomNote>().apply { addAll(VyomNotesVault.read(ctx)) } }
    val colors=listOf(0xFF252A31.toInt(),0xFF3B3024.toInt(),0xFF24372F.toInt(),0xFF302A43.toInt(),0xFF3D292D.toInt(),0xFF293744.toInt())
    var search by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<VyomNote?>(null) }
    fun save(){ VyomNotesVault.write(ctx,notes.toList()) }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("VYOM NOTES",Vx.Ivory,18,2f); Mono("PRIVATE NOTEBOOK",Vx.Dim,9,1.2f) }
            VxButton("DONE"){onClose()}
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Vx.Panel).padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("⌕",color=Vx.Dim,fontSize=20.sp); Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if(search.isBlank()) Mono("Search notes",Vx.Dim,11)
                BasicTextField(search,{search=it},singleLine=true,cursorBrush=SolidColor(LocalAccent.current),
                    textStyle=TextStyle(color=Vx.Ivory,fontSize=13.sp,fontFamily=FontFamily.Monospace),modifier=Modifier.fillMaxWidth())
            }
            if(search.isNotBlank()) Text("×",Modifier.clickable{search=""}.padding(4.dp),color=Vx.Dim)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Mono("\${notes.size} NOTES",Vx.Dim,9,1.2f); Spacer(Modifier.weight(1f))
            VxButton("+ NEW NOTE",accent=true){selected=null;showEditor=true}
        }
        Spacer(Modifier.height(10.dp))
        val visible=notes.filter{search.isBlank()||it.title.contains(search,true)||it.body.contains(search,true)}
            .sortedWith(compareByDescending<VyomNote>{it.pinned}.thenByDescending{it.updated})
        if(visible.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Mono(if(search.isBlank())"YOUR NOTEBOOK IS EMPTY" else "NO MATCHING NOTES",Vx.Ivory,12,1f)
                Mono("Create a note to get started.",Vx.Dim,10)
            }
        } else LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
            items(visible,key={it.id}) { note ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Color(note.color))
                    .clickable{selected=note;showEditor=true}.padding(14.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(note.title.ifBlank{"Untitled note"},Modifier.weight(1f),color=Vx.Ivory,fontSize=14.sp,fontFamily=FontFamily.Monospace,maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(note.pinned) Text("PINNED",color=LocalAccent.current,fontSize=9.sp)
                    }
                    if(note.body.isNotBlank()) { Spacer(Modifier.height(7.dp)); Text(note.body,color=Vx.Ivory.copy(alpha=.82f),fontSize=12.sp,maxLines=5,overflow=TextOverflow.Ellipsis) }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(java.text.SimpleDateFormat("dd MMM · HH:mm",java.util.Locale.getDefault()).format(java.util.Date(note.updated)),Modifier.weight(1f),color=Vx.Ivory.copy(alpha=.55f),fontSize=9.sp)
                        Text(if(note.pinned)"UNPIN" else "PIN",Modifier.clickable{val i=notes.indexOfFirst{it.id==note.id};if(i>=0)notes[i]=note.copy(pinned=!note.pinned);save()}.padding(6.dp),color=Vx.Ivory,fontSize=9.sp)
                        Text("DELETE",Modifier.clickable{notes.removeAll{it.id==note.id};save()}.padding(6.dp),color=Color(0xFFFF8C82),fontSize=9.sp)
                    }
                }
            }
        }
    }
    if(showEditor) {
        var title by remember(selected?.id){mutableStateOf(selected?.title?:"")}
        var body by remember(selected?.id){mutableStateOf(selected?.body?:"")}
        var color by remember(selected?.id){mutableIntStateOf(selected?.color?:colors.first())}
        AlertDialog(onDismissRequest={showEditor=false;selected=null},containerColor=Vx.Panel,
            title={Text(if(selected==null)"New note" else "Edit note",color=Vx.Ivory)},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(title,{title=it},label={Text("Title")},singleLine=true)
                    OutlinedTextField(body,{body=it},label={Text("Write your note")},minLines=5)
                    Text("NOTE COLOUR",color=Vx.Dim,fontSize=9.sp)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { colors.forEach{c->
                        Box(Modifier.size(27.dp).clip(RoundedCornerShape(24.dp)).background(Color(c))
                            .border(if(color==c)2.dp else 1.dp,if(color==c)LocalAccent.current else Vx.Edge,RoundedCornerShape(24.dp))
                            .clickable{color=c})
                    } }
                }
            },
            confirmButton={TextButton(onClick={
                val now=System.currentTimeMillis();val old=selected
                val note=VyomNote(old?.id?:java.util.UUID.randomUUID().toString(),title.trim(),body.trim(),color,old?.pinned?:false,now)
                val i=notes.indexOfFirst{it.id==note.id};if(i>=0)notes[i]=note else notes.add(0,note)
                save();showEditor=false;selected=null
            }){Text("SAVE",color=LocalAccent.current)}},
            dismissButton={TextButton(onClick={showEditor=false;selected=null}){Text("CANCEL",color=Vx.Dim)}}
        )
    }
}
