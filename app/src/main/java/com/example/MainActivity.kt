package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.ClientScannerScreen
import com.example.ui.screens.RoleSelectionScreen
import com.example.ui.theme.BilletLanTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      BilletLanTheme {
        val navController = rememberNavController()
        NavHost(
          navController = navController,
          startDestination = ROUTE_ROLE_SELECTION,
        ) {
          composable(ROUTE_ROLE_SELECTION) {
            RoleSelectionScreen(
              onSelectAdmin = { navController.navigate(ROUTE_ADMIN) },
              onSelectClient = { navController.navigate(ROUTE_CLIENT) },
            )
          }
          composable(ROUTE_ADMIN) {
            AdminScreen(onBack = { navController.popBackStack() })
          }
          composable(ROUTE_CLIENT) {
            ClientScannerScreen(onBack = { navController.popBackStack() })
          }
        }
      }
    }
  }

  companion object {
    const val ROUTE_ROLE_SELECTION = "role_selection"
    const val ROUTE_ADMIN = "admin_screen"
    const val ROUTE_CLIENT = "client_scanner_screen"
  }
}
