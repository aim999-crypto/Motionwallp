package com.motionwall.app.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.motionwall.app.AppViewModel
import com.motionwall.app.BuildConfig
import com.motionwall.app.openLiveWallpaperPreview
import com.motionwall.app.render.MotionController
import com.motionwall.app.util.BitmapUtils
import com.motionwall.app.util.computeCrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val pageModifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavController) {
    val ctx = LocalContext.current
    val wallpapers by vm.wallpapers.collectAsState()
    val active by vm.activeId.collectAsState()
    val modelReady = remember { vm.models.isInstalled() }
    val bundled = remember { vm.models.hasBundledAsset() }
    val motionOk = remember { MotionController.isAvailable(ctx) }
    val activeName = wallpapers.firstOrNull { it.id == active }?.name

    Column(pageModifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("MOTIONWALL", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
        Text("Turn any photo into a tilt-reactive depth wallpaper.", color = Lavender)
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Create a wallpaper", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Pick a photo, crop it, let the on-device AI estimate depth, preview, apply.", color = Lavender)
            NeonButton("Create new", { nav.navigate("create") }, Modifier.fillMaxWidth())
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Active wallpaper", fontWeight = FontWeight.Bold)
            Text(activeName ?: "None selected yet", color = Lavender)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (active.isNotEmpty() && activeName != null) {
                    NeonButton("Apply", { openLiveWallpaperPreview(ctx) }, Modifier.weight(1f))
                }
                GhostButton("Gallery (${wallpapers.size})", { nav.navigate("gallery") }, Modifier.weight(1f))
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Status", fontWeight = FontWeight.Bold)
            Text(
                when {
                    modelReady -> "AI model: installed (offline ready)"
                    bundled -> "AI model: bundled, unpacks on first use"
                    BuildConfig.MODEL_SHA256.isNotBlank() -> "AI model: downloads on first use"
                    else -> "AI model: not available in this build"
                }, color = Lavender
            )
            Text(if (motionOk) "Motion sensor: available" else "Motion sensor: none (touch + sway only)", color = Lavender)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Settings", { nav.navigate("settings") }, Modifier.weight(1f))
            GhostButton("About", { nav.navigate("about") }, Modifier.weight(1f))
        }
    }
}

