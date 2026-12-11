package br.org.educacao.mobile

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import br.org.educacao.mobile.core.designsystem.LearningJTheme
import br.org.educacao.mobile.features.home.HomeScreen
import kotlinx.serialization.Serializable

@Serializable
object Home

@Composable
fun App() {
    LearningJTheme {
        val navController = rememberNavController()
        NavHost(navController = navController, startDestination = Home) {
            composable<Home> {
                HomeScreen()
            }
        }
    }
}
