package com.autounlock.aa

import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.autounlock.aa.ui.TechnicalActivity

/** AutoUnlock's one page, in the Leopard technical UI: a device table, live status, and the rundown. */
class MainActivity : TechnicalActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = buildPage(
            "AutoUnlock",
            "Gets Android Auto past Communication error 8",
        )

        // ---- Device table ----
        column.addView(deviceTable(), gap(20))

        // ---- Status ----
        column.addView(header("Status"), gap(28))
        val moduleRow = StatusRow("Xposed module").also { column.addView(it.view, gap(6)) }
        val aaRow = StatusRow("Android Auto").also { column.addView(it.view, gap(2)) }

        if (isModuleActive()) {
            moduleRow.set(Dot.GOOD, "Active and hooking Android Auto")
        } else {
            moduleRow.set(Dot.UNKNOWN, "Enable in Vector and scope it to Android Auto - tick AutoUnlock too to light this green")
        }
        if (aaVersion() != null) aaRow.set(Dot.GOOD, "Installed") else aaRow.set(Dot.BAD, "Not installed")

        // ---- Setup ----
        column.addView(header("Setup"), gap(28))
        column.addView(
            text(
                "- open your Xposed module manager\n" +
                    "- enable AutoUnlock\n" +
                    "- select and apply Android Auto in the scope\n" +
                    "- Force stop it before connecting to your car with the engine running.",
                14f, dim = true,
            ),
            gap(8),
        )

        // ---- If it still fails ----
        column.addView(header("If it still fails"), gap(28))
        column.addView(
            text(
                "Check your Xposed manager\u2019s log section for lines tagged AutoUnlock, and submit them to GH issues.\n" +
                    "If the car never shows a screen, it could be a faulty cable or port.",
                14f, dim = true,
            ),
            gap(8),
        )
    }

    /** Appdate's two-column table: what AutoUnlock is working with. */
    private fun deviceTable(): View {
        val rows = listOf(
            "Android Auto" to (aaVersion() ?: "Not installed"),
            "Android" to Build.VERSION.RELEASE,
            "Module" to versionName(),
            "Scope" to "Android Auto",
        )
        val line = { View(this).apply { setBackgroundColor(0x33888888) } }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = 12.dp.toFloat()
                setStroke(1.dp, 0x33888888)
            }
            fun row(left: String, right: String, head: Boolean) = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(14.dp, 10.dp, 14.dp, 10.dp)
                addView(
                    text(left, if (head) 13f else 16f, bold = head, dim = head),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
                addView(
                    text(right, if (head) 13f else 16f, bold = head, dim = head).apply { gravity = Gravity.END },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
            }
            addView(row("STATUS", "VALUE", head = true))
            for ((k, v) in rows) {
                addView(line(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.dp))
                addView(row(k, v, head = false))
            }
        }
    }

    private fun aaVersion(): String? = runCatching {
        packageManager.getPackageInfo("com.google.android.projection.gearhead", 0).versionName
    }.getOrNull()

    private fun versionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
    }.getOrNull() ?: "1.0"

    /** Returns false here; the module replaces this with true inside its own process when active. */
    private fun isModuleActive(): Boolean = false
}
