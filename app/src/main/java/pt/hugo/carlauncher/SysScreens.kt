package pt.hugo.carlauncher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

/** Atalhos para ecrãs de definições do Android. */
object SysScreens {
    private fun go(ctx: Context, vararg intents: Intent) {
        for (i in intents) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return
            } catch (_: Exception) {}
        }
        Toast.makeText(ctx, "Este rádio não tem este ecrã de definições", Toast.LENGTH_LONG).show()
    }

    fun openNotificationAccess(ctx: Context) = go(
        ctx,
        Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"),
        Intent(Settings.ACTION_SETTINGS),
    )

    fun openOverlayPermission(ctx: Context) = go(
        ctx,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)),
        Intent(Settings.ACTION_SETTINGS),
    )

    fun openHomeChooser(ctx: Context) = go(
        ctx,
        Intent(Settings.ACTION_HOME_SETTINGS),
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
    )
}
