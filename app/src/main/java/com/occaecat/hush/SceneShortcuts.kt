package com.occaecat.hush

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.widget.Toast
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.occaecat.hush.scenes.Scene
import com.occaecat.hush.scenes.SceneStore
import com.occaecat.hush.scenes.Scenes
import com.occaecat.hush.ui.SceneIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Scenes on the home screen: a long press on Hush's icon lists the current device's scenes, and the scene editor can
 * pin one as an icon of its own. A shortcut does what a tap on the scene's chip does (on, or off again when it is
 * the active one) through [Scenes], so it reaches the headphones the same way and sends nothing a chip doesn't.
 */
object SceneShortcuts {
    const val ACTION = "com.occaecat.hush.action.SCENE"
    const val EXTRA_DEVICE = "device"
    const val EXTRA_SCENE = "scene"

    /** Launchers show four or five entries and the brand's own come first; more would never be seen. */
    const val MAX = 4

    data class Spec(val id: String, val device: String, val scene: String, val label: String, val icon: String)

    /** The shortcuts to publish for [device] (null: no device, so none): its first [max] named scenes, in order. */
    fun specs(device: String?, scenes: List<Scene>, max: Int = MAX): List<Spec> =
        if (device == null) emptyList()
        else scenes.filter { it.name.isNotBlank() }.take(max.coerceAtLeast(0)).map { spec(device, it) }

    fun spec(device: String, scene: Scene) = Spec(id(device, scene.id), device, scene.id, scene.name.trim(), scene.icon)

    /** Unique per device and scene: the same scene id on two devices must not share a pinned icon. */
    fun id(device: String, scene: String) = "scene:$device:$scene"

    /** Keeps the long-press list on the current device's scenes. */
    fun start(context: Context, scope: CoroutineScope) {
        val app = context.applicationContext
        scope.launch {
            combine(DeviceModules.current, SceneStore.config) { device, config ->
                val scenes = device?.let { d -> SceneStore.device(config, d.key, DeviceModules.controller(d)).scenes }.orEmpty()
                specs(device?.key, scenes)
            }.distinctUntilChanged().collect { list ->
                runCatching { ShortcutManagerCompat.setDynamicShortcuts(app, list.map { info(app, it) }) }
            }
        }
    }

    fun canPin(context: Context): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** Asks the launcher to put [scene] on the home screen; the launcher shows its own confirmation. */
    fun pin(context: Context, device: String, scene: Scene): Boolean =
        runCatching { ShortcutManagerCompat.requestPinShortcut(context, info(context, spec(device, scene)), null) }.getOrDefault(false)

    private fun info(context: Context, s: Spec): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, s.id)
            .setShortLabel(s.label)
            .setIcon(IconCompat.createWithAdaptiveBitmap(glyph(context, SceneIcons[s.icon] ?: SceneIcons.getValue("star"))))
            .setIntent(
                Intent(context, SceneShortcutActivity::class.java).setAction(ACTION)
                    .putExtra(EXTRA_DEVICE, s.device).putExtra(EXTRA_SCENE, s.scene),
            )
            .build()

    /** The scene's icon on the app icon's background, sized as an adaptive icon (the glyph inside the safe zone). */
    private fun glyph(context: Context, icon: ImageVector): Bitmap {
        val side = (108 * context.resources.displayMetrics.density).toInt().coerceAtLeast(108)
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(context.getColor(com.occaecat.hush.ui.R.color.icon_bg))
        // The icon's own pair: the wallpaper's light accent under its dark one.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(android.R.color.system_accent1_800) }
        val size = side * 0.34f
        canvas.translate((side - size) / 2f, (side - size) / 2f)
        canvas.scale(size / icon.viewportWidth, size / icon.viewportHeight)
        fun draw(node: VectorNode) {
            when (node) {
                is VectorPath -> canvas.drawPath(PathParser().addPathNodes(node.pathData).toPath().asAndroidPath(), paint)
                is VectorGroup -> node.forEach(::draw)
            }
        }
        draw(icon.root)
        return bitmap
    }
}

/** Where a scene shortcut lands: switches the scene, says so, and is gone. Nothing is drawn. */
class SceneShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        run(intent)
        finish()
    }

    private fun run(intent: Intent?) {
        val key = intent?.getStringExtra(SceneShortcuts.EXTRA_DEVICE) ?: return
        val id = intent.getStringExtra(SceneShortcuts.EXTRA_SCENE) ?: return
        val device = DeviceModules.devices.value.firstOrNull { it.key == key }
        val c = device?.let(DeviceModules::controller)
        val scene = c?.let { SceneStore.device(SceneStore.config.value, key, it).scenes.firstOrNull { s -> s.id == id } }
        val text = when {
            // The device or the scene was removed after the icon was pinned.
            c == null || scene == null -> getString(R.string.shortcut_scene_gone)
            !c.state.value.connected -> {
                // Like a widget tapped while disconnected: try to connect, and say why nothing changed.
                AppExit.reopened()
                c.reconnect()
                getString(R.string.shortcut_scene_not_connected, device.name)
            }
            else -> {
                val wasOn = Scenes.active.value[key] == id
                Scenes.toggle(key, c, scene)
                getString(if (wasOn) R.string.shortcut_scene_off else R.string.shortcut_scene_on, scene.name)
            }
        }
        Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
    }
}