@Composable
fun CreateScreen(vm: AppViewModel, nav: NavController) {
    val draft by vm.draft.collectAsState()
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickImage(uri)
    }
    val dm = ctx.resources.displayMetrics
    val aspect = dm.widthPixels / dm.heightPixels.toFloat()
    val bmp: Bitmap? = draft
    val crop = remember(bmp) { CropState() }

    Column(pageModifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Create") { nav.popBackStack() }
        if (bmp == null) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Choose a photo", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Portraits, pets and scenes with a clear subject work best.", color = Lavender)
                NeonButton("Pick from gallery", {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, Modifier.fillMaxWidth())
                GhostButton("Try the built-in sample scene", { vm.useSample() }, Modifier.fillMaxWidth())
            }
        } else {
            Text("Position and zoom: the frame matches your screen shape.", color = Lavender)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CropView(bmp, crop, Modifier.height(420.dp).aspectRatio(aspect))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Change photo", { vm.clearDraft() }, Modifier.weight(1f))
                NeonButton("Generate depth", {
                    val r = computeCrop(bmp.width, bmp.height, crop.vw, crop.vh, crop.zoom, crop.ox, crop.oy)
                    vm.generate(r)
                    nav.navigate("processing")
                }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ProcessingScreen(vm: AppViewModel, nav: NavController) {
    val p by vm.proc.collectAsState()
    LaunchedEffect(p.entryId) {
        val id = p.entryId
        if (id != null) {
            vm.clearDraft()
            nav.navigate("preview/$id") { popUpTo("create") { inclusive = true } }
            vm.resetProc()
        }
    }
    val inf = rememberInfiniteTransition(label = "orb")
    val scale by inf.animateFloat(
        initialValue = 0.85f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orbScale"
    )
    Column(pageModifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (p.error == null) {
            Box(
                Modifier.size(140.dp).graphicsLayer(scaleX = scale, scaleY = scale).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Neon, Violet, Color.Transparent)))
            )
            Spacer(Modifier.height(32.dp))
            Text(p.label.ifEmpty { "Starting" }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(progress = { p.progress }, Modifier.fillMaxWidth(0.8f), color = Violet)
            Spacer(Modifier.height(8.dp))
            Text("${(p.progress * 100).toInt()}%", color = Lavender)
            Spacer(Modifier.height(28.dp))
            GhostButton("Cancel", { vm.cancelGenerate(); nav.popBackStack() })
        } else {
            Text("Something went wrong", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(p.error ?: "", color = Lavender)
            Spacer(Modifier.height(24.dp))
            NeonButton("Back", { vm.resetProc(); nav.popBackStack() })
        }
    }
}

@Composable
fun PreviewScreen(vm: AppViewModel, nav: NavController, id: String) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsState()
    var mode by remember { mutableIntStateOf(0) }
    val es3 = remember { supportsEs3(ctx) }
    Column(pageModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenHeader("Preview") { nav.popBackStack() }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.Black)) {
            if (es3) GlPreview(id, mode, s, Modifier.fillMaxSize())
            else Text("This device does not support OpenGL ES 3.0, so live preview is unavailable.",
                Modifier.padding(20.dp), color = Lavender)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Live", "Original", "Depth map").forEachIndexed { i, label ->
                FilterChip(selected = mode == i, onClick = { mode = i }, label = { Text(label) })
            }
        }
        LabeledSlider("Motion intensity", s.intensity) { v -> vm.updateSettings { it.copy(intensity = v) } }
        LabeledSlider("Parallax depth", s.depth) { v -> vm.updateSettings { it.copy(depth = v) } }
        NeonButton("Set as live wallpaper", {
            vm.setActive(id)
            openLiveWallpaperPreview(ctx)
        }, Modifier.fillMaxWidth())
        Text("Android asks whether to use it on Home, Lock or both; lock-screen support depends on your phone.",
            color = Lavender, fontSize = 12.sp)
    }
}

