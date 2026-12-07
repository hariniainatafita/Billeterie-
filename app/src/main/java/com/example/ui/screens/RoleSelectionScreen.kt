package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun RoleSelectionScreen(
  onSelectAdmin: () -> Unit,
  onSelectClient: () -> Unit,
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .drawBehind {
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(primary.copy(alpha = 0.14f), Color.Transparent),
                  center = Offset(size.width * 0.2f, size.height * 0.12f),
                  radius = size.width * 0.7f,
                ),
            )
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(secondary.copy(alpha = 0.10f), Color.Transparent),
                  center = Offset(size.width * 0.85f, size.height * 0.85f),
                  radius = size.width * 0.65f,
                ),
            )
          }
          .padding(innerPadding)
          .padding(horizontal = 24.dp, vertical = 20.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth().widthIn(max = 560.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        Spacer(modifier = Modifier.height(8.dp))

        Surface(
          color = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          shape = RoundedCornerShape(22.dp),
          shadowElevation = 6.dp,
        ) {
          Icon(
            imageVector = Icons.Rounded.ConfirmationNumber,
            contentDescription = null,
            modifier = Modifier.padding(18.dp).size(42.dp),
          )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = stringResource(R.string.role_title),
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.role_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        RoleActionCard(
          icon = Icons.Rounded.Dns,
          title = stringResource(R.string.role_admin_title),
          description = stringResource(R.string.role_admin_desc),
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          badgeText = "1 TÉLÉPHONE • SERVEUR",
          onClick = onSelectAdmin,
          testTag = "role_admin_card",
        )

        RoleActionCard(
          icon = Icons.Rounded.QrCodeScanner,
          title = stringResource(R.string.role_client_title),
          description = stringResource(R.string.role_client_desc),
          containerColor = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          badgeText = "7 TÉLÉPHONES • SCANNER",
          onClick = onSelectClient,
          testTag = "role_client_card",
        )

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(14.dp),
          tonalElevation = 1.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Wifi,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.wifi_hint),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun RoleActionCard(
  icon: ImageVector,
  title: String,
  description: String,
  containerColor: Color,
  contentColor: Color,
  badgeText: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    onClick = onClick,
    color = containerColor,
    contentColor = contentColor,
    shape = RoundedCornerShape(24.dp),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(22.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(58.dp)
            .background(Color.White.copy(alpha = 0.72f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = contentColor,
          modifier = Modifier.size(30.dp),
        )
      }
      Spacer(modifier = Modifier.width(16.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color = contentColor.copy(alpha = 0.72f),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = contentColor,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = contentColor.copy(alpha = 0.88f),
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
        contentDescription = null,
        tint = contentColor.copy(alpha = 0.75f),
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
