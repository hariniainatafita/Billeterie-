package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.client.LanAdminSyncClient
import com.example.client.LanScanClient
import com.example.client.TakeoverFetchResult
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
import org.junit.Assert.assertNotNull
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
    server = LanHttpServer(repository, port = 18082)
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
  fun `lan server handles verif paiement without consuming entry and supports admin takeover`() =
    runBlocking {
      server.start()
      val client = LanScanClient()
      val syncClient = LanAdminSyncClient()

      // 1. Création de l'événement avec identifiant + mot de passe
      val event = repository.createAndActivateEvent("Gala 2026", "admin_gala", "pass123")!!

      // 2. Vérif paiement avant achat -> refusé
      val unpaidCheck =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.VERIF_PAIEMENT,
          expectedEventId = event.id,
          port = 18082,
        )
      assertFalse(unpaidCheck.success)

      // 3. Caisse -> billet payé et enregistré
      val sale =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.CAISSE,
          expectedEventId = event.id,
          port = 18082,
        )
      assertTrue(sale.success)

      // 4. Vérif paiement après achat -> succès SANS consommer l'entrée
      val paidCheck =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.VERIF_PAIEMENT,
          expectedEventId = event.id,
          port = 18082,
        )
      assertTrue(paidCheck.success)
      assertTrue(paidCheck.message.contains("PAYÉ"))

      // 5. L'entrée reste disponible après VERIF_PAIEMENT (1er passage OK, 2ème refusé)
      val firstEntry =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.ENTREE,
          expectedEventId = event.id,
          port = 18082,
        )
      assertTrue(firstEntry.success)

      val secondEntry =
        client.sendScan(
          "127.0.0.1",
          "TICKET-001",
          ScanMode.ENTREE,
          expectedEventId = event.id,
          port = 18082,
        )
      assertFalse(secondEntry.success)

      // 6. Relève Admin : mauvais mot de passe refusé
      val badTakeover =
        syncClient.fetchTakeoverSnapshot("127.0.0.1", "admin_gala", "wrong", port = 18082)
      assertTrue(badTakeover is TakeoverFetchResult.Error)

      // 7. Relève Admin : bons identifiants -> snapshot complet importable sur un 2ème téléphone
      val goodTakeover =
        syncClient.fetchTakeoverSnapshot("127.0.0.1", "admin_gala", "pass123", port = 18082)
      assertTrue(goodTakeover is TakeoverFetchResult.Success)
      val payload = (goodTakeover as TakeoverFetchResult.Success).payload
      assertEquals("Gala 2026", payload.eventName)
      assertEquals(1, payload.tickets.size)
      assertTrue(payload.tickets.first().isUsedForEntry)

      // Import dans une 2ème base Admin (simulation 2ème smartphone)
      val backupDb =
        Room.inMemoryDatabaseBuilder(context, TicketDatabase::class.java)
          .allowMainThreadQueries()
          .build()
      try {
        val backupRepo = TicketRepository(backupDb.ticketDao())
        backupRepo.importTakenOverSnapshot(
          name = payload.eventName,
          loginId = payload.loginId,
          passwordHash = payload.passwordHash,
          createdAt = payload.createdAt,
          tickets = payload.tickets,
        )
        // Vérification connexion locale même hors-ligne après copie
        val unlocked = backupRepo.authenticateLocalEvent("admin_gala", "pass123")
        assertNotNull(unlocked)
        // Le billet déjà entré reste bloqué sur le téléphone de relève !
        val replayEntry =
          backupRepo.processScan(
            "TICKET-001",
            ScanMode.ENTREE,
            expectedEventId = 999L,
            expectedEventName = "Gala 2026",
          )
        assertFalse(replayEntry.success)
        assertTrue(replayEntry.message.contains("DÉJÀ SCANNÉ"))

        // Et un nouveau billet est accepté avec expectedEventName même si l'ID local diffère
        val newSale =
          backupRepo.processScan(
            "TICKET-002",
            ScanMode.CAISSE,
            expectedEventId = 999L,
            expectedEventName = "Gala 2026",
          )
        assertTrue(newSale.success)
      } finally {
        backupDb.close()
      }
    }

  @Test
  fun `xlsx exporter writes directly to file with event and ticket columns`() = runBlocking {
    val event = repository.createAndActivateEvent("Concert Test", "admin", "1234")!!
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
