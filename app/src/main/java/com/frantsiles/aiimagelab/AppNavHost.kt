package com.frantsiles.aiimagelab

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.frantsiles.aiimagelab.feature.editor.EditorRoute
import com.frantsiles.aiimagelab.feature.lab.LabRoute

/** Rutas de la app. Los features no conocen la navegación: reciben callbacks. */
private object Routes {
    const val EDITOR = "editor"
    const val LAB = "lab"
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.EDITOR) {
        composable(Routes.EDITOR) {
            EditorRoute(onOpenLab = { navController.navigate(Routes.LAB) })
        }
        composable(Routes.LAB) {
            LabRoute(onBack = { navController.popBackStack() })
        }
    }
}
