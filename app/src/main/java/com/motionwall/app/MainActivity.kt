package com.motionwall.app

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.motionwall.app.ui.AboutScreen
import com.motionwall.app.ui.CinematicBackground
import com.motionwall.app.ui.CreateScreen
import com.motionwall.app.ui.GalleryScreen
import com.motionwall.app.ui.HomeScreen
import com.motionwall.app.ui.MotionWallTheme
import com.motionwall.app.ui.PreviewScreen
import com.motionwall.app.ui.ProcessingScreen
import com.motionwall.app.ui.SettingsScreen
import com.motionwall.app.wallpaper.MotionWallService

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MotionWallTheme {
                CinematicBackground { AppNav(vm) }
            }
        }
    }
}

/** Opens the system live-wallpaper preview where the user confirms Home / Lock / Both (OEM dependent). */
fun openLiveWallpaperPreview(ctx: Context) {
    val comp = ComponentName(ctx, MotionWallService::class.java)
    val change = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, comp)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(change)
    } catch (e: ActivityNotFoundException) {
        try {
            ctx.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Toast.makeText(ctx, "Choose MOTIONWALL from the list", Toast.LENGTH_LONG).show()
        } catch (e2: ActivityNotFoundException) {
            Toast.makeText(ctx, "This device has no live wallpaper picker", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun AppNav(vm: AppViewModel) {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val msg by vm.message.collectAsState()
    LaunchedEffect(msg) {
        msg?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.clearMessage() }
    }
    NavHost(
        navController = nav,
        startDestination = "home",
        modifier = Modifier.fillMaxSize().systemBarsPadding(),
        enterTransition = { fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 14 } },
        exitTransition = { fadeOut(tween(200)) },
        popEnterTransition = { fadeIn(tween(350)) },
        popExitTransition = { fadeOut(tween(200)) + slideOutVertically(tween(250)) { it / 14 } }
    ) {
        composable("home") { HomeScreen(vm, nav) }
        composable("gallery") { GalleryScreen(vm, nav) }
        composable("create") { CreateScreen(vm, nav) }
        composable("processing") { ProcessingScreen(vm, nav) }
        composable("preview/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
            PreviewScreen(vm, nav, e.arguments?.getString("id") ?: "")
        }
        composable("settings") { SettingsScreen(vm, nav) }
        composable("about") { AboutScreen(vm, nav) }
    }
}
