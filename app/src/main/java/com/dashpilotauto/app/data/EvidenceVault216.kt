package com.dashpilotauto.app.data

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import java.io.File
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object EvidenceVault216 {
    data class Entry(val name:String,val bytes:Long)
    private const val MAX=5*1024*1024
    private const val MAX_COUNT=12
    private val namePattern=Regex("[0-9a-f-]{36}\\.(pdf|png|jpg)")
    private fun owner(auth:AuthUiState):String{
        val now=AuthManager.state.value
        require(now.isLoggedIn&&now.email==auth.email&&now.sessionToken==auth.sessionToken&&auth.sessionToken.isNotBlank()&&auth.email.isNotBlank()){"La sesión cambió."}
        return MessageDigest.getInstance("SHA-256").digest(auth.email.trim().lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
    }
    private fun folder(context:Context,auth:AuthUiState):File{
        val f=File(context.noBackupFilesDir,"evidence216/"+owner(auth))
        check(f.isDirectory||f.mkdirs())
        return f
    }
    private fun key(owner:String,create:Boolean):SecretKey{
        val alias="dp_evidence216_"+owner
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return it}
        check(create){"La clave local ya no está disponible."}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    @Synchronized fun list(context:Context,auth:AuthUiState):List<Entry> =
        folder(context,auth).listFiles().orEmpty().filter{it.isFile&&namePattern.matches(it.name)}.sortedByDescending{it.lastModified()}.map{Entry(it.name,it.length())}
    private fun ext(data:ByteArray):String?{
        if(data.size<8)return null
        if(data.copyOfRange(0,5).contentEquals("%PDF-".toByteArray(Charsets.US_ASCII)))return "pdf"
        if(data.copyOfRange(0,8).contentEquals(byteArrayOf(0x89.toByte(),80,78,71,13,10,26,10)))return "png"
        if(data[0]==0xff.toByte()&&data[1]==0xd8.toByte()&&data[2]==0xff.toByte())return "jpg"
        return null
    }
    @Synchronized fun add(context:Context,auth:AuthUiState,source:Uri):List<Entry>{
        val id=owner(auth);val dir=folder(context,auth)
        check(list(context,auth).size<MAX_COUNT){"Límite de 12 archivos."}
        val buffer=ByteArray(8192)
        val plain=context.contentResolver.openInputStream(source)?.use{input->
            val out=ByteArrayOutputStream()
            while(true){val n=input.read(buffer);if(n<0)break;if(n==0)continue;require(out.size()+n<=MAX){"Archivo mayor a 5 MB."};out.write(buffer,0,n)}
            out.toByteArray()
        }?:error("No se pudo abrir el archivo.")
        try{
            val extension=ext(plain)?:error("Formato no admitido. Usa PDF, PNG o JPG.")
            val name=UUID.randomUUID().toString()+"."+extension
            val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,key(id,true));updateAAD(name.toByteArray(Charsets.UTF_8))}
            require(c.iv.size==12)
            val encrypted=c.doFinal(plain)
            check(owner(auth)==id)
            val file=AtomicFile(File(dir,name));val out=file.startWrite()
            try{out.write(c.iv);out.write(encrypted);check(owner(auth)==id);file.finishWrite(out)}catch(e:Exception){file.failWrite(out);throw e}
            return list(context,auth)
        }finally{plain.fill(0);buffer.fill(0)}
    }
    @Synchronized fun export(context:Context,auth:AuthUiState,name:String,destination:Uri){
        val id=owner(auth);require(namePattern.matches(name))
        val f=File(folder(context,auth),name);require(f.length() in 29L..(MAX.toLong()+28))
        val data=f.readBytes()
        val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key(id,false),GCMParameterSpec(128,data.copyOfRange(0,12)));updateAAD(name.toByteArray(Charsets.UTF_8))}
        val plain=cipher.doFinal(data,12,data.size-12)
        try{check(owner(auth)==id);context.contentResolver.openOutputStream(destination,"wt")?.use{it.write(plain)}?:error("No se pudo guardar.")}finally{plain.fill(0)}
    }
    @Synchronized fun remove(context:Context,auth:AuthUiState,name:String):List<Entry>{
        require(namePattern.matches(name));val f=File(folder(context,auth),name)
        check(f.delete()){"No se pudo eliminar."}
        return list(context,auth)
    }
}
