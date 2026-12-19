package com.ninja.scan.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.ninja.scan.R
import com.ninja.scan.cards.CardReminders
import com.ninja.scan.drive.BackupCrypto
import com.ninja.scan.drive.DriveBackup
import com.ninja.scan.drive.DriveFile
import com.ninja.scan.drive.DriveManifest
import com.ninja.scan.drive.DriveRestClient
import com.ninja.scan.util.CardMatcher
import com.ninja.scan.util.CardParser
import com.ninja.scan.util.FollowUpDates
import com.ninja.scan.util.EditPage
import com.ninja.scan.util.DocxWriter
import com.ninja.scan.util.ImageOptimizer
import com.ninja.scan.util.JpegPdfWriter
import com.ninja.scan.util.OcrLayout
import com.ninja.scan.util.PageRanges
import com.ninja.scan.util.SmartFolders
import com.ninja.scan.util.CompressedPdf
import com.ninja.scan.util.CompressionPlanner
import com.ninja.scan.util.PageMark
import com.ninja.scan.util.ParsedReceipt
import com.ninja.scan.util.ReceiptParser
import com.ninja.scan.util.XlsxCell
import com.ninja.scan.util.PageMarkRenderer
import com.ninja.scan.util.PdfEditor
import com.ninja.scan.util.TrashPolicy
import com.ninja.scan.util.VcardWriter
import com.ninja.scan.util.XlsxWriter
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScanRepository(
    private val context: Context,
    private val dao: ScanDao,
    private val cardDao: BusinessCardDao,
    private val tagDao: TagDao,
    private val scanTagDao: ScanTagDao,
) {

    private companion object {
        const val TAG = "ScanRepository"
        const val OCR_RENDER_DIMENSION_PX = 1600
        const val ORIGINAL_MAX_DIMENSION_PX = 4096
        const val ORIGINAL_JPEG_QUALITY = 92
        const val SIGNED_PAGE_DIMENSION_PX = 2480
        val RECEIPT_COLUMNS = listOf("Date", "Merchant", "Currency", "Tax", "Total", "Document")
        val CARD_COLUMNS = listOf(
            "Name", "Company", "Job Title", "Phone", "Email", "Website",
            "Address", "Notes", "Tags", "Met at", "Follow-up",
        )

        fun pageFileName(index: Int): String =
            "page-%03d.jpg".format(Locale.US, index + 1)
    }

    val scans: Flow<List<ScanDocument>> = dao.observeAll()

    /** Scans in the recycle bin, most recently deleted first. */
    val trashedScans: Flow<List<ScanDocument>> = dao.observeTrashed()

    fun search(query: String): Flow<List<ScanDocument>> = dao.search(query)

    suspend fun getPendingBackup(): List<ScanDocument> = dao.getPendingBackup()

    suspend fun markBackedUp(scanId: Long, driveFileId: String) =
        dao.setDriveFileId(scanId, driveFileId)

    suspend fun getBackedUpScans(): List<ScanDocument> = dao.getBackedUp()

    suspend fun getDriveFileIds(): List<String> = dao.getDriveFileIds()

    suspend fun getAllCards(): List<BusinessCard> = cardDao.getAll()

    suspend fun getPendingPhotoBackup(): List<BusinessCard> = cardDao.getPendingPhotoBackup()

    suspend fun markCardPhotoBackedUp(cardId: Long, driveFileId: String) =
        cardDao.setPhotoDriveFileId(cardId, driveFileId)

    val tags: Flow<List<Tag>> = tagDao.observeAll()

    suspend fun getTags(): List<Tag> = tagDao.getAll()

    suspend fun createTag(title: String, description: String, color: String): Tag {
        val id = tagDao.insert(Tag(title = title.trim(), description = description.trim(), color = color))
        enqueueBackupIfEnabled()
        return Tag(id, title.trim(), description.trim(), color)
    }

    suspend fun updateTag(tag: Tag) {
        tagDao.update(tag)
        enqueueBackupIfEnabled()
    }

    suspend fun deleteTag(tagId: Long) {
        tagDao.delete(tagId)
        enqueueBackupIfEnabled()
    }

    suspend fun getCardTags(cardId: Long): List<Tag> = tagDao.getTagsForCard(cardId)

    /** Matches the "+ Tag" popup's tap-to-toggle UX directly. */
    suspend fun toggleCardTag(cardId: Long, tagId: Long, currentlyApplied: Boolean) {
        if (currentlyApplied) tagDao.removeCardTag(cardId, tagId) else tagDao.addCardTag(CardTagCrossRef(cardId, tagId))
        enqueueBackupIfEnabled()
    }

    suspend fun getCardTagsByCard(): Map<Long, List<Tag>> =
        tagDao.getAllCardTagRows().groupBy({ it.cardId }, { Tag(it.tagId, it.title, "", it.color) })

    /**
     * Downloads one backed-up PDF into the library. Metadata comes from the
     * manifest [entry] when available; otherwise the filename and Drive
     * timestamp are used and OCR is re-run on-device. Returns true when a
     * scan row was inserted.
     */
    internal suspend fun restoreScanFromDrive(
        drive: DriveRestClient,
        file: DriveFile,
        entry: DriveManifest.ScanEntry?,
        localKey: ByteArray?,
        catalogTags: List<DriveManifest.TagEntry> = emptyList(),
        tagCache: MutableMap<String, DocumentTag> = mutableMapOf(),
    ): Boolean = withContext(Dispatchers.IO) {
        // Deterministic name: a retried restore simply overwrites a partial
        // download instead of duplicating it.
        val pdf = File(scansDir, "restored_${file.id}.pdf")
        drive.downloadTo(file.id, pdf)
        if (BackupCrypto.fileIsEncrypted(pdf)) {
            val key = localKey ?: run { pdf.delete(); return@withContext false }
            val decrypted = File(scansDir, "restored_${file.id}.decrypting.pdf")
            BackupCrypto.decryptFile(pdf, decrypted, key)
            decrypted.copyTo(pdf, overwrite = true)
            decrypted.delete()
        }
        if (PdfEditor.pageCount(pdf) == 0) {
            pdf.delete()
            return@withContext false
        }
        val thumb = File(scansDir, "restored_${file.id}.thumb.jpg")
        val hasThumb = PdfEditor.writeThumbnail(pdf, thumb)
        val scan = ScanDocument(
            title = entry?.title?.takeIf { it.isNotBlank() }
                ?: file.name.removeSuffix(".pdf"),
            createdAt = entry?.createdAt?.takeIf { it > 0 } ?: file.modifiedTime,
            pageCount = PdfEditor.pageCount(pdf).coerceAtLeast(1),
            pdfPath = pdf.absolutePath,
            thumbnailPath = if (hasThumb) thumb.absolutePath else null,
            sizeBytes = pdf.length(),
            ocrText = entry?.ocrText?.takeIf { it.isNotBlank() }
                ?: recognizeTextFromPdf(pdf),
            driveFileId = file.id,
            watermark = if (entry?.watermarkBaked == true) null else entry?.watermark,
            originalsDir = null,
            isIdCard = entry?.isIdCard ?: false,
            receiptMerchant = entry?.receiptMerchant,
            receiptDate = entry?.receiptDate,
            receiptTotalCents = entry?.receiptTotalCents,
            receiptTaxCents = entry?.receiptTaxCents,
            receiptCurrency = entry?.receiptCurrency,
        )
        val newId = dao.insert(scan)
        for (title in entry?.tagTitles.orEmpty()) {
            val tag = resolveScanTag(title, catalogTags, tagCache)
            scanTagDao.addScanTag(ScanTagCrossRef(newId, tag.id))
        }
        true
    }

    /**
     * Re-applies manifest metadata to an already-restored scan whose earlier
     * restore may have run without a readable manifest, losing the fields
     * only the manifest carries (tags, ID-card flag, watermark) to fallbacks.
     * Fill-only: it never overwrites a value the user may have since set
     * locally, so re-running restore can heal but not clobber.
     */
    internal suspend fun adoptManifestMetadata(
        driveFileId: String,
        entry: DriveManifest.ScanEntry,
        catalogTags: List<DriveManifest.TagEntry> = emptyList(),
        tagCache: MutableMap<String, DocumentTag> = mutableMapOf(),
    ) = withContext(Dispatchers.IO) {
        val scan = dao.getByDriveFileId(driveFileId) ?: return@withContext
        val updated = scan.copy(
            isIdCard = scan.isIdCard || entry.isIdCard,
            watermark = scan.watermark
                ?: entry.watermark.takeIf { !entry.watermarkBaked },
            receiptMerchant = scan.receiptMerchant ?: entry.receiptMerchant,
            receiptDate = scan.receiptDate ?: entry.receiptDate,
            receiptTotalCents = scan.receiptTotalCents ?: entry.receiptTotalCents,
            receiptTaxCents = scan.receiptTaxCents ?: entry.receiptTaxCents,
            receiptCurrency = scan.receiptCurrency ?: entry.receiptCurrency,
        )
        if (updated != scan) dao.update(updated)
        // Fill-only, mirroring the scalar fields above: only seed tags from
        // the manifest if this scan doesn't have any locally yet.
        if (scanTagDao.getTagsForScan(scan.id).isEmpty()) {
            for (title in entry.tagTitles) {
                val tag = resolveScanTag(title, catalogTags, tagCache)
                scanTagDao.addScanTag(ScanTagCrossRef(scan.id, tag.id))
            }
        }
    }

    /** Downloads and decrypts (if needed) a card photo by Drive file id into [cardsDir]; null on any failure. */
    private fun downloadCardPhoto(
        drive: DriveRestClient,
        fileId: String,
        cardsDir: File,
        localKey: ByteArray?,
    ): String? = runCatching {
        val target = File(cardsDir, "restored_$fileId.jpg")
        drive.downloadTo(fileId, target)
        if (BackupCrypto.fileIsEncrypted(target)) {
            val photoKey = localKey ?: error("photo is encrypted but no backup key is set up")
            val decrypted = File(cardsDir, "restored_$fileId.decrypting.jpg")
            BackupCrypto.decryptFile(target, decrypted, photoKey)
            decrypted.copyTo(target, overwrite = true)
            decrypted.delete()
        }
        target.absolutePath
    }.getOrNull() // download/decrypt failure: skip the photo, keep the card record

    /**
     * Ensures every tag in the manifest's Business Card tag catalog exists
     * locally, including ones not currently applied to any card. Without
     * this, a tag created but not yet applied to anything is silently
     * dropped on restore: [restoreCards]'s resolveTag is only ever invoked
     * for a title some card entry actually references, so an orphan
     * catalog entry never gets a matching local row. Local color/description
     * wins when a same-titled tag already exists.
     */
    internal suspend fun seedCardTagCatalog(catalogTags: List<DriveManifest.TagEntry>) = withContext(Dispatchers.IO) {
        val existingTitles = tagDao.getAll().mapTo(mutableSetOf()) { it.title.lowercase() }
        for (entry in catalogTags) {
            if (existingTitles.add(entry.title.lowercase())) {
                tagDao.insert(Tag(title = entry.title, description = entry.description, color = entry.color))
            }
        }
    }

    /**
     * Inserts manifest cards not already in the library, downloading each
     * card's backed-up photo (if any) alongside its text fields. A manifest
     * entry that matches an existing local card missing its photo (e.g. a
     * prior restore's photo download/decrypt failed) is healed in place
     * instead of skipped — mirrors adoptManifestMetadata's fill-only healing
     * for scans, which cards never had before. Returns the count of cards
     * newly inserted.
     */
    internal suspend fun restoreCards(
        drive: DriveRestClient,
        entries: List<DriveManifest.CardEntry>,
        catalogTags: List<DriveManifest.TagEntry> = emptyList(),
        localKey: ByteArray? = null,
    ): Int = withContext(Dispatchers.IO) {
        val existingByKey = cardDao.getAll()
            .associateBy { listOf(it.name, it.phone, it.email, it.createdAt.toString()) }
        val cardsDir = File(context.filesDir, "cards").apply { mkdirs() }
        // Local color wins: the catalog only seeds a tag when no local tag with
        // that title (case-insensitively) exists yet.
        val tagsByTitle = tagDao.getAll()
            .associateByTo(mutableMapOf()) { it.title.lowercase() }
        suspend fun resolveTag(title: String): Tag {
            tagsByTitle[title.lowercase()]?.let { return it }
            val catalogEntry = catalogTags.find { it.title.equals(title, ignoreCase = true) }
            val id = tagDao.insert(
                Tag(
                    title = title,
                    description = catalogEntry?.description.orEmpty(),
                    color = catalogEntry?.color ?: "#9E9E9E",
                )
            )
            val tag = Tag(id, title, catalogEntry?.description.orEmpty(), catalogEntry?.color ?: "#9E9E9E")
            tagsByTitle[title.lowercase()] = tag
            return tag
        }
        var restored = 0
        for (entry in entries) {
            val card = entry.card
            val key = listOf(card.name, card.phone, card.email, card.createdAt.toString())
            val existingCard = existingByKey[key]
            if (existingCard != null) {
                if (existingCard.thumbnailPath == null && card.photoDriveFileId != null) {
                    runCatching {
                        downloadCardPhoto(drive, card.photoDriveFileId, cardsDir, localKey)?.let { path ->
                            cardDao.update(
                                existingCard.copy(thumbnailPath = path, photoDriveFileId = card.photoDriveFileId)
                            )
                        }
                    }.onFailure { Log.w(TAG, "Photo heal failed for card key $key", it) }
                }
                // Fill-only, mirroring the photo heal above: only seed tags
                // from the manifest if this card doesn't have any locally
                // yet, so a partial/stale local row (e.g. one that came back
                // without its tags) can self-heal without clobbering tags
                // the user may have since applied by hand.
                if (entry.tagTitles.isNotEmpty() && tagDao.getTagsForCard(existingCard.id).isEmpty()) {
                    runCatching {
                        for (tagTitle in entry.tagTitles) {
                            val tag = resolveTag(tagTitle)
                            tagDao.addCardTag(CardTagCrossRef(existingCard.id, tag.id))
                        }
                    }.onFailure { Log.w(TAG, "Tag heal failed for card key $key", it) }
                }
                continue
            }
            // One bad entry (a stray insert/tag-linking failure) must not
            // abort every remaining card — each is restored independently,
            // mirroring how the scan-restore loop isolates per-file failures.
            try {
                val thumbnailPath = card.photoDriveFileId?.let { fileId ->
                    downloadCardPhoto(drive, fileId, cardsDir, localKey)
                }
                val newId = cardDao.insert(card.copy(id = 0, thumbnailPath = thumbnailPath))
                CardReminders.sync(context, card.copy(id = newId))
                for (tagTitle in entry.tagTitles) {
                    val tag = resolveTag(tagTitle)
                    tagDao.addCardTag(CardTagCrossRef(newId, tag.id))
                }
                restored++
            } catch (e: Exception) {
                Log.w(TAG, "Card restore failed for key $key", e)
            }
        }
        restored
    }

    suspend fun getScan(id: Long): ScanDocument? = dao.getById(id)

    val documentTags: Flow<List<DocumentTag>> = scanTagDao.observeAll()

    suspend fun getDocumentTags(): List<DocumentTag> = scanTagDao.getAll()

    suspend fun createDocumentTag(title: String, description: String, color: String): DocumentTag {
        val id = scanTagDao.insert(
            DocumentTag(title = title.trim(), description = description.trim(), color = color)
        )
        enqueueBackupIfEnabled()
        return DocumentTag(id, title.trim(), description.trim(), color)
    }

    /** The folder (tag) called [title], matched case-insensitively, created if there isn't one. */
    suspend fun findOrCreateDocumentTag(title: String): DocumentTag {
        val clean = title.trim()
        val tags = scanTagDao.getAll()
        tags.firstOrNull { it.title.equals(clean, ignoreCase = true) }?.let { return it }
        return createDocumentTag(clean, "", FolderColors.next(tags.size))
    }

    /** Which untagged documents could be filed under which folder, without changing anything. */
    suspend fun previewSmartFolders(): Map<String, List<Long>> = withContext(Dispatchers.IO) {
        val tagged = scanTagDao.getAllScanTagRows().mapTo(HashSet()) { it.scanId }
        SmartFolders.plan(
            dao.getAllActive().map { SmartFolders.Candidate(it.id, it.ocrText, it.id in tagged) }
        )
    }

    /** Files the documents of [plan] under their folders; returns how many were filed. */
    suspend fun applySmartFolders(plan: Map<String, List<Long>>): Int = withContext(Dispatchers.IO) {
        var filed = 0
        for ((type, scanIds) in plan) {
            val tag = findOrCreateDocumentTag(type)
            for (scanId in scanIds) {
                scanTagDao.addScanTag(ScanTagCrossRef(scanId, tag.id))
                filed++
            }
        }
        if (filed > 0) enqueueBackupIfEnabled()
        filed
    }

    suspend fun updateDocumentTag(tag: DocumentTag) {
        scanTagDao.update(tag)
        enqueueBackupIfEnabled()
    }

    suspend fun deleteDocumentTag(tagId: Long) {
        scanTagDao.delete(tagId)
        enqueueBackupIfEnabled()
    }

    suspend fun getScanTags(scanId: Long): List<DocumentTag> = scanTagDao.getTagsForScan(scanId)

    /** Matches Cards' "+ Tag" tap-to-toggle UX directly. */
    suspend fun toggleScanTag(scanId: Long, tagId: Long, currentlyApplied: Boolean) {
        if (currentlyApplied) scanTagDao.removeScanTag(scanId, tagId)
        else scanTagDao.addScanTag(ScanTagCrossRef(scanId, tagId))
        enqueueBackupIfEnabled()
    }

    /** Reactive scanId -> tags map, so the Documents list's tag filter/chips stay live. */
    val scanTagsByScan: Flow<Map<Long, List<DocumentTag>>> = scanTagDao.observeAllScanTagRows()
        .map { rows -> rows.groupBy({ it.scanId }, { DocumentTag(it.tagId, it.title, "", it.color) }) }

    /**
     * Document-tag counterpart of [seedCardTagCatalog] — ensures every tag in
     * the manifest's Documents tag catalog exists locally, including ones not
     * currently applied to any scan, which [resolveScanTag] alone would never
     * create since it only runs for titles a scan entry actually references.
     */
    internal suspend fun seedDocumentTagCatalog(catalogTags: List<DriveManifest.TagEntry>) = withContext(Dispatchers.IO) {
        val existingTitles = scanTagDao.getAll().mapTo(mutableSetOf()) { it.title.lowercase() }
        for (entry in catalogTags) {
            if (existingTitles.add(entry.title.lowercase())) {
                scanTagDao.insert(DocumentTag(title = entry.title, description = entry.description, color = entry.color))
            }
        }
    }

    /**
     * Resolve-or-create a document tag by title, seeding color/description
     * from the manifest catalog entry when it's new — mirrors restoreCards'
     * resolveTag, but against the separate document-tag catalog. [cache] is
     * shared across every scan restored in one run so the same title only
     * gets looked up/created once, lazily seeded from the DB on first use.
     */
    private suspend fun resolveScanTag(
        title: String,
        catalogTags: List<DriveManifest.TagEntry>,
        cache: MutableMap<String, DocumentTag>,
    ): DocumentTag {
        if (cache.isEmpty()) {
            scanTagDao.getAll().forEach { cache[it.title.lowercase()] = it }
        }
        cache[title.lowercase()]?.let { return it }
        val catalogEntry = catalogTags.find { it.title.equals(title, ignoreCase = true) }
        val id = scanTagDao.insert(
            DocumentTag(
                title = title,
                description = catalogEntry?.description.orEmpty(),
                color = catalogEntry?.color ?: "#9E9E9E",
            )
        )
        val tag = DocumentTag(id, title, catalogEntry?.description.orEmpty(), catalogEntry?.color ?: "#9E9E9E")
        cache[title.lowercase()] = tag
        return tag
    }

    private fun enqueueBackupIfEnabled() {
        if (DriveBackup.isEnabled(context)) DriveBackup.enqueue(context)
    }

    /**
     * Updates the on-the-fly watermark text without touching the stored PDF
     * (it is stamped in at render/share/export time, per [applyPageEdits]).
     */
    suspend fun updateWatermark(scan: ScanDocument, watermark: String?): ScanDocument =
        withContext(Dispatchers.IO) {
            val cleaned = watermark?.trim()?.takeIf { it.isNotEmpty() }
            // The Drive copy is the clean PDF, so a watermark change only
            // needs a manifest refresh — the uploaded file stays valid.
            val updated = scan.copy(watermark = cleaned)
            dao.update(updated)
            if (cleaned != scan.watermark) enqueueBackupIfEnabled()
            updated
        }

    /**
     * Replaces a scan's PDF with a rebuilt version from the editor: pages
     * reordered/rotated/removed/added. The watermark is NOT baked into the
     * stored PDF — it is saved on the scan and stamped on the fly when the
     * document is viewed, shared, exported, or uploaded, so it stays
     * editable and removable. Refreshes the thumbnail and OCR text, and
     * clears the Drive file id so the next backup uploads the new version.
     */
    suspend fun applyPageEdits(
        scanId: Long,
        pages: List<EditPage>,
        watermark: String?,
    ): ScanDocument = withContext(Dispatchers.IO) {
        val scan = requireNotNull(dao.getById(scanId)) { "Scan not found" }
        require(pages.isNotEmpty()) { "Document must keep at least one page" }
        val cleanedWatermark = watermark?.trim()?.takeIf { it.isNotEmpty() }

        val source = File(scan.pdfPath)
        val pagesChanged =
            pages != List(PdfEditor.pageCount(source)) { EditPage.FromPdf(it) }

        var pageCount = scan.pageCount
        var ocrText = scan.ocrText
        var thumbnailPath = scan.thumbnailPath
        var originalsDirPath = scan.originalsDir
        if (pagesChanged) {
            val oldOriginals = scan.originalsDir?.let(::File)?.takeIf { it.isDirectory }

            // Prefer the untouched full-resolution originals as page sources
            // so repeated edits don't degrade quality.
            val effectivePages = pages.map { page ->
                if (page is EditPage.FromPdf) {
                    val original = oldOriginals
                        ?.let { File(it, pageFileName(page.index)) }
                        ?.takeIf { it.exists() }
                    if (original != null) {
                        EditPage.FromImage(Uri.fromFile(original), page.rotation)
                    } else {
                        page
                    }
                } else {
                    page
                }
            }

            val rebuilt = File(scansDir, "${source.nameWithoutExtension}.rebuild.pdf")
            pageCount = PdfEditor.rebuildPdf(context, source, effectivePages, null, rebuilt)
            check(pageCount > 0) { "Could not rebuild the document" }

            // Regenerate the originals to mirror the new page composition
            // before swapping the PDF (sources reference the old files).
            val newOriginals = rebuildOriginals(pages, oldOriginals, source)

            if (!rebuilt.renameTo(source)) {
                rebuilt.copyTo(source, overwrite = true)
                rebuilt.delete()
            }
            if (newOriginals != null) {
                oldOriginals?.deleteRecursively()
                val finalDir = File(scansDir, "originals/${source.nameWithoutExtension}")
                finalDir.deleteRecursively()
                originalsDirPath =
                    if (newOriginals.renameTo(finalDir)) finalDir.absolutePath
                    else newOriginals.absolutePath
            }

            val thumbPath = scan.thumbnailPath
                ?: File(scansDir, "${source.nameWithoutExtension}.thumb.jpg").absolutePath
            if (PdfEditor.writeThumbnail(source, File(thumbPath))) thumbnailPath = thumbPath
            ocrText = recognizeTextFromPdf(source)
        }

        // Only content changes invalidate the Drive copy (the clean PDF is
        // what's uploaded); a watermark-only change just refreshes the
        // manifest. The replaced Drive file is deleted on the next backup.
        if (pagesChanged) scan.driveFileId?.let { DriveBackup.addStaleFileId(context, it) }
        val updated = scan.copy(
            pageCount = pageCount,
            sizeBytes = source.length(),
            thumbnailPath = thumbnailPath,
            ocrText = ocrText,
            watermark = cleanedWatermark,
            originalsDir = originalsDirPath,
            driveFileId = if (pagesChanged) null else scan.driveFileId,
        )
        dao.update(updated)
        if (pagesChanged || cleanedWatermark != scan.watermark) enqueueBackupIfEnabled()
        updated
    }

    /**
     * Writes a fresh originals directory matching the edited page order.
     * Unrotated pages are copied byte-for-byte; rotated or missing sources
     * are re-encoded at high resolution.
     */
    private fun rebuildOriginals(
        pages: List<EditPage>,
        oldOriginals: File?,
        sourcePdf: File,
    ): File? = runCatching {
        val newDir = File(scansDir, "originals/${sourcePdf.nameWithoutExtension}.new")
        newDir.deleteRecursively()
        newDir.mkdirs()
        pages.forEachIndexed { index, page ->
            val target = File(newDir, pageFileName(index))
            runCatching {
                when (page) {
                    is EditPage.FromPdf -> {
                        val original = oldOriginals
                            ?.let { File(it, pageFileName(page.index)) }
                            ?.takeIf { it.exists() }
                        when {
                            original != null && page.rotation % 360 == 0 ->
                                original.copyTo(target, overwrite = true)
                            original != null ->
                                writeRotatedJpeg(Uri.fromFile(original), page.rotation, target)
                            else -> {
                                val bitmap = PdfEditor.renderPageFromFile(
                                    sourcePdf, page.index, ORIGINAL_MAX_DIMENSION_PX,
                                    page.rotation,
                                )
                                if (bitmap != null) {
                                    FileOutputStream(target).use {
                                        bitmap.compress(
                                            Bitmap.CompressFormat.JPEG,
                                            ORIGINAL_JPEG_QUALITY, it,
                                        )
                                    }
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                    is EditPage.FromImage -> {
                        if (page.rotation % 360 == 0) {
                            context.contentResolver.openInputStream(page.uri)?.use { input ->
                                target.outputStream().use { input.copyTo(it) }
                            }
                        } else {
                            writeRotatedJpeg(page.uri, page.rotation, target)
                        }
                    }
                }
            }
        }
        newDir
    }.getOrNull()

    private fun writeRotatedJpeg(uri: Uri, rotation: Int, target: File) {
        val bitmap = ImageOptimizer.decodeImage(context, uri, ORIGINAL_MAX_DIMENSION_PX) ?: return
        val rotated = PdfEditor.rotate(bitmap, rotation)
        FileOutputStream(target).use {
            rotated.compress(Bitmap.CompressFormat.JPEG, ORIGINAL_JPEG_QUALITY, it)
        }
        rotated.recycle()
    }

    private val shareDir: File
        get() = File(context.cacheDir, "share").apply { mkdirs() }

    private fun shareBaseName(scan: ScanDocument): String {
        val sanitized =
            scan.title.replace(Regex("[^A-Za-z0-9 ._-]"), "_").ifBlank { "scan-${scan.id}" }
        return "$sanitized-scan-with-Ninja-Scan-App"
    }

    /** PDF shares/exports are branded as a filename prefix instead of a suffix. */
    private fun pdfShareBaseName(scan: ScanDocument): String {
        val sanitized =
            scan.title.replace(Regex("[^A-Za-z0-9 ._-]"), "_").ifBlank { "scan-${scan.id}" }
        return "By-Ninja-Scan-App-$sanitized"
    }

    /**
     * Returns the PDF to hand to other apps: a named copy of the stored file
     * (watermarked when set) so shared/exported files carry a recognizable
     * name instead of the internal storage filename.
     */
    suspend fun preparePdfForSharing(scan: ScanDocument): File = withContext(Dispatchers.IO) {
        val source = File(scan.pdfPath)
        val target = File(shareDir, "${pdfShareBaseName(scan)}.pdf")
        val watermark = scan.watermark?.takeIf { it.isNotBlank() }
        if (watermark != null) {
            check(
                PdfEditor.writeWatermarkedCopy(context, source, watermark, target, scan.isIdCard) > 0
            ) { "Could not prepare the document" }
        } else {
            source.copyTo(target, overwrite = true)
        }
        target
    }

    /**
     * Builds an AES-256 password-protected copy of the scan (watermarked if
     * set) for sharing. Pages are re-rendered from the stored PDF, so this
     * works for scanned, imported and edited documents alike.
     */
    suspend fun preparePasswordProtectedPdf(scan: ScanDocument, password: String): File =
        withContext(Dispatchers.IO) {
            val source = File(scan.pdfPath)
            val target = File(shareDir, "${pdfShareBaseName(scan)}-protected.pdf")
            val pages = List(PdfEditor.pageCount(source)) { EditPage.FromPdf(it) }
            check(
                PdfEditor.rebuildPdf(
                    context, source, pages, scan.watermark, target, scan.isIdCard, password,
                ) > 0
            ) { "Could not prepare the document" }
            target
        }

    /**
     * Builds a copy of the scan (watermarked if set) shrunk to fit under
     * [targetBytes], for upload portals with size limits. Walks
     * [CompressionPlanner.steps] from gentlest to harshest, re-rendering the
     * pages at each step, and keeps the first result that fits; when even the
     * harshest step is too big it returns that smallest result with
     * `reachedTarget = false`. A document already under the limit is shared
     * as-is rather than being degraded for nothing.
     */
    suspend fun prepareCompressedPdf(scan: ScanDocument, targetBytes: Long): CompressedPdf =
        withContext(Dispatchers.IO) {
            val source = File(scan.pdfPath)
            val target = File(shareDir, "${pdfShareBaseName(scan)}-small.pdf")
            val watermark = scan.watermark?.takeIf { it.isNotBlank() }
            val pageCount = PdfEditor.pageCount(source)
            require(pageCount > 0) { "Could not read the document" }

            if (source.length() <= targetBytes && watermark == null) {
                source.copyTo(target, overwrite = true)
                return@withContext CompressedPdf(target, target.length(), true)
            }

            var best: CompressedPdf? = null
            for (step in CompressionPlanner.steps) {
                val attempt = File(shareDir, "${target.nameWithoutExtension}.attempt.pdf")
                val writer = JpegPdfWriter(attempt)
                var total = 0L
                var aborted = false
                for (index in 0 until pageCount) {
                    var bitmap = PdfEditor.renderPageFromFile(source, index, step.maxDimensionPx, 0)
                        ?: continue
                    if (watermark != null) {
                        if (!bitmap.isMutable) {
                            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                            bitmap.recycle()
                            bitmap = copy
                        }
                        PdfEditor.applyWatermark(bitmap, watermark, scan.isIdCard)
                    }
                    val jpeg = ImageOptimizer.toJpeg(bitmap, step.jpegQuality)
                    writer.addPage(jpeg, bitmap.width, bitmap.height)
                    bitmap.recycle()
                    total += jpeg.size
                    // The image data alone already exceeds the limit: this
                    // step can't fit, so don't waste time on the other pages
                    // unless this is the last resort.
                    if (total > targetBytes && step != CompressionPlanner.steps.last()) {
                        aborted = true
                        break
                    }
                }
                writer.finish()
                if (aborted) {
                    attempt.delete()
                    continue
                }
                val size = attempt.length()
                if (size <= targetBytes || step == CompressionPlanner.steps.last()) {
                    attempt.copyTo(target, overwrite = true)
                    attempt.delete()
                    best = CompressedPdf(target, target.length(), size <= targetBytes)
                    break
                }
                attempt.delete()
            }
            checkNotNull(best) { "Could not shrink the document" }
        }

    /**
     * The receipt fields for [scan]: whatever the user saved, with any missing
     * piece filled in by reading the recognized text.
     */
    fun resolveReceipt(scan: ScanDocument): ParsedReceipt {
        val parsed = ReceiptParser.parse(scan.ocrText)
        return ParsedReceipt(
            merchant = scan.receiptMerchant ?: parsed.merchant,
            dateMillis = scan.receiptDate ?: parsed.dateMillis,
            totalCents = scan.receiptTotalCents ?: parsed.totalCents,
            taxCents = scan.receiptTaxCents ?: parsed.taxCents,
            currency = scan.receiptCurrency ?: parsed.currency,
        )
    }

    /** Saves receipt fields the user confirmed or corrected. */
    suspend fun saveReceiptDetails(scan: ScanDocument, receipt: ParsedReceipt): ScanDocument =
        withContext(Dispatchers.IO) {
            val updated = scan.copy(
                receiptMerchant = receipt.merchant?.trim()?.takeIf { it.isNotEmpty() },
                receiptDate = receipt.dateMillis,
                receiptTotalCents = receipt.totalCents,
                receiptTaxCents = receipt.taxCents,
                receiptCurrency = receipt.currency?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() },
            )
            dao.update(updated)
            enqueueBackupIfEnabled()
            updated
        }

    /**
     * Writes one spreadsheet row per scan (oldest receipt first): date,
     * merchant, currency, tax, total and the document title. Amounts are real
     * numbers so Excel and Sheets can sum them.
     */
    suspend fun exportReceiptsXlsx(scans: List<ScanDocument>, destination: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val rows = scans.map { scan -> scan to resolveReceipt(scan) }
                    .sortedBy { (scan, receipt) -> receipt.dateMillis ?: scan.createdAt }
                    .map { (scan, receipt) ->
                        listOf(
                            XlsxCell.Text(
                                ReceiptParser.formatDate(receipt.dateMillis ?: scan.createdAt)
                            ),
                            XlsxCell.Text(receipt.merchant.orEmpty()),
                            XlsxCell.Text(receipt.currency.orEmpty()),
                            XlsxCell.Num(receipt.taxCents?.let(ReceiptParser::formatCents).orEmpty()),
                            XlsxCell.Num(receipt.totalCents?.let(ReceiptParser::formatCents).orEmpty()),
                            XlsxCell.Text(scan.title),
                        )
                    }
                val header = RECEIPT_COLUMNS.map { XlsxCell.Text(it) }
                context.contentResolver.openOutputStream(destination)?.use { output ->
                    XlsxWriter.writeCells(output, "Receipts", listOf(header) + rows)
                } != null
            }.getOrDefault(false)
        }

    /** Writes the scan's recognized (OCR) text to a named .txt file for sharing. */
    suspend fun prepareTextFile(scan: ScanDocument): File = withContext(Dispatchers.IO) {
        val target = File(shareDir, "${shareBaseName(scan)}.txt")
        target.writeText(scan.ocrText.trim(), Charsets.UTF_8)
        target
    }

    /** Writes the scan's recognized (OCR) text to a named Word (.docx) file for sharing. */
    suspend fun prepareDocx(scan: ScanDocument): File = withContext(Dispatchers.IO) {
        val target = File(shareDir, "${shareBaseName(scan)}.docx")
        target.outputStream().use { DocxWriter.write(it, scan.title, scan.ocrText.trim()) }
        target
    }

    /** Renders the scan's pages (watermarked if set) as shareable JPEGs. */
    suspend fun preparePageImages(scan: ScanDocument): List<File> =
        withContext(Dispatchers.IO) {
            PdfEditor.renderPagesAsJpegs(
                File(scan.pdfPath),
                scan.watermark,
                shareDir,
                shareBaseName(scan),
                isIdCard = scan.isIdCard,
            )
        }

    /** Builds a single PDF from just the given (0-based) page indices, in order. */
    suspend fun preparePagesPdf(scan: ScanDocument, pageIndices: List<Int>): File =
        withContext(Dispatchers.IO) {
            val source = File(scan.pdfPath)
            val target = File(shareDir, "${pdfShareBaseName(scan)}-selected.pdf")
            val pages = pageIndices.map { EditPage.FromPdf(it) }
            check(
                PdfEditor.rebuildPdf(context, source, pages, scan.watermark, target, scan.isIdCard) > 0
            ) { "Could not prepare the document" }
            target
        }

    /** Renders just the given (0-based) page indices (watermarked if set) as shareable JPEGs. */
    suspend fun preparePageImages(scan: ScanDocument, pageIndices: List<Int>): List<File> =
        withContext(Dispatchers.IO) {
            PdfEditor.renderPagesAsJpegs(
                File(scan.pdfPath),
                scan.watermark,
                shareDir,
                shareBaseName(scan),
                pageIndices,
                scan.isIdCard,
            )
        }

    /**
     * Saves the scan's pages (watermarked if set) as JPEGs into the device's
     * Pictures/Ninja Scan gallery folder. Returns how many pages were saved.
     */
    suspend fun saveImagesToDevice(scan: ScanDocument): Int = withContext(Dispatchers.IO) {
        preparePageImages(scan).count { file ->
            val uri = insertGalleryImage(file) ?: return@count false
            context.contentResolver.openOutputStream(uri)?.use { output ->
                file.inputStream().use { it.copyTo(output) }
            } != null
        }
    }

    /**
     * Below API 29 (scoped storage), writing to the public Pictures folder
     * needs WRITE_EXTERNAL_STORAGE and an explicit file path — a real but
     * vanishingly rare case, so we degrade to "nothing saved" rather than
     * build a runtime permission-request flow for it.
     */
    private fun insertGalleryImage(file: File): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/${DriveBackup.FOLDER_NAME}",
                )
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    DriveBackup.FOLDER_NAME,
                )
                dir.mkdirs()
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, File(dir, file.name).absolutePath)
            }
        }
        return context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    }

    /** Stitches all pages into one tall shareable JPEG ("long image"). */
    suspend fun prepareLongImage(scan: ScanDocument): File = withContext(Dispatchers.IO) {
        val target = File(shareDir, "${shareBaseName(scan)}-long.jpg")
        check(
            PdfEditor.writeLongImage(
                File(scan.pdfPath), scan.watermark, target, isIdCard = scan.isIdCard,
            ) > 0
        ) { "Could not prepare the document" }
        target
    }

    /** Stitches just the given (0-based) page indices into one tall shareable JPEG. */
    suspend fun preparePagesLongImage(scan: ScanDocument, pageIndices: List<Int>): File =
        withContext(Dispatchers.IO) {
            val target = File(shareDir, "${shareBaseName(scan)}-selected-long.jpg")
            check(
                PdfEditor.writeLongImage(
                    File(scan.pdfPath), scan.watermark, target, pageIndices, scan.isIdCard,
                ) > 0
            ) { "Could not prepare the document" }
            target
        }

    /** Exports every page as its own single-page PDF (watermarked if set). */
    suspend fun prepareSeparatePdfs(scan: ScanDocument): List<File> =
        withContext(Dispatchers.IO) {
            val source = File(scan.pdfPath)
            (0 until PdfEditor.pageCount(source)).mapNotNull { index ->
                val target = File(shareDir, "${pdfShareBaseName(scan)}-p${index + 1}.pdf")
                val pages = listOf<EditPage>(EditPage.FromPdf(index))
                if (PdfEditor.rebuildPdf(context, source, pages, scan.watermark, target, scan.isIdCard) > 0) {
                    target
                } else {
                    null
                }
            }
        }

    /** Exports just the given (0-based) page indices, each as its own single-page PDF. */
    suspend fun preparePagesSeparatePdfs(scan: ScanDocument, pageIndices: List<Int>): List<File> =
        withContext(Dispatchers.IO) {
            val source = File(scan.pdfPath)
            pageIndices.mapNotNull { index ->
                val target = File(shareDir, "${pdfShareBaseName(scan)}-p${index + 1}.pdf")
                val pages = listOf<EditPage>(EditPage.FromPdf(index))
                if (PdfEditor.rebuildPdf(context, source, pages, scan.watermark, target, scan.isIdCard) > 0) {
                    target
                } else {
                    null
                }
            }
        }

    // ---------------------------------------------------------------------
    // Business cards
    // ---------------------------------------------------------------------

    val cards: Flow<List<BusinessCard>> = cardDao.observeAll()

    /** OCRs a scanned card image and extracts contact fields, best-effort. */
    suspend fun parseCardImage(imageUri: Uri): BusinessCard = withContext(Dispatchers.IO) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val ocrLines = try {
            val result = recognizer.process(InputImage.fromFilePath(context, imageUri)).await()
            OcrLayout.buildOcrLines(result)
        } catch (e: Exception) {
            emptyList()
        } finally {
            recognizer.close()
        }
        val cardsDir = File(context.filesDir, "cards").apply { mkdirs() }
        val thumb = File(cardsDir, "card_${System.currentTimeMillis()}.jpg")
        val hasThumb = ImageOptimizer.writeCardPhoto(context, imageUri, thumb)
        CardParser.parse(ocrLines).copy(
            createdAt = System.currentTimeMillis(),
            thumbnailPath = if (hasThumb) thumb.absolutePath else null,
        )
    }

    suspend fun saveCard(card: BusinessCard): BusinessCard {
        val saved = if (card.id == 0L) {
            card.copy(id = cardDao.insert(card))
        } else {
            card.also { cardDao.update(it) }
        }
        CardReminders.sync(context, saved)
        enqueueBackupIfEnabled()
        return saved
    }

    /**
     * Saves a contact read from a QR code. When it is probably someone already
     * saved, that card is filled in instead of a second one being added.
     * Returns the saved card and whether it was merged into an existing one.
     */
    suspend fun saveScannedContact(contact: BusinessCard): Pair<BusinessCard, Boolean> {
        val now = System.currentTimeMillis()
        val existing = findDuplicateCard(contact)
        return if (existing != null) {
            saveCard(CardMatcher.merge(existing, contact)) to true
        } else {
            saveCard(contact.copy(id = 0, createdAt = now)) to false
        }
    }

    /** A saved card that is probably the same person as [card], or null. */
    suspend fun findDuplicateCard(card: BusinessCard): BusinessCard? = withContext(Dispatchers.IO) {
        CardMatcher.findDuplicate(card, cardDao.getAll())
    }

    suspend fun deleteCard(card: BusinessCard) {
        card.thumbnailPath?.let { File(it).delete() }
        card.photoDriveFileId?.let { DriveBackup.addStaleFileId(context, it) }
        cardDao.delete(card)
        CardReminders.cancel(context, card.id)
        enqueueBackupIfEnabled()
    }

    suspend fun deleteCards(cards: List<BusinessCard>) {
        if (cards.isEmpty()) return
        for (card in cards) {
            card.thumbnailPath?.let { File(it).delete() }
            card.photoDriveFileId?.let { DriveBackup.addStaleFileId(context, it) }
            cardDao.delete(card)
            CardReminders.cancel(context, card.id)
        }
        enqueueBackupIfEnabled() // one enqueue for the whole batch, not N
    }

    /** Writes all cards as CSV to a user-chosen SAF destination. */
    suspend fun exportCardsCsv(cards: List<BusinessCard>, destination: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val tagsByCard = getCardTagsByCard()
                context.contentResolver.openOutputStream(destination)?.use { output ->
                    output.write(buildCsv(cards, tagsByCard).toByteArray(Charsets.UTF_8))
                } != null
            }.getOrDefault(false)
        }

    /** Writes all cards as an Excel workbook to a SAF destination. */
    suspend fun exportCardsXlsx(cards: List<BusinessCard>, destination: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val tagsByCard = getCardTagsByCard()
                context.contentResolver.openOutputStream(destination)?.use { output ->
                    XlsxWriter.write(output, "Contacts", CARD_COLUMNS, cards.map { cardRow(it, tagsByCard) })
                } != null
            }.getOrDefault(false)
        }

    /**
     * Writes cards as a vCard (.vcf) file to a SAF destination. vCard imports
     * into phone Contacts, Google Contacts, Outlook and most CRMs.
     */
    suspend fun exportCardsVcf(cards: List<BusinessCard>, destination: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val tagsByCard = getCardTagsByCard()
                val contacts = cards.map { card ->
                    VcardWriter.Contact(
                        name = card.name, company = card.company, jobTitle = card.jobTitle,
                        phone = card.phone, email = card.email, website = card.website,
                        address = card.address,
                        notes = listOf(
                            card.notes,
                            card.metAt.takeIf { it.isNotBlank() }?.let { "Met at: $it" }.orEmpty(),
                        ).filter { it.isNotBlank() }.joinToString("\n"),
                        tags = tagsByCard[card.id].orEmpty().map { it.title },
                    )
                }
                context.contentResolver.openOutputStream(destination)?.use { output ->
                    output.write(VcardWriter.build(contacts).toByteArray(Charsets.UTF_8))
                } != null
            }.getOrDefault(false)
        }

    private fun buildCsv(cards: List<BusinessCard>, tagsByCard: Map<Long, List<Tag>>): String = buildString {
        fun quote(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
        append(CARD_COLUMNS.joinToString(",") { quote(it) }).append("\r\n")
        for (card in cards) {
            append(cardRow(card, tagsByCard).joinToString(",") { quote(it) }).append("\r\n")
        }
    }

    private fun cardRow(card: BusinessCard, tagsByCard: Map<Long, List<Tag>>): List<String> = listOf(
        card.name, card.company, card.jobTitle, card.phone,
        card.email, card.website, card.address, card.notes,
        tagsByCard[card.id].orEmpty().joinToString(", ") { it.title },
        card.metAt,
        card.followUpAt?.let { FollowUpDates.toLocalDate(it).toString() }.orEmpty(),
    )

    /** Re-runs on-device OCR over a rebuilt PDF, page by page. Best-effort. */
    private suspend fun recognizeTextFromPdf(pdf: File): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val texts = mutableListOf<String>()
            for (index in 0 until PdfEditor.pageCount(pdf)) {
                val bitmap =
                    PdfEditor.renderPageFromFile(pdf, index, OCR_RENDER_DIMENSION_PX, 0)
                        ?: continue
                runCatching {
                    recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text
                }.getOrNull()?.takeIf { it.isNotBlank() }?.let(texts::add)
                bitmap.recycle()
            }
            texts.joinToString("\n\n")
        } catch (e: Exception) {
            ""
        } finally {
            recognizer.close()
        }
    }

    private val scansDir: File
        get() = File(context.filesDir, "scans").apply { mkdirs() }

    /**
     * Persists a scanner result: builds a cloud-optimized PDF from the
     * full-resolution pages, writes a list thumbnail, and records the scan
     * in the library. Falls back to the scanner's own PDF if it is smaller
     * than the rebuilt one (e.g. single low-detail page).
     */
    suspend fun saveScan(result: GmsDocumentScanningResult): ScanDocument =
        withContext(Dispatchers.IO) {
            val timestamp = System.currentTimeMillis()
            val name = "Scan ${
                SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date(timestamp))
            }"
            val baseName = "scan_$timestamp"

            val pageUris = result.pages.orEmpty().map { it.imageUri }
            require(pageUris.isNotEmpty()) { "Scanner returned no pages" }

            val pdfFile = File(scansDir, "$baseName.pdf")
            val pageCount = ImageOptimizer.writeOptimizedPdf(context, pageUris, pdfFile)
            check(pageCount > 0) { "Could not decode any scanned page" }

            // The scanner also emits its own PDF; keep whichever is smaller.
            result.pdf?.uri?.let { scannerPdf ->
                val scannerSize = sizeOf(scannerPdf)
                if (scannerSize in 1 until pdfFile.length()) {
                    context.contentResolver.openInputStream(scannerPdf)?.use { input ->
                        pdfFile.outputStream().use { input.copyTo(it) }
                    }
                }
            }

            val thumbFile = File(scansDir, "$baseName.thumb.jpg")
            val hasThumb = ImageOptimizer.writeThumbnail(context, pageUris.first(), thumbFile)

            // Keep the untouched full-resolution captures so pages can be
            // re-enhanced or re-edited later without quality loss.
            val originalsDir = File(scansDir, "originals/$baseName").apply { mkdirs() }
            pageUris.forEachIndexed { index, uri ->
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        File(originalsDir, pageFileName(index)).outputStream()
                            .use { input.copyTo(it) }
                    }
                }
            }

            val scan = ScanDocument(
                title = name,
                createdAt = timestamp,
                pageCount = pageCount,
                pdfPath = pdfFile.absolutePath,
                thumbnailPath = if (hasThumb) thumbFile.absolutePath else null,
                sizeBytes = pdfFile.length(),
                ocrText = recognizeText(pageUris),
                originalsDir = originalsDir.absolutePath,
            )
            val saved = scan.copy(id = dao.insert(scan))
            enqueueBackupIfEnabled()
            saved
        }

    /**
     * Persists an ID card scan: front and back captures are composited onto
     * one printable A4 page (front on top, back below) instead of one PDF
     * page per side, matching how a physical ID copy is usually printed and
     * submitted. A single-sided capture (back cancelled) still saves fine.
     */
    suspend fun saveIdCardScan(result: GmsDocumentScanningResult): ScanDocument =
        withContext(Dispatchers.IO) {
            val timestamp = System.currentTimeMillis()
            val name = "ID card ${
                SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date(timestamp))
            }"
            val baseName = "idcard_$timestamp"

            val pageUris = result.pages.orEmpty().map { it.imageUri }
            require(pageUris.isNotEmpty()) { "Scanner returned no pages" }
            val frontUri = pageUris[0]
            val backUri = pageUris.getOrNull(1)

            val pdfFile = File(scansDir, "$baseName.pdf")
            val wrote = ImageOptimizer.writeIdCardPdf(context, frontUri, backUri, pdfFile)
            check(wrote) { "Could not decode the scanned ID card" }

            // From the actual composited page, not the raw front photo, so
            // the list preview shows the true rounded-corner card layout.
            val thumbFile = File(scansDir, "$baseName.thumb.jpg")
            val hasThumb = PdfEditor.writeThumbnail(pdfFile, thumbFile)

            // Keep the untouched front/back captures so they can be re-scanned
            // or re-composited later without quality loss.
            val originalsDir = File(scansDir, "originals/$baseName").apply { mkdirs() }
            pageUris.forEachIndexed { index, uri ->
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        File(originalsDir, pageFileName(index)).outputStream()
                            .use { input.copyTo(it) }
                    }
                }
            }

            val scan = ScanDocument(
                title = name,
                createdAt = timestamp,
                pageCount = 1,
                pdfPath = pdfFile.absolutePath,
                thumbnailPath = if (hasThumb) thumbFile.absolutePath else null,
                sizeBytes = pdfFile.length(),
                ocrText = recognizeText(pageUris),
                originalsDir = originalsDir.absolutePath,
                isIdCard = true,
            )
            val saved = scan.copy(id = dao.insert(scan))
            enqueueBackupIfEnabled()
            saved
        }

    /**
     * Composites [frontIndex]/[backIndex] of [scan] (a card's front and
     * back, scanned as separate pages) onto one ID-card-formatted page —
     * front on top, back below, each at true card size — and appends it as
     * a new final page of the SAME document, growing it from N to N+1
     * pages. The two source pages are left in place (non-destructive); use
     * the viewer's page-selection delete to remove them afterward if
     * desired. Reuses the exact append mechanism the "Add Scan" flow
     * already uses: existing pages plus one new image page, via
     * [applyPageEdits].
     *
     * Known cosmetic limitation: [ScanDocument.isIdCard] is a per-document
     * flag, so if [scan] has a watermark set, the appended card page gets
     * the normal full-page watermark rather than the two-region card
     * watermark treatment — not worth a per-page marker for this edge case.
     */
    suspend fun appendIdCardPage(scan: ScanDocument, frontIndex: Int, backIndex: Int): ScanDocument =
        withContext(Dispatchers.IO) {
            val frontUri = sourcePageUri(scan, frontIndex) ?: error("Could not read the front image")
            val backUri = sourcePageUri(scan, backIndex) ?: error("Could not read the back image")

            val composite = ImageOptimizer.compositeIdCardBitmap(context, frontUri, backUri)
                ?: error("Could not build the ID card page")
            val tempImage =
                File(context.cacheDir, "idcard_append_${scan.id}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(tempImage).use {
                composite.compress(Bitmap.CompressFormat.JPEG, ORIGINAL_JPEG_QUALITY, it)
            }
            composite.recycle()

            val existingCount = PdfEditor.pageCount(File(scan.pdfPath))
            val pages = List(existingCount) { EditPage.FromPdf(it) } +
                listOf(EditPage.FromImage(Uri.fromFile(tempImage)))
            val updated = applyPageEdits(scan.id, pages, scan.watermark)
            tempImage.delete()
            updated
        }

    /**
     * The best available single photo standing in for page [index] of
     * [scan]: its kept original capture for that page if there is one,
     * otherwise that PDF page rendered fresh — covers imported PDFs and any
     * other scan with no per-page originals kept on disk.
     */
    private fun sourcePageUri(scan: ScanDocument, index: Int): Uri? {
        scan.originalsDir?.let { dir ->
            val file = File(dir, pageFileName(index))
            if (file.exists()) return Uri.fromFile(file)
        }
        val pdfFile = File(scan.pdfPath)
        if (!pdfFile.exists()) return null
        val rendered = PdfEditor.renderPageFromFile(pdfFile, index, ORIGINAL_MAX_DIMENSION_PX, 0)
            ?: return null
        val tempFile =
            File(context.cacheDir, "idcard_src_${scan.id}_${index}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(tempFile).use {
            rendered.compress(Bitmap.CompressFormat.JPEG, ORIGINAL_JPEG_QUALITY, it)
        }
        rendered.recycle()
        return Uri.fromFile(tempFile)
    }

    /**
     * Imports an existing PDF picked from device storage as-is: copied into
     * the library unchanged (no re-optimization, since it wasn't captured by
     * the scanner), with a thumbnail and OCR text generated so it's
     * searchable and browsable like any other scan.
     */
    suspend fun importPdf(uri: Uri): ScanDocument = withContext(Dispatchers.IO) {
        val timestamp = System.currentTimeMillis()
        val baseName = "import_$timestamp"
        val pdfFile = File(scansDir, "$baseName.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            pdfFile.outputStream().use { input.copyTo(it) }
        } ?: error("Could not read the selected PDF")

        val pageCount = PdfEditor.pageCount(pdfFile)
        if (pageCount <= 0) {
            pdfFile.delete()
        }
        check(pageCount > 0) { "That file isn't a valid PDF" }

        val thumbFile = File(scansDir, "$baseName.thumb.jpg")
        val hasThumb = PdfEditor.writeThumbnail(pdfFile, thumbFile)

        val scan = ScanDocument(
            title = displayNameOf(uri)?.removeSuffix(".pdf")
                ?: "Imported ${SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date(timestamp))}",
            createdAt = timestamp,
            pageCount = pageCount,
            pdfPath = pdfFile.absolutePath,
            thumbnailPath = if (hasThumb) thumbFile.absolutePath else null,
            sizeBytes = pdfFile.length(),
            ocrText = recognizeTextFromPdf(pdfFile),
            originalsDir = null,
        )
        val saved = scan.copy(id = dao.insert(scan))
        enqueueBackupIfEnabled()
        saved
    }

    /**
     * Builds a scan directly from picked gallery images — the same
     * optimize-and-assemble pipeline the camera scanner's pages go through,
     * just skipping the live capture (no perspective crop is applied, since
     * these aren't fresh photos of a document edge).
     */
    suspend fun saveImportedImages(uris: List<Uri>): ScanDocument = withContext(Dispatchers.IO) {
        require(uris.isNotEmpty()) { "No images selected" }
        val timestamp = System.currentTimeMillis()
        val name = "Scan ${
            SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date(timestamp))
        }"
        val baseName = "import_$timestamp"

        val pdfFile = File(scansDir, "$baseName.pdf")
        val pageCount = ImageOptimizer.writeOptimizedPdf(context, uris, pdfFile)
        check(pageCount > 0) { "Could not decode any selected image" }

        val thumbFile = File(scansDir, "$baseName.thumb.jpg")
        val hasThumb = ImageOptimizer.writeThumbnail(context, uris.first(), thumbFile)

        // Keep the untouched originals so pages can be re-enhanced or
        // re-edited later without quality loss, same as camera-scanned pages.
        val originalsDir = File(scansDir, "originals/$baseName").apply { mkdirs() }
        uris.forEachIndexed { index, uri ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    File(originalsDir, pageFileName(index)).outputStream()
                        .use { input.copyTo(it) }
                }
            }
        }

        val scan = ScanDocument(
            title = name,
            createdAt = timestamp,
            pageCount = pageCount,
            pdfPath = pdfFile.absolutePath,
            thumbnailPath = if (hasThumb) thumbFile.absolutePath else null,
            sizeBytes = pdfFile.length(),
            ocrText = recognizeText(uris),
            originalsDir = originalsDir.absolutePath,
        )
        val saved = scan.copy(id = dao.insert(scan))
        enqueueBackupIfEnabled()
        saved
    }

    /**
     * Flattens [signature] onto one page of [scan] (permanently — it becomes
     * part of the page image) and rebuilds the PDF through the normal
     * page-edit path, so thumbnails, OCR, originals and Drive backup stay in
     * step. ID-card scans are rejected: their one PDF page is a composite of
     * separately stored front/back originals.
     */
    suspend fun applySignature(
        scan: ScanDocument,
        pageIndex: Int,
        signature: Bitmap,
        centerX: Float,
        centerY: Float,
        widthFraction: Float,
    ): ScanDocument = withContext(Dispatchers.IO) {
        require(!scan.isIdCard) { "ID card scans can't be signed" }
        val source = File(scan.pdfPath)
        val pageCount = PdfEditor.pageCount(source)
        require(pageIndex in 0 until pageCount) { "Page not found" }

        val rendered = PdfEditor.renderPageFromFile(source, pageIndex, SIGNED_PAGE_DIMENSION_PX, 0)
            ?: error("Could not read the page")
        val page = if (rendered.isMutable) {
            rendered
        } else {
            rendered.copy(Bitmap.Config.ARGB_8888, true).also { rendered.recycle() }
        }
        PdfEditor.drawSignature(page, signature, centerX, centerY, widthFraction)

        val stamped = File(context.cacheDir, "signed_${System.currentTimeMillis()}.jpg")
        try {
            FileOutputStream(stamped).use {
                page.compress(Bitmap.CompressFormat.JPEG, ORIGINAL_JPEG_QUALITY, it)
            }
            page.recycle()
            val pages = List(pageCount) { index ->
                if (index == pageIndex) EditPage.FromImage(Uri.fromFile(stamped)) else EditPage.FromPdf(index)
            }
            applyPageEdits(scan.id, pages, scan.watermark)
        } finally {
            stamped.delete()
        }
    }

    /**
     * Flattens annotations (redaction boxes, highlights, pen strokes, notes)
     * into the pages they were drawn on and rebuilds the document.
     *
     * Redaction is only real if the covered content is gone everywhere it
     * could be recovered from, so this goes through [applyPageEdits]: each
     * marked page becomes a fresh image (the black box is burned into the
     * pixels), the stored full-resolution original of that page is replaced by
     * the same marked image, and the document's searchable text is re-read
     * from the new pages.
     */
    suspend fun applyAnnotations(
        scan: ScanDocument,
        marksByPage: Map<Int, List<PageMark>>,
    ): ScanDocument = withContext(Dispatchers.IO) {
        require(!scan.isIdCard) { "ID card scans can't be annotated" }
        val source = File(scan.pdfPath)
        val pageCount = PdfEditor.pageCount(source)
        val marked = marksByPage.filter { (index, marks) -> index in 0 until pageCount && marks.isNotEmpty() }
        require(marked.isNotEmpty()) { "Nothing to apply" }

        val temps = mutableListOf<File>()
        try {
            val pages = List(pageCount) { index ->
                val marks = marked[index] ?: return@List EditPage.FromPdf(index)
                val rendered = PdfEditor.renderPageFromFile(source, index, SIGNED_PAGE_DIMENSION_PX, 0)
                    ?: error("Could not read page ${index + 1}")
                val page = if (rendered.isMutable) rendered
                else rendered.copy(Bitmap.Config.ARGB_8888, true).also { rendered.recycle() }
                PageMarkRenderer.draw(Canvas(page), page.width.toFloat(), page.height.toFloat(), marks)
                val file = File(context.cacheDir, "annotated_${System.currentTimeMillis()}_$index.jpg")
                temps.add(file)
                FileOutputStream(file).use {
                    page.compress(Bitmap.CompressFormat.JPEG, ORIGINAL_JPEG_QUALITY, it)
                }
                page.recycle()
                EditPage.FromImage(Uri.fromFile(file))
            }
            applyPageEdits(scan.id, pages, scan.watermark)
        } finally {
            temps.forEach { it.delete() }
        }
    }

    /**
     * Combines several documents (in the given order) into one new document;
     * the originals are left untouched. Recognized text is concatenated
     * rather than re-run, and full-resolution originals are carried over so
     * later page edits keep their quality.
     */
    suspend fun mergeScans(scans: List<ScanDocument>): ScanDocument = withContext(Dispatchers.IO) {
        require(scans.size >= 2) { "Pick at least two documents to merge" }
        val timestamp = System.currentTimeMillis()
        val baseName = "merge_$timestamp"
        val pdfFile = File(scansDir, "$baseName.pdf")
        val pageCount = PdfEditor.mergePdfs(scans.map { File(it.pdfPath) }, pdfFile)
        check(pageCount > 0) { "Could not merge the selected documents" }

        val originals = scans.flatMap { scan ->
            List(PdfEditor.pageCount(File(scan.pdfPath))) { index ->
                scan.originalsDir?.let { File(it, pageFileName(index)) }?.takeIf { it.exists() }
            }
        }
        val thumbFile = File(scansDir, "$baseName.thumb.jpg")
        val hasThumb = PdfEditor.writeThumbnail(pdfFile, thumbFile)

        // A watermark survives only when every source agreed on it; otherwise
        // there is no single right one, so the merged document starts clean.
        val sharedWatermark = scans.map { it.watermark?.takeIf(String::isNotBlank) }
            .distinct().singleOrNull()
        val merged = ScanDocument(
            title = context.getString(R.string.merged_title, scans.first().title, scans.size - 1),
            createdAt = timestamp,
            pageCount = pageCount,
            pdfPath = pdfFile.absolutePath,
            thumbnailPath = if (hasThumb) thumbFile.absolutePath else null,
            sizeBytes = pdfFile.length(),
            ocrText = scans.map { it.ocrText.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n"),
            watermark = sharedWatermark,
            originalsDir = copyOriginals(baseName, originals),
            isIdCard = scans.all { it.isIdCard },
        )
        val saved = merged.copy(id = dao.insert(merged))
        enqueueBackupIfEnabled()
        saved
    }

    /**
     * Copies the chosen pages of [scan] (0-based [pageIndices], in page
     * order) into a new document; the source keeps all of its pages.
     */
    suspend fun extractPages(scan: ScanDocument, pageIndices: List<Int>): ScanDocument =
        withContext(Dispatchers.IO) {
            val indices = pageIndices.distinct().sorted()
            require(indices.isNotEmpty()) { "No pages selected" }
            val timestamp = System.currentTimeMillis()
            val baseName = "split_$timestamp"
            val source = File(scan.pdfPath)
            val pdfFile = File(scansDir, "$baseName.pdf")
            val pageCount = PdfEditor.rebuildPdf(
                context, source, indices.map { EditPage.FromPdf(it) }, null, pdfFile, scan.isIdCard,
            )
            check(pageCount > 0) { "Could not extract the selected pages" }

            val originals = indices.map { index ->
                scan.originalsDir?.let { File(it, pageFileName(index)) }?.takeIf { it.exists() }
            }
            val thumbFile = File(scansDir, "$baseName.thumb.jpg")
            val hasThumb = PdfEditor.writeThumbnail(pdfFile, thumbFile)
            val part = ScanDocument(
                title = context.getString(R.string.split_title, scan.title, PageRanges.format(indices)),
                createdAt = timestamp,
                pageCount = pageCount,
                pdfPath = pdfFile.absolutePath,
                thumbnailPath = if (hasThumb) thumbFile.absolutePath else null,
                sizeBytes = pdfFile.length(),
                ocrText = recognizeTextFromPdf(pdfFile),
                watermark = scan.watermark,
                originalsDir = copyOriginals(baseName, originals),
                isIdCard = scan.isIdCard,
            )
            val saved = part.copy(id = dao.insert(part))
            enqueueBackupIfEnabled()
            saved
        }

    /**
     * Writes the given per-page original JPEGs (null = not available) into a
     * fresh originals directory under their new page numbers. Returns its
     * path, or null (leaving nothing behind) when no original could be copied.
     */
    private fun copyOriginals(baseName: String, sources: List<File?>): String? {
        val dir = File(scansDir, "originals/$baseName").apply { mkdirs() }
        var copied = 0
        sources.forEachIndexed { index, file ->
            if (file != null) {
                runCatching {
                    file.copyTo(File(dir, pageFileName(index)), overwrite = true)
                    copied++
                }
            }
        }
        if (copied == 0) {
            dir.deleteRecursively()
            return null
        }
        return dir.absolutePath
    }

    /** Reads the display name of a content [uri] (e.g. the original file name), if available. */
    private fun displayNameOf(uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex) else null
            }
        }.getOrNull()

    /**
     * Runs on-device text recognition over every page so scans are full-text
     * searchable. Best-effort: pages that fail to process contribute nothing.
     */
    private suspend fun recognizeText(pageUris: List<Uri>): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            pageUris.mapNotNull { uri ->
                runCatching {
                    recognizer.process(InputImage.fromFilePath(context, uri))
                        .await().text.takeIf { it.isNotBlank() }
                }.getOrNull()
            }.joinToString("\n\n")
        } catch (e: Exception) {
            ""
        } finally {
            recognizer.close()
        }
    }

    suspend fun rename(scan: ScanDocument, title: String) {
        val trimmed = title.trim()
        if (trimmed.isNotEmpty()) {
            dao.update(scan.copy(title = trimmed))
            enqueueBackupIfEnabled()
        }
    }

    private fun deleteScanFiles(scan: ScanDocument) {
        File(scan.pdfPath).delete()
        scan.thumbnailPath?.let { File(it).delete() }
        scan.originalsDir?.let { File(it).deleteRecursively() }
        // Deleted locally means deleted from the backup too; otherwise the
        // next restore would resurrect it.
        scan.driveFileId?.let { DriveBackup.addStaleFileId(context, it) }
    }

    /**
     * Moves scans to the recycle bin instead of deleting them: files stay on
     * disk and the scan disappears from the library and from the Drive
     * manifest (it is excluded from backup queries) until restored or purged.
     */
    suspend fun moveToTrash(scans: List<ScanDocument>) = withContext(Dispatchers.IO) {
        if (scans.isEmpty()) return@withContext
        dao.setDeletedAt(scans.map { it.id }, System.currentTimeMillis())
        enqueueBackupIfEnabled()
    }

    suspend fun restoreFromTrash(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        dao.setDeletedAt(ids, null)
        enqueueBackupIfEnabled()
    }

    /** Permanently deletes everything in the bin. */
    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        deleteScans(dao.getAllTrashed())
    }

    /** Permanently deletes scans that have sat in the bin past the retention window. */
    suspend fun purgeExpiredTrash(now: Long = System.currentTimeMillis()): Int =
        withContext(Dispatchers.IO) {
            val expired = dao.getTrashedBefore(TrashPolicy.purgeCutoff(now))
            deleteScans(expired)
            expired.size
        }

    suspend fun delete(scan: ScanDocument) = withContext(Dispatchers.IO) {
        deleteScanFiles(scan)
        dao.delete(scan)
        enqueueBackupIfEnabled()
    }

    suspend fun deleteScans(scans: List<ScanDocument>) = withContext(Dispatchers.IO) {
        if (scans.isEmpty()) return@withContext
        scans.forEach(::deleteScanFiles)
        dao.delete(scans)
        enqueueBackupIfEnabled() // one enqueue for the whole batch, not N
    }

    /** Copies a scan's PDF (watermarked if set) to a SAF destination. */
    suspend fun exportTo(scan: ScanDocument, destination: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = preparePdfForSharing(scan)
                context.contentResolver.openOutputStream(destination)?.use { output ->
                    source.inputStream().use { it.copyTo(output) }
                } ?: return@runCatching false
                true
            }.getOrDefault(false)
        }

    private fun sizeOf(uri: Uri): Long =
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
}
