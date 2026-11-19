package com.bookshelfscanner.ui

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.bookshelfscanner.ui.camera.CameraScreen
import com.bookshelfscanner.ui.detail.BookDetailScreen
import com.bookshelfscanner.ui.library.LibraryScreen
import com.bookshelfscanner.ui.results.ResultsScreen
import com.bookshelfscanner.ui.scan.ScanningScreen

private const val ROUTE_CAMERA = "camera"
private const val ROUTE_SCANNING = "scanning"
private const val ROUTE_RESULTS = "results"
private const val ROUTE_DETAIL = "detail"
private const val ROUTE_LIBRARY = "library"

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val viewModel: ScanViewModel = hiltViewModel()

    NavHost(navController = navController, startDestination = ROUTE_CAMERA) {
        composable(ROUTE_CAMERA) {
            CameraScreen(
                viewModel = viewModel,
                onCaptured = { navController.navigate(ROUTE_SCANNING) },
                onOpenLibrary = { navController.navigate(ROUTE_LIBRARY) }
            )
        }
        composable(ROUTE_SCANNING) {
            ScanningScreen(
                viewModel = viewModel,
                onDone = {
                    navController.navigate(ROUTE_RESULTS) {
                        popUpTo(ROUTE_CAMERA)
                    }
                },
                onRetry = {
                    viewModel.resetScan()
                    navController.popBackStack(ROUTE_CAMERA, inclusive = false)
                }
            )
        }
        composable(ROUTE_RESULTS) {
            ResultsScreen(
                viewModel = viewModel,
                onBookClick = { book ->
                    viewModel.selectBook(book)
                    navController.navigate(ROUTE_DETAIL)
                },
                onScanAnother = {
                    viewModel.resetScan()
                    navController.navigate(ROUTE_CAMERA) {
                        popUpTo(ROUTE_CAMERA) { inclusive = true }
                    }
                },
                onOpenLibrary = { navController.navigate(ROUTE_LIBRARY) }
            )
        }
        composable(ROUTE_DETAIL) {
            BookDetailScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(ROUTE_LIBRARY) {
            LibraryScreen(
                viewModel = viewModel,
                onBookClick = { book ->
                    viewModel.selectBook(book)
                    navController.navigate(ROUTE_DETAIL)
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
