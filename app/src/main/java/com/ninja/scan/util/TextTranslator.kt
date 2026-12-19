package com.ninja.scan.util

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

/**
 * On-device translation between the app's three languages using ML Kit. The
 * scanned text is never sent anywhere: only the language packs (a one-time
 * download of tens of MB each) come from the network.
 */
object TextTranslator {

    enum class Lang(val code: String) {
        English(TranslateLanguage.ENGLISH),
        Malay(TranslateLanguage.MALAY),
        Chinese(TranslateLanguage.CHINESE),
    }

    /** Best guess at the language of [text], or null when it isn't one of [Lang]. */
    suspend fun detect(text: String): Lang? {
        val client = LanguageIdentification.getClient()
        return try {
            val tag = client.identifyLanguage(text.take(500)).await()
            // Malay and Indonesian text is often tagged "id"; both read fine through the Malay pack.
            val code = if (tag == "id") TranslateLanguage.MALAY
            else TranslateLanguage.fromLanguageTag(tag)
            Lang.entries.firstOrNull { it.code == code }
        } finally {
            client.close()
        }
    }

    /** Translates [text], downloading the needed language packs first if they aren't on the phone. */
    suspend fun translate(text: String, from: Lang, to: Lang): String {
        require(from != to) { "Pick two different languages" }
        val translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(from.code)
                .setTargetLanguage(to.code)
                .build()
        )
        return try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            val parts = mutableListOf<String>()
            for (chunk in TextChunker.chunk(text)) parts += translator.translate(chunk).await()
            parts.joinToString("\n")
        } finally {
            translator.close()
        }
    }
}
