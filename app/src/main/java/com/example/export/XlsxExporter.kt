package com.example.export

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.TicketEntity
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExcelExportResult(
  val fileName: String,
  val savedLocationLabel: String,
  val file: File,
)

object XlsxExporter {
  private const val XLSX_MIME =
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

  suspend fun exportTicketsToDownloads(
    context: Context,
    eventName: String,
    tickets: List<TicketEntity>,
  ): ExcelExportResult =
    withContext(Dispatchers.IO) {
      val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
      val safeEvent =
        eventName
          .trim()
          .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
          .trim('_')
          .ifEmpty { "evenement" }
          .take(24)
      val fileName = "billetterie_${safeEvent}_$stamp.xlsx"

      val appDownloadsDir =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
      if (!appDownloadsDir.exists()) appDownloadsDir.mkdirs()

      val localFile = File(appDownloadsDir, fileName)
      FileOutputStream(localFile).use { fos -> writeXlsxZip(fos, eventName, tickets) }

      var locationLabel = localFile.absolutePath

      // Enregistrement direct dans le dossier public Téléchargements (Android 10+), sans menu de partage
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, XLSX_MIME)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
          }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (uri != null) {
          resolver.openOutputStream(uri)?.use { os ->
            localFile.inputStream().use { input -> input.copyTo(os) }
          }
          locationLabel = "Téléchargements/$fileName"
        }
      }

      ExcelExportResult(
        fileName = fileName,
        savedLocationLabel = locationLabel,
        file = localFile,
      )
    }

  private fun writeXlsxZip(
    outputStream: java.io.OutputStream,
    eventName: String,
    tickets: List<TicketEntity>,
  ) {
    ZipOutputStream(outputStream).use { zip ->
      writeEntry(zip, "[Content_Types].xml", contentTypesXml())
      writeEntry(zip, "_rels/.rels", rootRelsXml())
      writeEntry(zip, "xl/workbook.xml", workbookXml())
      writeEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml())
      writeEntry(zip, "xl/styles.xml", stylesXml())
      writeEntry(zip, "xl/worksheets/sheet1.xml", sheetXml(eventName, tickets))
    }
  }

  private fun writeEntry(zip: ZipOutputStream, name: String, content: String) {
    zip.putNextEntry(ZipEntry(name))
    zip.write(content.toByteArray(StandardCharsets.UTF_8))
    zip.closeEntry()
  }

  private fun contentTypesXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

  private fun rootRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

  private fun workbookXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Billets" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

  private fun workbookRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

  private fun stylesXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1E3A8A"/></patternFill></fill>
  </fills>
  <borders count="1">
    <border><left/><right/><top/><bottom/><diagonal/></border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""

  private fun sheetXml(eventName: String, tickets: List<TicketEntity>): String {
    val rows = StringBuilder()
    rows.append(
      """<row r="1">
        <c r="A1" t="inlineStr" s="1"><is><t>Numéro de Billet</t></is></c>
        <c r="B1" t="inlineStr" s="1"><is><t>Date de Paiement</t></is></c>
        <c r="C1" t="inlineStr" s="1"><is><t>Heure</t></is></c>
        <c r="D1" t="inlineStr" s="1"><is><t>Statut Entrée</t></is></c>
        <c r="E1" t="inlineStr" s="1"><is><t>Heure d'Entrée</t></is></c>
        <c r="F1" t="inlineStr" s="1"><is><t>Événement</t></is></c>
      </row>"""
    )

    tickets.forEachIndexed { index, ticket ->
      val rowNum = index + 2
      rows.append("<row r=\"$rowNum\">")
      rows.append(cellXml("A$rowNum", ticket.code))
      rows.append(cellXml("B$rowNum", ticket.paymentDate))
      rows.append(cellXml("C$rowNum", ticket.paymentTime))
      rows.append(cellXml("D$rowNum", if (ticket.isUsedForEntry) "Entré" else "Non entré"))
      rows.append(cellXml("E$rowNum", ticket.entryTime ?: "-"))
      rows.append(cellXml("F$rowNum", eventName))
      rows.append("</row>")
    }

    return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <cols>
    <col min="1" max="1" width="28" customWidth="1"/>
    <col min="2" max="2" width="18" customWidth="1"/>
    <col min="3" max="3" width="14" customWidth="1"/>
    <col min="4" max="4" width="16" customWidth="1"/>
    <col min="5" max="5" width="16" customWidth="1"/>
    <col min="6" max="6" width="26" customWidth="1"/>
  </cols>
  <sheetData>
    $rows
  </sheetData>
</worksheet>"""
  }

  private fun cellXml(ref: String, value: String): String {
    val escaped =
      value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
    return "<c r=\"$ref\" t=\"inlineStr\"><is><t>$escaped</t></is></c>"
  }
}
