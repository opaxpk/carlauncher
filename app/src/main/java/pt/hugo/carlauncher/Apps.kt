package pt.hugo.carlauncher

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.widget.Toast

object Apps {
    fun launchable(ctx: Context): List<ResolveInfo> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
    }

    fun label(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg }

    /** Abre uma app pelo nome do pacote. Devolve false se não existir. */
    fun open(ctx: Context, pkg: String): Boolean {
        if (pkg.isEmpty()) return false
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) {
            Toast.makeText(ctx, "App não encontrada: $pkg", Toast.LENGTH_LONG).show()
            return false
        }
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
