package pt.hugo.carlauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Gaveta de apps. Com o extra PICK serve para escolher a app de CarPlay ou de Bluetooth. */
class AppsActivity : Activity() {
    companion object { const val PICK = "pick" }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pick = intent.getStringExtra(PICK)
        val apps = Apps.launchable(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D10"))
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val back = TextView(this).apply {
            text = "‹ Voltar"
            textSize = 18f
            setTextColor(Color.parseColor("#5CC8FF"))
            minHeight = dp(48)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(20), 0)
            setOnClickListener { finish() }
        }
        val title = TextView(this).apply {
            text = when (pick) {
                "carplay" -> "Escolhe a app de CarPlay (ex.: ZLink, Autokit)"
                "bt" -> "Escolhe a app de Bluetooth / música do rádio"
                "map" -> "Escolhe a app de mapas (ex.: Google Maps, Waze)"
                else -> "Apps"
            }
            textSize = 20f
            setTextColor(Color.parseColor("#E9EDF1"))
        }
        header.addView(back); header.addView(title)
        root.addView(header)

        val grid = GridView(this).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = dp(120)
            verticalSpacing = dp(10)
            horizontalSpacing = dp(10)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            adapter = Adapter(apps)
            setOnItemClickListener { _, _, pos, _ ->
                val pkg = apps[pos].activityInfo.packageName
                when (pick) {
                    "carplay" -> { Prefs.carplayApp = pkg; finish() }
                    "bt" -> { Prefs.bluetoothApp = pkg; finish() }
                    "map" -> { Prefs.mapApp = pkg; finish() }
                    else -> {
                        val ai = apps[pos].activityInfo
                        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(ai.packageName, ai.name)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
                        finish()
                    }
                }
            }
        }
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(10) })
        setContentView(root)
    }

    private inner class Adapter(val items: List<ResolveInfo>) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(p: Int) = items[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
            val cell = (convert as? LinearLayout) ?: LinearLayout(this@AppsActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setBackgroundResource(R.drawable.tile)
                addView(ImageView(context), LinearLayout.LayoutParams(dp(56), dp(56)))
                addView(TextView(context).apply {
                    textSize = 14f
                    setTextColor(Color.parseColor("#E9EDF1"))
                    gravity = Gravity.CENTER
                    maxLines = 2
                    setPadding(0, dp(6), 0, 0)
                })
            }
            val ri = items[p]
            (cell.getChildAt(0) as ImageView).setImageDrawable(ri.loadIcon(packageManager))
            (cell.getChildAt(1) as TextView).text = ri.loadLabel(packageManager)
            return cell
        }
    }
}
