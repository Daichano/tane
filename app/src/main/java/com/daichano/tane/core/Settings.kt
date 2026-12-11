package com.daichano.tane.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 設定値。トークンはソースに書かず、端末の Android Keystore の鍵で暗号化して保存する。
 */
object Settings {
    private const val TAG = "Settings"
    private const val PREFS = "settings"
    private const val KEY_NOTION = "notion_token"
    private const val KEY_GITHUB = "github_token"
    private const val KEY_DB = "notion_database"
    private const val KEY_DS = "notion_data_source"
    private const val KEY_CAL_PREFIX = "calendar_"

    /** 最初に作った「タスク」データベース。設定画面で変えられる。 */
    const val DEFAULT_DATABASE = "4333a80a6d5481b193cfef488c809701"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun notionToken(context: Context): String = readSecret(context, KEY_NOTION)
    fun saveNotionToken(context: Context, token: String) = writeSecret(context, KEY_NOTION, token.trim())

    fun githubToken(context: Context): String = readSecret(context, KEY_GITHUB)
    fun saveGithubToken(context: Context, token: String) = writeSecret(context, KEY_GITHUB, token.trim())

    fun database(context: Context): String =
        prefs(context).getString(KEY_DB, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_DATABASE

    fun saveDatabase(context: Context, db: String) {
        prefs(context).edit().putString(KEY_DB, db.trim()).remove(KEY_DS).apply()
    }

    /** データベースから引いたデータソース ID(キャッシュ)。 */
    fun dataSource(context: Context): String = prefs(context).getString(KEY_DS, "") ?: ""
    fun saveDataSource(context: Context, id: String) {
        prefs(context).edit().putString(KEY_DS, id).apply()
    }

    /** 書き込み先(自分 / ふたり / メールから)ごとの端末カレンダー ID。未設定は -1。 */
    fun calendarFor(context: Context, target: String): Long =
        prefs(context).getLong(KEY_CAL_PREFIX + target, -1L)

    fun saveCalendarFor(context: Context, target: String, calendarId: Long) {
        prefs(context).edit().putLong(KEY_CAL_PREFIX + target, calendarId).apply()
    }

    // --- 暗号化 ---

    private const val ALIAS = "tane_settings"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun writeSecret(context: Context, name: String, value: String) {
        if (value.isEmpty()) {
            prefs(context).edit().remove(name).apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val enc = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(enc, Base64.NO_WRAP)
        prefs(context).edit().putString(name, packed).apply()
    }

    private fun readSecret(context: Context, name: String): String {
        val packed = prefs(context).getString(name, null) ?: return ""
        return try {
            val (iv, enc) = packed.split(":", limit = 2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(enc, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (t: Throwable) {
            AppLog.w(TAG, "secret $name unreadable", t)
            ""
        }
    }
}
