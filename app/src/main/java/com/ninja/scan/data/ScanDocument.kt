package com.ninja.scan.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A scanned document stored on disk. [pdfPath] points to the cloud-optimized
 * PDF and [thumbnailPath] to a small JPEG of the first page used in the list UI.
 * [ocrText] holds the text recognized on all pages, used for full-text search.
 */
@Entity(tableName = "scans")
data class ScanDocument(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val pageCount: Int,
    val pdfPath: String,
    val thumbnailPath: String?,
    val sizeBytes: Long,
    val ocrText: String = "",
    /** Google Drive file id once the PDF has been backed up, null otherwise. */
    val driveFileId: String? = null,
    /**
     * Optional watermark text. The stored PDF stays clean; the watermark is
     * stamped on the fly when the scan is viewed, shared, exported, or
     * uploaded — so it can be edited or removed at any time.
     */
    val watermark: String? = null,
    /**
     * Directory holding the original full-resolution page JPEGs as captured
     * by the camera, kept so pages can be re-enhanced or re-filtered later
     * without quality loss. Null for scans saved before this existed.
     */
    val originalsDir: String? = null,
    /**
     * True for a front+back ID card scan (see ScanRepository.saveIdCardScan):
     * the one PDF page holds two card-sized regions rather than a normal
     * full-page document, which changes how a watermark should be placed
     * (see PdfEditor's isIdCard parameter).
     */
    val isIdCard: Boolean = false,
    /**
     * When the scan was moved to the recycle bin (epoch millis), or null for a
     * normal document. Trashed scans keep their files until they are restored
     * or purged after [ScanRepository.TRASH_RETENTION_DAYS] days.
     */
    val deletedAt: Long? = null,
    /** Receipt fields the user confirmed or edited; null means "not saved, parse the OCR text". */
    val receiptMerchant: String? = null,
    val receiptDate: Long? = null,
    /** Amounts are kept in the smallest currency unit (sen/cents) to avoid float error. */
    val receiptTotalCents: Long? = null,
    val receiptTaxCents: Long? = null,
    val receiptCurrency: String? = null,
)