@Composable
fun GalleryScreen(vm: AppViewModel, nav: NavController) {
    val ctx = LocalContext.current
    val list by vm.wallpapers.collectAsState()
    val trash by vm.trash.collectAsState()
    val active by vm.activeId.collectAsState()
    LaunchedEffect(Unit) { vm.refresh() }
    LazyColumn(pageModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("Gallery") { nav.popBackStack() } }
        if (list.isEmpty()) item { Text("No wallpapers yet. Create one from the home screen.", color = Lavender) }
        items(list, key = { it.id }) { w ->
            val thumb by produceState<Bitmap?>(null, w.id) {
                value = withContext(Dispatchers.IO) { BitmapUtils.decodeThumb(vm.store.photoFile(w.id), 400) }
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val t = thumb
                    if (t != null) Image(t.asImageBitmap(), null, Modifier.width(80.dp).height(142.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(w.name, fontWeight = FontWeight.Bold)
                        if (w.id == active) Text("● Active", color = Neon)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton("Preview", { nav.navigate("preview/${w.id}") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton("Use", { vm.setActive(w.id); openLiveWallpaperPreview(ctx) })
                            GhostButton("Delete", { vm.delete(w.id) })
                        }
                    }
                }
            }
        }
        if (trash.isNotEmpty()) {
            item { Text("Recently deleted", fontWeight = FontWeight.Bold) }
            items(trash, key = { "t" + it.id }) { w ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(w.name)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton("Restore", { vm.restore(w.id) })
                        GhostButton("Delete forever", { vm.deleteForever(w.id) })
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, nav: NavController) {
    val s by vm.settings.collectAsState()
    Column(pageModifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Settings") { nav.popBackStack() }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Motion", fontWeight = FontWeight.Bold)
            LabeledSlider("Motion intensity", s.intensity) { v -> vm.updateSettings { it.copy(intensity = v) } }
            LabeledSlider("Parallax depth", s.depth) { v -> vm.updateSettings { it.copy(depth = v) } }
            LabeledSlider("Gyroscope sensitivity", s.sensitivity) { v -> vm.updateSettings { it.copy(sensitivity = v) } }
            SwitchRow("Touch interaction", s.touch, { v -> vm.updateSettings { it.copy(touch = v) } })
            SwitchRow("Cinematic camera sway", s.cinematic, { v -> vm.updateSettings { it.copy(cinematic = v) } })
            SwitchRow("Invert horizontal motion", s.invertX, { v -> vm.updateSettings { it.copy(invertX = v) } })
            SwitchRow("Invert vertical motion", s.invertY, { v -> vm.updateSettings { it.copy(invertY = v) } })
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Look", fontWeight = FontWeight.Bold)
            LabeledSlider("Cinematic vignette", s.vignette) { v -> vm.updateSettings { it.copy(vignette = v) } }
            LabeledSlider("Ambient glow", s.glow) { v -> vm.updateSettings { it.copy(glow = v) } }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Performance", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60).forEach { f ->
                    FilterChip(selected = s.fps == f, onClick = { vm.updateSettings { it.copy(fps = f) } }, label = { Text("$f FPS") })
                }
            }
            SwitchRow("Battery saver (30 FPS, no sway or glow)", s.batterySaver, { v -> vm.updateSettings { it.copy(batterySaver = v) } })
            SwitchRow("Try NNAPI for AI (falls back to CPU)", s.nnapi, { v -> vm.updateSettings { it.copy(nnapi = v) } })
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Online depth (optional)", fontWeight = FontWeight.Bold)
            Text(
                if (s.onlineConfigured) "Endpoint configured. Photos are sent to it only when the switch is on."
                else "Disabled: no HTTPS endpoint configured. On-device AI is used.", color = Lavender
            )
            OutlinedTextField(
                value = s.onlineEndpoint, onValueChange = { v -> vm.updateSettings { it.copy(onlineEndpoint = v.trim()) } },
                label = { Text("HTTPS endpoint") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = s.onlineToken, onValueChange = { v -> vm.updateSettings { it.copy(onlineToken = v.trim()) } },
                label = { Text("Bearer token (optional)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
            )
            SwitchRow("Use online depth", s.useOnline && s.onlineConfigured,
                { v -> vm.updateSettings { it.copy(useOnline = v) } }, enabled = s.onlineConfigured)
        }
        GhostButton("Reset to defaults", {
            vm.updateSettings { com.motionwall.app.data.MotionSettings(onlineEndpoint = it.onlineEndpoint, onlineToken = it.onlineToken) }
        }, Modifier.fillMaxWidth())
    }
}

@Composable
fun AboutScreen(vm: AppViewModel, nav: NavController) {
    val ctx = LocalContext.current
    val gl = remember {
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.glEsVersion
    }
    Column(pageModifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("About") { nav.popBackStack() }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("MOTIONWALL 1.0.0", fontWeight = FontWeight.Bold)
            Text("OpenGL ES on this device: $gl", color = Lavender)
            Text("Model installed: ${if (vm.models.isInstalled()) "yes" else "not yet"}", color = Lavender)
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("AI model", fontWeight = FontWeight.Bold)
            Text("Depth Anything V2 Small (ONNX) by the Depth Anything team, licensed Apache-2.0. " +
                "Run locally with ONNX Runtime Mobile (MIT). Input 518×518 RGB, output relative inverse depth.", color = Lavender)
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Honest limitations", fontWeight = FontWeight.Bold)
            Text("• This is 2.5D parallax from a single photo, not true volumetric 3D.\n" +
                "• Depth is estimated, relative and sometimes wrong (glass, mirrors, thin objects).\n" +
                "• Areas hidden behind foreground objects are not reconstructed, so strong settings can stretch edges.\n" +
                "• Lock-screen use depends on your phone maker.\n" +
                "• Some launchers do not forward touches to wallpapers.", color = Lavender)
        }
    }
}
