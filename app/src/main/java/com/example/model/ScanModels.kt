package com.example.model

enum class ScanMode(val apiValue: String, val label: String) {
  CAISSE("CAISSE", "Caisse"),
  VERIF_PAIEMENT("VERIF_PAIEMENT", "Vérif. Paiement"),
  ENTREE("ENTREE", "Entrée"),
}

data class ScanResponse(
  val success: Boolean,
  val message: String,
  val eventId: Long? = null,
  val eventName: String? = null,
  val isNetworkUnreachable: Boolean = false,
)

data class ScanLogEntry(
  val id: Long,
  val code: String,
  val mode: String,
  val eventName: String,
  val success: Boolean,
  val message: String,
  val formattedTime: String,
)
