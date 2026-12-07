package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.client.LanScanClient
import com.example.data.TicketDatabase
import com.example.data.TicketRepository
import com.example.export.XlsxExporter
import com.example.model.ScanMode
import com.example.server.LanHttpServer
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  private lateinit var context: Context
  private lateinit var db: TicketDatabase
  private lateinit var repository: TicketRepository
  private lateinit var server: LanHttpServer

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, TicketDatabase::class.java).allowMainThreadQueries().build()
    repository = TicketRepository(db.ticketDao())
    server = LanHttpServer(repository, port = 18080)
  }

  @After
  fun tearDown() {
    server.release()
    db.close()
  }

  @Test
  fun `app_name matches BilletLAN`() {
    val appName = context.getString(R.string.app_name)
    assertEquals("BilletLAN", appName)
  }

  @Test
  fun `lan server handles caisse duplicate prevention and entree validation`() = runBlocking {
    server.start()
    val client = LanScanClient()

    val ping = client.ping("127.0.0.1", port = 18080)
    assertTrue(ping.success)

    // 1. Entrée avant paiement -> refusé
    val unpaid = client.sendScan("127.0.0.1", "TICKET-001", ScanMode.ENTREE, port = 18080)
    assertFalse(unpaid.success)
    assertEquals("Billet INVALIDE ou NON PAYÉ", unpaid.message)

    // 2. Caisse premier scan -> enregistré
    val firstSale = client.sendScan("127.0.0.1", "TICKET-001", ScanMode.CAISSE, port = 18080)
    assertTrue(firstSale.success)
    assertEquals("Billet payé et enregistré", firstSale.message)

    // 3. Caisse doublon -> refusé
    val duplicateSale = client.sendScan("127.0.0.1", "TICKET-001", ScanMode.CAISSE, port = 18080)
    assertFalse(duplicateSale.success)
    assertEquals("Billet déjà enregistré (doublon)", duplicateSale.message)

    // 4. Entrée après paiement -> validé
    val validEntry = client.sendScan("127.0.0.1", "TICKET-001", ScanMode.ENTREE, port = 18080)
    assertTrue(validEntry.success)
    assertEquals("Billet VALIDE (Payé)", validEntry.message)
  }

  @Test
  fun `xlsx exporter creates valid workbook with 3 columns`() = runBlocking {
    repository.processScan("SPEC-101", ScanMode.CAISSE)
    val tickets = repository.getAllTicketsOnce()
    val file = XlsxExporter.exportTickets(context, tickets)
    assertTrue(file.exists())

    ZipFile(file).use { zip ->
      val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
      val xml = zip.getInputStream(sheetEntry).bufferedReader().readText()
      assertTrue(xml.contains("Numéro de Billet"))
      assertTrue(xml.contains("Date de Paiement"))
      assertTrue(xml.contains("Heure"))
      assertTrue(xml.contains("SPEC-101"))
    }
  }
}
