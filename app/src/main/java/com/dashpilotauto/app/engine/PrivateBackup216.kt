package com.dashpilotauto.app.engine

import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object PrivateBackup216 {
    const val KDF = "PBKDF2-SHA256-310000"
    data class Envelope(val salt:String,val iv:String,val data:String)
    private val random=SecureRandom()
    private val encoder=Base64.getUrlEncoder().withoutPadding()
    private val decoder=Base64.getUrlDecoder()
    private fun key(password:CharArray,salt:ByteArray):ByteArray {
        require(password.size in 12..128 && salt.size==16)
        val spec=PBEKeySpec(password,salt,310000,256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
    private fun cipher(mode:Int,password:CharArray,salt:ByteArray,iv:ByteArray,account:String):Cipher {
        require(iv.size==12 && account.isNotBlank())
        val bytes=key(password,salt)
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode,SecretKeySpec(bytes,"AES"),GCMParameterSpec(128,iv))
                updateAAD(("dashpilot-journal-216:"+account.trim().lowercase(Locale.ROOT)).toByteArray(Charsets.UTF_8))
            }
        } finally { bytes.fill(0) }
    }
    fun encrypt(data:ByteArray,password:CharArray,account:String):Envelope {
        require(data.size in 1..290000)
        val salt=ByteArray(16).also(random::nextBytes)
        val iv=ByteArray(12).also(random::nextBytes)
        val encrypted=cipher(Cipher.ENCRYPT_MODE,password,salt,iv,account).doFinal(data)
        return Envelope(encoder.encodeToString(salt),encoder.encodeToString(iv),encoder.encodeToString(encrypted))
    }
    fun decrypt(e:Envelope,password:CharArray,account:String):ByteArray {
        require(e.salt.length==22 && e.iv.length==16 && e.data.length in 24..400000)
        return cipher(Cipher.DECRYPT_MODE,password,decoder.decode(e.salt),decoder.decode(e.iv),account).doFinal(decoder.decode(e.data))
    }
}
