package com.frantsiles.aiimagelab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.frantsiles.aiimagelab.feature.editor.EditorRoute
import com.frantsiles.aiimagelab.feature.generate.GenerateRoute
import com.frantsiles.aiimagelab.feature.lab.LabRoute
import kotlinx.coroutines.flow.Flow

/** Rutas de la app. Los features no conocen la navegación: reciben callbacks. */
private object Routes {
    const val EDITOR = "editor"
    const val LAB = "lab"
    const val GENERATE = "generate"
}

/** @param shareArrivals emite cuando llegan fotos compartidas: se vuelve al editor, que las abre. */
@Composable
fun AppNavHost(shareArrivals: Flow<Unit>) {
    val navController = rememberNavController()
    LaunchedEffect(navController, shareArrivals) {
        shareArrivals.collect { navController.popBackStack(Routes.EDITOR, inclusive = false) }
    }
    NavHost(navController = navController, startDestination = Routes.EDITOR) {
        composable(Routes.EDITOR) {
            EditorRoute(
                onOpenLab = { navController.navigate(Routes.LAB) },
                onOpenGenerate = { navController.navigate(Routes.GENERATE) },
            )
        }
        composable(Routes.GENERATE) {
            GenerateRoute(
                onBack = { navController.popBackStack() },
                // El editor ya recibió la imagen por la bandeja de entrada: solo hay que volver
                onOpenEditor = { navController.popBackStack(Routes.EDITOR, inclusive = false) },
            )
        }
        composable(Routes.LAB) {
            LabRoute(onBack = { navController.popBackStack() })
        }
    }
}
