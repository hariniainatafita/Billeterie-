package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.ScanLogEntry
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.AdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
  onBack: () -> Unit,
  viewModel: AdminViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(Unit) {
    viewModel.shareIntentEvent.collect { shareIntent ->
      context.startActivity(shareIntent)
    }
  }

  LaunchedEffect(uiState.statusBanner) {
    val msg = uiState.statusBanner
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusBanner()
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.admin_screen_title)) },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.back_cd),
            )
          }
        },
        actions = {
          IconButton(
            onClick = { viewModel.refreshIp() },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_ip_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(R.string.admin_refresh_ip),
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Carte Serveur & IP locale
        Card(
          colors =
            CardDefaults.cardColors(
              containerColor =
                if (uiState.errorMessage != null) {
                  MaterialTheme.colorScheme.errorContainer
                } else {
                  MaterialTheme.colorScheme.primaryContainer
                },
            ),
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector =
                  if (uiState.errorMessage != null) Icons.Rounded.Warning else Icons.Rounded.Dns,
                contentDescription = null,
                tint =
                  if (uiState.errorMessage != null) {
                    MaterialTheme.colorScheme.onErrorContainer
                  } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                  },
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text =
                  when {
                    uiState.isStarting -> stringResource(R.string.admin_server_starting)
                    uiState.errorMessage != null -> uiState.errorMessage!!
                    else -> stringResource(R.string.admin_server_running)
                  },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = stringResource(R.string.admin_ip_label),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
            Spacer(modifier = Modifier.height(4.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              SelectionContainer {
                Text(
                  text = uiState.localIp ?: stringResource(R.string.admin_ip_missing),
                  style = MaterialTheme.typography.headlineMedium,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.testTag("admin_ip_text"),
                )
              }
              if (uiState.localIp != null) {
                IconButton(
                  onClick = {
                    clipboardManager.setText(AnnotatedString(uiState.localIp!!))
                    Toast.makeText(context, "IP copiée", Toast.LENGTH_SHORT).show()
                  },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_ip_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copier l'IP",
                  )
                }
              }
            }
          }
        }

        // Compteur & Bouton Export Excel
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.weight(1f),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "${uiState.ticketCount}",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("ticket_count_text"),
              )
              Text(
                text = stringResource(R.string.admin_tickets_count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Button(
            onClick = { viewModel.exportAndShareExcel() },
            enabled = !uiState.isExporting,
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 22.dp),
            modifier =
              Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_excel_button"),
          ) {
            if (uiState.isExporting) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.admin_exporting))
            } else {
              Icon(
                imageVector = Icons.Rounded.FileDownload,
                contentDescription = null,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(stringResource(R.string.admin_export_excel))
            }
          }
        }

        Text(
          text = stringResource(R.string.admin_logs_title),
          style = MaterialTheme.typography.titleMedium,
        )

        // Journal des scans en direct
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(18.dp),
          tonalElevation = 1.dp,
          modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
          if (uiState.logs.isEmpty()) {
            Column(
              modifier = Modifier.fillMaxSize().padding(24.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(48.dp),
              )
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = stringResource(R.string.admin_logs_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            LazyColumn(
              contentPadding = PaddingValues(vertical = 8.dp),
              modifier = Modifier.fillMaxSize().testTag("admin_logs_list"),
            ) {
              items(items = uiState.logs, key = { it.id }) { entry ->
                ScanLogRow(entry = entry)
                HorizontalDivider(
                  color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                  modifier = Modifier.padding(horizontal = 16.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ScanLogRow(entry: ScanLogEntry) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (entry.success) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
      contentDescription = null,
      tint = if (entry.success) SuccessGreen else ErrorCrimson,
      modifier = Modifier.size(28.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "${entry.code} • ${entry.mode}",
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        text = entry.message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = entry.formattedTime,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
