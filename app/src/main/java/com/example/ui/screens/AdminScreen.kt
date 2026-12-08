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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.EventEntity
import com.example.data.TicketEntity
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

  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Journal, 1 = Registre
  var setupTab by remember { mutableIntStateOf(0) } // 0 = Créer, 1 = Reprendre (Relève)
  var showEventManagerDialog by remember { mutableStateOf(false) }
  var showResetConfirmDialog by remember { mutableStateOf(false) }

  // Champs création événement
  var eventNameInput by remember { mutableStateOf("") }
  var loginIdInput by remember { mutableStateOf("") }
  var passwordInput by remember { mutableStateOf("") }
  var showCreatePass by remember { mutableStateOf(false) }

  // Champs relève / connexion événement existant
  var takeoverIpInput by remember { mutableStateOf("192.168.43.1") }
  var takeoverLoginInput by remember { mutableStateOf("") }
  var takeoverPasswordInput by remember { mutableStateOf("") }
  var showTakeoverPass by remember { mutableStateOf(false) }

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
          if (uiState.activeEvent != null) {
            IconButton(
              onClick = { showEventManagerDialog = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("manage_events_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = stringResource(R.string.admin_switch_event),
              )
            }
            IconButton(
              onClick = { showResetConfirmDialog = true },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_registry_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = stringResource(R.string.admin_reset_registry),
                tint = ErrorCrimson,
              )
            }
          }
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Carte Serveur & IP locale + Événement actif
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
          Column(modifier = Modifier.padding(16.dp)) {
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
              Spacer(modifier = Modifier.width(8.dp))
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

            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.admin_ip_label),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                SelectionContainer {
                  Text(
                    text = uiState.localIp ?: stringResource(R.string.admin_ip_missing),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("admin_ip_text"),
                  )
                }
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

            if (uiState.activeEvent != null) {
              val active = uiState.activeEvent!!
              Spacer(modifier = Modifier.height(8.dp))
              Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Event,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Événement : ${active.name}",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.testTag("active_event_name_text"),
                    )
                    if (active.loginId.isNotBlank()) {
                      Text(
                        text = "Identifiant relève : ${active.loginId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    if (uiState.syncSourceIp != null) {
                      Text(
                        text =
                          if (uiState.isAutoSyncActive) {
                            "Synchro auto (5s) active depuis ${uiState.syncSourceIp}"
                          } else {
                            "Copié depuis ${uiState.syncSourceIp} (Mode autonome)"
                          },
                        style = MaterialTheme.typography.bodySmall,
                        color =
                          if (uiState.isAutoSyncActive) SuccessGreen
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  if (uiState.syncSourceIp != null) {
                    TextButton(onClick = { viewModel.toggleAutoSync() }) {
                      Text(if (uiState.isAutoSyncActive) "Pause sync" else "Sync 5s")
                    }
                  }
                  TextButton(onClick = { showEventManagerDialog = true }) {
                    Text("Gérer")
                  }
                }
              }
            }
          }
        }

        // Si aucun événement actif : Créer avec ID+Mot de passe OU Reprendre (Relève) depuis un autre Admin
        if (uiState.activeEvent == null) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().weight(1f),
          ) {
            Column(
              modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                  selected = setupTab == 0,
                  onClick = {
                    setupTab = 0
                    viewModel.clearTakeoverError()
                  },
                  shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                  Text("Nouvel événement")
                }
                SegmentedButton(
                  selected = setupTab == 1,
                  onClick = { setupTab = 1 },
                  shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                  Text("Reprendre (Relève)")
                }
              }

              if (setupTab == 0) {
                Text(
                  text = stringResource(R.string.admin_create_event_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                  value = eventNameInput,
                  onValueChange = { eventNameInput = it },
                  label = { Text("Nom de l'événement") },
                  placeholder = { Text(stringResource(R.string.admin_event_name_hint)) },
                  leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("create_event_input"),
                )
                OutlinedTextField(
                  value = loginIdInput,
                  onValueChange = { loginIdInput = it },
                  label = { Text("Identifiant Admin (relève)") },
                  placeholder = { Text("Ex : admin_gala") },
                  leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("create_event_login_input"),
                )
                OutlinedTextField(
                  value = passwordInput,
                  onValueChange = { passwordInput = it },
                  label = { Text("Mot de passe") },
                  placeholder = { Text("Pour reprendre sur un autre téléphone") },
                  leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                  trailingIcon = {
                    IconButton(onClick = { showCreatePass = !showCreatePass }) {
                      Icon(
                        imageVector =
                          if (showCreatePass) Icons.Rounded.VisibilityOff
                          else Icons.Rounded.Visibility,
                        contentDescription = null,
                      )
                    }
                  },
                  visualTransformation =
                    if (showCreatePass) VisualTransformation.None
                    else PasswordVisualTransformation(),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("create_event_password_input"),
                )
                Button(
                  onClick = {
                    viewModel.createEvent(eventNameInput, loginIdInput, passwordInput)
                    eventNameInput = ""
                    loginIdInput = ""
                    passwordInput = ""
                  },
                  enabled =
                    eventNameInput.trim().isNotEmpty() &&
                      loginIdInput.trim().isNotEmpty() &&
                      passwordInput.trim().isNotEmpty(),
                  shape = RoundedCornerShape(14.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .minimumInteractiveComponentSize()
                      .testTag("create_event_button"),
                ) {
                  Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(stringResource(R.string.admin_create_event_btn))
                }
              } else {
                Text(
                  text =
                    "Entrez l'IP de l'Admin 1 (ou cliquez sur Détecter) avec l'identifiant et le mot de passe pour copier tous les billets et activer la synchro automatique toutes les 5s.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OutlinedTextField(
                    value = takeoverIpInput,
                    onValueChange = {
                      takeoverIpInput = it
                      viewModel.clearTakeoverError()
                    },
                    label = { Text("IP Admin 1 (vide si local)") },
                    placeholder = { Text("Ex : 192.168.43.1") },
                    leadingIcon = { Icon(Icons.Rounded.Wifi, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("takeover_ip_input"),
                  )
                  OutlinedButton(
                    onClick = {
                      viewModel.discoverSourceAdmins { foundIp -> takeoverIpInput = foundIp }
                    },
                    enabled = !uiState.isDiscoveringAdmins,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("discover_source_admin_button"),
                  ) {
                    Text(if (uiState.isDiscoveringAdmins) "…" else "Détecter")
                  }
                }
                OutlinedTextField(
                  value = takeoverLoginInput,
                  onValueChange = {
                    takeoverLoginInput = it
                    viewModel.clearTakeoverError()
                  },
                  label = { Text("Identifiant de l'événement") },
                  leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("takeover_login_input"),
                )
                OutlinedTextField(
                  value = takeoverPasswordInput,
                  onValueChange = {
                    takeoverPasswordInput = it
                    viewModel.clearTakeoverError()
                  },
                  label = { Text("Mot de passe") },
                  leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                  trailingIcon = {
                    IconButton(onClick = { showTakeoverPass = !showTakeoverPass }) {
                      Icon(
                        imageVector =
                          if (showTakeoverPass) Icons.Rounded.VisibilityOff
                          else Icons.Rounded.Visibility,
                        contentDescription = null,
                      )
                    }
                  },
                  visualTransformation =
                    if (showTakeoverPass) VisualTransformation.None
                    else PasswordVisualTransformation(),
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("takeover_password_input"),
                )

                if (uiState.takeoverError != null) {
                  Text(
                    text = uiState.takeoverError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorCrimson,
                  )
                }

                Button(
                  onClick = {
                    viewModel.takeoverFromRemoteAdmin(
                      sourceAdminIp = takeoverIpInput,
                      loginId = takeoverLoginInput,
                      password = takeoverPasswordInput,
                    )
                  },
                  enabled =
                    !uiState.isSyncingTakeover &&
                      takeoverLoginInput.trim().isNotEmpty() &&
                      takeoverPasswordInput.trim().isNotEmpty(),
                  shape = RoundedCornerShape(14.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .minimumInteractiveComponentSize()
                      .testTag("takeover_submit_button"),
                ) {
                  if (uiState.isSyncingTakeover) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      strokeWidth = 2.dp,
                      color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Synchronisation…")
                  } else {
                    Icon(imageVector = Icons.Rounded.Sync, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reprendre l'événement")
                  }
                }
              }

              if (uiState.events.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                  text = "Événements sur ce téléphone :",
                  style = MaterialTheme.typography.titleMedium,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  uiState.events.forEach { ev ->
                    EventItemRow(
                      event = ev,
                      onSelect = { viewModel.selectEvent(ev) },
                      onDelete = { viewModel.deleteEvent(ev) },
                    )
                  }
                }
              }
            }
          }
        } else {
          // Compteurs (Payés / Entrées) & Bouton Enregistrer Excel (sans partage)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(18.dp),
              tonalElevation = 2.dp,
              modifier = Modifier.weight(0.85f),
            ) {
              Column(
                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = "${uiState.ticketCount}",
                  style = MaterialTheme.typography.headlineMedium,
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

            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(18.dp),
              tonalElevation = 2.dp,
              modifier = Modifier.weight(0.85f),
            ) {
              Column(
                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = "${uiState.enteredCount}",
                  style = MaterialTheme.typography.headlineMedium,
                  color = SuccessGreen,
                  modifier = Modifier.testTag("entered_count_text"),
                )
                Text(
                  text = stringResource(R.string.admin_entered_count),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Button(
              onClick = { viewModel.exportExcelToDownloads() },
              enabled = !uiState.isExporting,
              shape = RoundedCornerShape(18.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 18.dp),
              modifier =
                Modifier.weight(1.35f)
                  .minimumInteractiveComponentSize()
                  .testTag("export_excel_button"),
            ) {
              if (uiState.isExporting) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.admin_exporting))
              } else {
                Icon(imageVector = Icons.Rounded.FileDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.admin_export_excel))
              }
            }
          }

          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
              selected = selectedTab == 0,
              onClick = { selectedTab = 0 },
              shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) {
              Text("${stringResource(R.string.admin_logs_title)} (${uiState.logs.size})")
            }
            SegmentedButton(
              selected = selectedTab == 1,
              onClick = { selectedTab = 1 },
              shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) {
              Text(
                "${stringResource(R.string.admin_registry_title)} (${uiState.registeredTickets.size})"
              )
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().weight(1f),
          ) {
            if (selectedTab == 0) {
              if (uiState.logs.isEmpty()) {
                EmptyStateBox(message = stringResource(R.string.admin_logs_empty))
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
            } else {
              if (uiState.registeredTickets.isEmpty()) {
                EmptyStateBox(message = stringResource(R.string.admin_registry_empty))
              } else {
                LazyColumn(
                  contentPadding = PaddingValues(vertical = 8.dp),
                  modifier = Modifier.fillMaxSize().testTag("admin_registry_list"),
                ) {
                  items(items = uiState.registeredTickets, key = { it.id }) { ticket ->
                    RegisteredTicketRow(
                      ticket = ticket,
                      onDelete = { viewModel.deleteTicket(ticket) },
                    )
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
  }

  // Dialogue de gestion : Créer, Reprendre (Relève) ou Changer d'événement
  if (showEventManagerDialog) {
    var dialogMode by remember { mutableIntStateOf(0) }
    var dName by remember { mutableStateOf("") }
    var dLogin by remember { mutableStateOf("") }
    var dPass by remember { mutableStateOf("") }
    var dSourceIp by remember { mutableStateOf("192.168.43.1") }

    AlertDialog(
      onDismissRequest = {
        showEventManagerDialog = false
        viewModel.clearTakeoverError()
      },
      title = { Text("Événements & Relève Admin") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
              selected = dialogMode == 0,
              onClick = { dialogMode = 0 },
              shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) {
              Text("Créer")
            }
            SegmentedButton(
              selected = dialogMode == 1,
              onClick = { dialogMode = 1 },
              shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) {
              Text("Relève LAN")
            }
          }

          if (dialogMode == 0) {
            OutlinedTextField(
              value = dName,
              onValueChange = { dName = it },
              label = { Text("Nom de l'événement") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = dLogin,
              onValueChange = { dLogin = it },
              label = { Text("Identifiant") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = dPass,
              onValueChange = { dPass = it },
              label = { Text("Mot de passe") },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                viewModel.createEvent(dName, dLogin, dPass)
                showEventManagerDialog = false
              },
              enabled =
                dName.trim().isNotEmpty() &&
                  dLogin.trim().isNotEmpty() &&
                  dPass.trim().isNotEmpty(),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Créer et activer")
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = dSourceIp,
                onValueChange = {
                  dSourceIp = it
                  viewModel.clearTakeoverError()
                },
                label = { Text("IP Admin 1 (vide si local)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedButton(
                onClick = {
                  viewModel.discoverSourceAdmins { foundIp -> dSourceIp = foundIp }
                },
                enabled = !uiState.isDiscoveringAdmins,
              ) {
                Text(if (uiState.isDiscoveringAdmins) "…" else "Détecter")
              }
            }
            OutlinedTextField(
              value = dLogin,
              onValueChange = {
                dLogin = it
                viewModel.clearTakeoverError()
              },
              label = { Text("Identifiant") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = dPass,
              onValueChange = {
                dPass = it
                viewModel.clearTakeoverError()
              },
              label = { Text("Mot de passe") },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            if (uiState.takeoverError != null) {
              Text(
                text = uiState.takeoverError!!,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorCrimson,
              )
            }
            Button(
              onClick = {
                viewModel.takeoverFromRemoteAdmin(
                  sourceAdminIp = dSourceIp,
                  loginId = dLogin,
                  password = dPass,
                  onSuccess = { showEventManagerDialog = false },
                )
              },
              enabled =
                !uiState.isSyncingTakeover &&
                  dLogin.trim().isNotEmpty() &&
                  dPass.trim().isNotEmpty(),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(imageVector = Icons.Rounded.Sync, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Synchroniser et activer")
            }
          }

          if (uiState.events.isNotEmpty()) {
            HorizontalDivider()
            Text("Enregistrés sur ce téléphone :", style = MaterialTheme.typography.labelLarge)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              uiState.events.forEach { ev ->
                EventItemRow(
                  event = ev,
                  onSelect = {
                    viewModel.selectEvent(ev)
                    showEventManagerDialog = false
                  },
                  onDelete = { viewModel.deleteEvent(ev) },
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            showEventManagerDialog = false
            viewModel.clearTakeoverError()
          }
        ) {
          Text("Fermer")
        }
      },
    )
  }

  if (showResetConfirmDialog) {
    val activeName = uiState.activeEvent?.name.orEmpty()
    AlertDialog(
      onDismissRequest = { showResetConfirmDialog = false },
      title = { Text("Vider les registres ?") },
      text = {
        Text(
          "Tous les billets enregistrés pour l'événement « $activeName » seront définitivement supprimés et les compteurs remis à zéro."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.clearActiveEventRegistry()
            showResetConfirmDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
          modifier = Modifier.testTag("confirm_reset_button"),
        ) {
          Text("Oui, tout supprimer")
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirmDialog = false }) { Text("Annuler") }
      },
    )
  }
}

@Composable
private fun EmptyStateBox(message: String) {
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
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun EventItemRow(
  event: EventEntity,
  onSelect: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    color =
      if (event.isActive) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = event.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        val sub =
          buildString {
            if (event.loginId.isNotBlank()) append("ID: ${event.loginId}")
            if (event.isActive) {
              if (isNotEmpty()) append(" • ")
              append("Actif")
            }
          }
        if (sub.isNotEmpty()) {
          Text(
            text = sub,
            style = MaterialTheme.typography.bodySmall,
            color =
              if (event.isActive) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      if (!event.isActive) {
        OutlinedButton(onClick = onSelect) { Text("Activer") }
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Rounded.Delete,
          contentDescription = "Supprimer l'événement",
          tint = ErrorCrimson,
        )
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

@Composable
private fun RegisteredTicketRow(
  ticket: TicketEntity,
  onDelete: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (ticket.isUsedForEntry) Icons.Rounded.CheckCircle else Icons.Rounded.QrCode2,
      contentDescription = null,
      tint = if (ticket.isUsedForEntry) SuccessGreen else MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(26.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(text = ticket.code, style = MaterialTheme.typography.titleMedium)
      val status =
        if (ticket.isUsedForEntry) {
          "Payé ${ticket.paymentTime} • Entré à ${ticket.entryTime ?: "-"}"
        } else {
          "Payé le ${ticket.paymentDate} à ${ticket.paymentTime} • Non entré"
        }
      Text(
        text = status,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    IconButton(
      onClick = onDelete,
      modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
      Icon(
        imageVector = Icons.Rounded.Delete,
        contentDescription = "Supprimer le billet",
        tint = ErrorCrimson,
      )
    }
  }
}
