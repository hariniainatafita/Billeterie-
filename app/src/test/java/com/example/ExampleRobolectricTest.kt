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
    server = LanHttpServer(repository, port = 18081)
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
  fun `lan server requires active event, prevents duplicates, and detects event mismatch`() =
    runBlocking {
      server.start()
      val client = LanScanClient()

      // 0. Sans événement actif -> ping signale l'absence d'événement et scan refusé
      val pingNoEvent = client.ping("127.0.0.1", port = 18081)
      assertFalse(pingNoEvent.success)

      val scanNoEvent =
        client.sendScan("127.0.0.1", "TICKET-001", ScanMode.CAISSE, port = 18081)
      assertFalse(scanNoEvent.success)
      assertTrue(scanNoEvent.message.contains("Aucun événement actif"))

      // 1. Création de l'événement actif
      val event = repository.createAndActivateEvent("Gala 2026")!!
      val pingReady = client.ping("127.0.0.1", port = 18081)
      assertTrue(pingReady.success)
      assertEquals("Gala 2026", pingReady.eventName)
      assertEquals(event.id, pingReady.eventId)

      // 2. Caisse premier scan -> enregistré
      val firstSale =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.CAISSE,
          expectedEventId = event.id,
          port = 18081,
        )
      assertTrue(firstSale.success)
      assertEquals("Gala 2026", firstSale.eventName)

      // 3. Caisse doublon -> refusé
      val duplicateSale =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.CAISSE,
          expectedEventId = event.id,
          port = 18081,
        )
      assertFalse(duplicateSale.success)
      assertEquals("Billet déjà enregistré (doublon)", duplicateSale.message)

      // 4. Entrée 1er passage -> validé
      val validEntry =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.ENTREE,
          expectedEventId = event.id,
          port = 18081,
        )
      assertTrue(validEntry.success)

      // 5. Entrée 2ème passage (passe-passe) -> refusé
      val secondEntry =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.ENTREE,
          expectedEventId = event.id,
          port = 18081,
        )
      assertFalse(secondEntry.success)
      assertTrue(secondEntry.message.contains("DÉJÀ SCANNÉ"))

      // 6. Client bloqué s'il attend un autre événement
      val wrongEvent =
        client.sendScan(
          "127.0.0.1",
          "TICKET-002",
          ScanMode.CAISSE,
          expectedEventId = event.id + 999L,
          port = 18081,
        )
      assertFalse(wrongEvent.success)
      assertTrue(wrongEvent.message.contains("Mauvais événement"))

      // 7. Vider les registres
      repository.clearTicketsForActiveEvent()
      val (_, ticketsAfterReset) = repository.getActiveEventTicketsOnce()
      assertTrue(ticketsAfterReset.isEmpty())
    }

  @Test
  fun `xlsx exporter writes directly to file with event and ticket columns`() = runBlocking {
    val event = repository.createAndActivateEvent("Concert Test")!!
    repository.processScan("SPEC-101", ScanMode.CAISSE, event.id)
    repository.processScan("SPEC-101", ScanMode.ENTREE, event.id)
    val (_, tickets) = repository.getActiveEventTicketsOnce()

    val result = XlsxExporter.exportTicketsToDownloads(context, event.name, tickets)
    assertTrue(result.file.exists())

    ZipFile(result.file).use { zip ->
      val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
      val xml = zip.getInputStream(sheetEntry).bufferedReader().readText()
      assertTrue(xml.contains("Numéro de Billet"))
      assertTrue(xml.contains("Date de Paiement"))
      assertTrue(xml.contains("Heure"))
      assertTrue(xml.contains("Statut Entrée"))
      assertTrue(xml.contains("Concert Test"))
      assertTrue(xml.contains("SPEC-101"))
    }
  }
}
