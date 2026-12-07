package com.example.model

enum class ScanMode(val apiValue: String, val label: String) {
  CAISSE("CAISSE", "Caisse"),
  ENTREE("ENTREE", "Entrée"),
}

data class ScanResponse(
  val success: Boolean,
  val message: String,
)

data class ScanLogEntry(
  val id: Long,
  val code: String,
  val mode: String,
  val success: Boolean,
  val message: String,
  val formattedTime: String,
)
