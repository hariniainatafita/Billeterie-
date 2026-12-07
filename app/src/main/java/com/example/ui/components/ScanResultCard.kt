package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ScanResponse
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessGreen

@Composable
fun ScanResultCard(
  result: ScanResponse?,
  ticketCode: String?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = result != null,
    enter =
      slideInVertically(
        initialOffsetY = { it / 2 },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
      ) + scaleIn(initialScale = 0.92f) + fadeIn(),
    exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
    modifier = modifier,
  ) {
    if (result != null) {
      val containerColor = if (result.success) SuccessGreen else ErrorCrimson
      Surface(
        onClick = onDismiss,
        color = containerColor,
        contentColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth().testTag("scan_result_card"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector =
              if (result.success) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
            contentDescription = if (result.success) "Succès" else "Refusé",
            tint = Color.White,
            modifier = Modifier.size(42.dp),
          )
          Spacer(modifier = Modifier.width(16.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (result.success) "SUCCÈS" else "REFUSÉ",
              style = MaterialTheme.typography.labelLarge,
              color = Color.White.copy(alpha = 0.85f),
            )
            Text(
              text = result.message,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
            if (!result.eventName.isNullOrBlank()) {
              Text(
                text = "Événement : ${result.eventName}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.padding(top = 3.dp),
              )
            }
            if (!ticketCode.isNullOrBlank()) {
              Text(
                text = "Billet : $ticketCode",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.padding(top = 2.dp),
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("dismiss_result_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.close_cd),
              tint = Color.White.copy(alpha = 0.85f),
            )
          }
        }
      }
    }
  }
}
