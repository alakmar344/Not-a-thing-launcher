package com.nothinglauncher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.provider.OpenableColumns
import android.text.InputType
import android.text.TextUtils
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.security.BackupCrypto
import com.nothinglauncher.security.DeviceAuthGate
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Arrays

/**
 * Backup/restore (`.nothing.json`) and curated one-tap aesthetic + functional presets.
 */
object SetupBackupManager {

    const val REQ_EXPORT_BACKUP = 1301
    const val REQ_IMPORT_BACKUP = 1302

    private val FALLBACK_VERSION = BuildConfig.VERSION_NAME
    private const val OP_EXPORT = "backup_export"
    private const val OP_IMPORT = "backup_import"

    private fun exportFilename(context: Context): String {
        val ver = try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() } ?: FALLBACK_VERSION
        } catch (_: Exception) {
            FALLBACK_VERSION
        }
        return "not-a-thing-v$ver-setup.json"
    }

    private val ioExecutor by lazy {
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "nt-backup-io").apply { isDaemon = true }
        }
    }
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private data class PendingExportSpec(
        val includeVault: Boolean,
        val passphrase: CharArray?
    ) : DeviceAuthGate.DisposablePayload {
        override fun dispose() {
            passphrase?.let { Arrays.fill(it, '\u0000') }
        }
    }

    internal data class BackupInspection(
        val schemaVersion: Int,
        val hasEncryptedVault: Boolean,
        val hasLegacyPlaintextHidden: Boolean
    )

    @Volatile private var activeExportToken: String? = null
    @Volatile private var activeImportToken: String? = null

    enum class Preset(
        val id: String,
        val titleRes: Int,
        val subtitleRes: Int
    ) {
        TELEMETRY("telemetry", R.string.nt_preset_telemetry_v14, R.string.nt_preset_telemetry_sub),
        MONOLITH("monolith", R.string.nt_preset_monolith, R.string.nt_preset_monolith_sub),
        COMMAND("command", R.string.nt_preset_command, R.string.nt_preset_command_sub),
        STUDIO("studio", R.string.nt_preset_studio, R.string.nt_preset_studio_sub)
    }

    fun applyPreset(context: Context, preset: Preset) {
        val p = NothingPrefs.get(context)
        p.editBatch {
            when (preset) {
                Preset.TELEMETRY -> {
                    background = NothingPrefs.Background.DOTS
                    accentPalette = AccentTheme.Palette.RED
                    showSeconds = true
                    hideHomeLabels = false
                    showSearchPill = true
                    drawerLayoutMode = NothingPrefs.DrawerLayoutMode.GRID
                    tactileSound = false
                    nightDimDots = false
                    focusMode = false
                    iconShape = NothingPrefs.IconShape.SQUIRCLE
                    AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.DARK)
                    NothingIconLogic.applyStyle(context, NothingPrefs.IconStyle.COLOR)
                }
                Preset.MONOLITH -> {
                    background = NothingPrefs.Background.BLACK
                    accentPalette = AccentTheme.Palette.MONO
                    showSeconds = false
                    hideHomeLabels = true
                    showSearchPill = false
                    drawerLayoutMode = NothingPrefs.DrawerLayoutMode.LIST
                    tactileSound = false
                    nightDimDots = true
                    focusMode = true
                    iconShape = NothingPrefs.IconShape.CIRCLE
                    AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.CONTRAST)
                    NothingIconLogic.applyStyle(context, NothingPrefs.IconStyle.DOTS)
                }
                Preset.COMMAND -> {
                    background = NothingPrefs.Background.DOTS
                    accentPalette = AccentTheme.Palette.PHOSPHOR
                    showSeconds = true
                    hideHomeLabels = false
                    showSearchPill = true
                    drawerLayoutMode = NothingPrefs.DrawerLayoutMode.LIST
                    tactileSound = false
                    nightDimDots = false
                    focusMode = false
                    iconShape = NothingPrefs.IconShape.SQUIRCLE
                    AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.PAPER)
                    NothingIconLogic.applyStyle(context, NothingPrefs.IconStyle.MONO)
                }
                Preset.STUDIO -> {
                    background = NothingPrefs.Background.WALLPAPER
                    accentPalette = AccentTheme.Palette.DYNAMIC
                    showSeconds = true
                    hideHomeLabels = false
                    showSearchPill = true
                    drawerLayoutMode = NothingPrefs.DrawerLayoutMode.GRID
                    tactileSound = false
                    nightDimDots = false
                    focusMode = false
                    iconShape = NothingPrefs.IconShape.SQUIRCLE
                    AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.LIQUID)
                    NothingIconLogic.applyStyle(context, NothingPrefs.IconStyle.GLASS)
                }
            }
        }
        val (targetTheme, targetLook) = when (preset) {
            Preset.TELEMETRY -> com.nothinglauncher.core.data.BootPrefs.ThemeMode.DARK to com.nothinglauncher.core.data.BootPrefs.LookPreset.LUCENT
            Preset.MONOLITH -> com.nothinglauncher.core.data.BootPrefs.ThemeMode.BLACK to com.nothinglauncher.core.data.BootPrefs.LookPreset.CLASSIC
            Preset.COMMAND -> com.nothinglauncher.core.data.BootPrefs.ThemeMode.LIGHT to com.nothinglauncher.core.data.BootPrefs.LookPreset.CLASSIC
            Preset.STUDIO -> com.nothinglauncher.core.data.BootPrefs.ThemeMode.SYSTEM to com.nothinglauncher.core.data.BootPrefs.LookPreset.ADAPTIVE
        }
        com.nothinglauncher.core.data.LauncherDataStore.applySnapshot(context) { cur ->
            cur.copy(
                themeMode = targetTheme,
                lookPreset = targetLook,
                accentHueDeg = -1f,
            )
        }
        AccentTheme.notifyThemeChanged()
    }

    fun launchExport(activity: Activity) {
        val actRef = java.lang.ref.WeakReference(activity)
        val open: () -> Unit = {
            actRef.get()?.takeIf { !it.isFinishing && !it.isDestroyed }?.let { showExportOptionsDialog(it) }
        }
        DeviceAuthGate.authenticate(
            context = activity,
            title = activity.getString(R.string.nt_export_lock_title),
            subtitle = activity.getString(R.string.nt_export_lock_sub),
            onSuccess = open,
            onUnsecured = open
        )
    }

    fun launchImport(activity: Activity) {
        val actRef = java.lang.ref.WeakReference(activity)
        val open: () -> Unit = {
            actRef.get()?.takeIf { !it.isFinishing && !it.isDestroyed }?.let { startLockedImportPicker(it) }
        }
        DeviceAuthGate.authenticate(
            context = activity,
            title = activity.getString(R.string.nt_import_lock_title),
            subtitle = activity.getString(R.string.nt_import_lock_sub),
            onSuccess = open,
            onUnsecured = open
        )
    }

    fun handleActivityResult(
        activity: Activity,
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        onRestored: () -> Unit = {}
    ): Boolean {
        if (requestCode != REQ_EXPORT_BACKUP && requestCode != REQ_IMPORT_BACKUP) return false
        if (resultCode != Activity.RESULT_OK) {
            when (requestCode) {
                REQ_EXPORT_BACKUP -> clearPendingExport()
                REQ_IMPORT_BACKUP -> clearPendingImport()
            }
            return true
        }
        val uri: Uri = data?.data ?: run {
            when (requestCode) {
                REQ_EXPORT_BACKUP -> clearPendingExport()
                REQ_IMPORT_BACKUP -> clearPendingImport()
            }
            return true
        }
        return when (requestCode) {
            REQ_EXPORT_BACKUP -> {
                handleLockedExportResultAsync(activity, uri)
                true
            }
            REQ_IMPORT_BACKUP -> {
                handleLockedImportResultAsync(activity, uri, onRestored)
                true
            }
            else -> false
        }
    }

    private fun clearPendingExport() {
        val tok = activeExportToken.also { activeExportToken = null }
        val payload = DeviceAuthGate.revokeActionGrant(tok) as? PendingExportSpec
        payload?.dispose()
    }

    private fun clearPendingImport() {
        val tok = activeImportToken.also { activeImportToken = null }
        DeviceAuthGate.revokeActionGrant(tok)
    }

    private fun hardenPassphraseField(editText: EditText) {
        editText.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        editText.imeOptions = editText.imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            editText.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
    }

    private fun showExportOptionsDialog(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val d = activity.resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet)
            setPadding(pad, (14 * d).toInt(), pad, pad)
        }
        container.addView(View(activity).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * d).toInt()
            }
        })
        container.addView(TextView(activity).apply {
            setText(R.string.nt_export_dialog_title)
            textSize = 18f
            setTextColor(activity.getColor(R.color.text_primary))
        })

        var includeVault = false
        var handedOffToPicker = false
        val dialog = Sheets.create(activity, container)
        DeviceAuthGate.applySecureWindow(dialog)

        fun modeOption(titleRes: Int): LinearLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
            isClickable = true
            isFocusable = true
            Tactile.press(this)
            addView(TextView(activity).apply {
                setText(titleRes)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }

        val optSetup = modeOption(R.string.nt_export_mode_setup)
        val optEncrypted = modeOption(R.string.nt_export_mode_encrypted)
        container.addView(optSetup)
        container.addView(optEncrypted)

        container.addView(TextView(activity).apply {
            setText(R.string.nt_export_hidden_note)
            textSize = 12f
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        })

        val passBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, (8 * d).toInt(), 0, 0)
        }
        fun passField(hintRes: Int) = EditText(activity).apply {
            setHint(hintRes)
            hardenPassphraseField(this)
            setBackgroundResource(R.drawable.bg_tile_dark)
            setTextColor(activity.getColor(R.color.text_primary))
            setHintTextColor(activity.getColor(R.color.text_tertiary))
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * d).toInt() }
        }
        val etPass = passField(R.string.nt_export_passphrase_hint)
        val etConfirm = passField(R.string.nt_export_passphrase_confirm)
        val errorView = TextView(activity).apply {
            setTextColor(activity.getColor(R.color.nothing_red))
            textSize = 12f
            visibility = View.GONE
        }
        passBox.addView(etPass)
        passBox.addView(etConfirm)
        passBox.addView(errorView)
        container.addView(passBox)

        Sheets.addOnDismissListener(dialog) {
            etPass.text?.clear()
            etConfirm.text?.clear()
            if (!handedOffToPicker) clearPendingExport()
        }

        fun syncSelection() {
            optSetup.setBackgroundResource(if (!includeVault) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
            (optSetup.getChildAt(0) as TextView).setTextColor(
                activity.getColor(if (!includeVault) R.color.pill_active_text else R.color.text_primary)
            )
            optEncrypted.setBackgroundResource(if (includeVault) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
            (optEncrypted.getChildAt(0) as TextView).setTextColor(
                activity.getColor(if (includeVault) R.color.pill_active_text else R.color.text_primary)
            )
            passBox.visibility = if (includeVault) View.VISIBLE else View.GONE
            errorView.visibility = View.GONE
        }
        optSetup.setOnClickListener { Tactile.tick(it); includeVault = false; syncSelection() }
        optEncrypted.setOnClickListener { Tactile.tick(it); includeVault = true; syncSelection() }
        syncSelection()

        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val btnCancel = TextView(activity).apply {
            setText(android.R.string.cancel)
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.bg_pill_outline)
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            Tactile.press(this)
            setOnClickListener { dialog.dismiss() }
        }
        val btnContinue = TextView(activity).apply {
            setText(R.string.nt_export_continue)
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.bg_pill_white)
            setTextColor(activity.getColor(R.color.pill_active_text))
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            Tactile.press(this)
            setOnClickListener {
                val spec = if (includeVault) {
                    val p1 = etPass.text
                    val p2 = etConfirm.text
                    if (p1.length < BackupCrypto.MIN_PASSPHRASE_LEN) {
                        errorView.setText(R.string.nt_export_passphrase_short)
                        errorView.visibility = View.VISIBLE
                        return@setOnClickListener
                    }
                    if (!TextUtils.equals(p1, p2)) {
                        errorView.setText(R.string.nt_export_passphrase_mismatch)
                        errorView.visibility = View.VISIBLE
                        return@setOnClickListener
                    }
                    val chars = CharArray(p1.length) { p1[it] }
                    etPass.text?.clear()
                    etConfirm.text?.clear()
                    PendingExportSpec(includeVault = true, passphrase = chars)
                } else {
                    PendingExportSpec(includeVault = false, passphrase = null)
                }
                clearPendingExport()
                activeExportToken = DeviceAuthGate.mintActionGrant(OP_EXPORT, spec)
                handedOffToPicker = true
                dialog.dismiss()

                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    putExtra(Intent.EXTRA_TITLE, exportFilename(activity))
                }
                try {
                    @Suppress("DEPRECATION")
                    activity.startActivityForResult(intent, REQ_EXPORT_BACKUP)
                } catch (_: Exception) {
                    clearPendingExport()
                    Toast.makeText(activity, R.string.nt_cannot_open, Toast.LENGTH_SHORT).show()
                }
            }
        }
        actions.addView(btnCancel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(android.widget.Space(activity).apply { layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), 1) })
        actions.addView(btnContinue, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
        container.addView(actions)

        Sheets.showSafely(activity, dialog)
    }

    private fun startLockedImportPicker(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        clearPendingImport()
        activeImportToken = DeviceAuthGate.mintActionGrant(OP_IMPORT, null)
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain"))
        }
        try {
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, REQ_IMPORT_BACKUP)
        } catch (_: Exception) {
            clearPendingImport()
            Toast.makeText(activity, R.string.nt_cannot_open, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleLockedExportResultAsync(activity: Activity, uri: Uri) {
        val tok = activeExportToken.also { activeExportToken = null }
        val (granted, payload) = DeviceAuthGate.consumeActionGrant(tok, OP_EXPORT)
        val spec = payload as? PendingExportSpec
        if (!granted || spec == null) {
            spec?.dispose()
            Toast.makeText(activity, R.string.nt_backup_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val appCtx = activity.applicationContext ?: activity
        val actRef = java.lang.ref.WeakReference(activity)
        ioExecutor.execute {
            val ok = try {
                writeBackupToUri(appCtx, uri, if (spec.includeVault) spec.passphrase else null)
            } finally {
                spec.dispose()
            }
            mainHandler.post {
                val target = actRef.get()
                val toastCtx = if (target != null && !target.isFinishing && !target.isDestroyed) target else appCtx
                Toast.makeText(
                    toastCtx,
                    if (ok) R.string.nt_backup_exported else R.string.nt_backup_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun handleLockedImportResultAsync(activity: Activity, uri: Uri, onRestored: () -> Unit) {
        val tok = activeImportToken.also { activeImportToken = null }
        val (granted, _) = DeviceAuthGate.consumeActionGrant(tok, OP_IMPORT)
        if (!granted) {
            Toast.makeText(activity, R.string.nt_backup_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val appCtx = activity.applicationContext ?: activity
        val actRef = java.lang.ref.WeakReference(activity)
        ioExecutor.execute {
            val raw = readBoundedBackupText(appCtx, uri)
            val inspection = raw?.let { inspectBackup(it) }
            mainHandler.post {
                val act = actRef.get() ?: return@post
                if (act.isFinishing || act.isDestroyed) return@post
                if (raw == null || inspection == null) {
                    Toast.makeText(act, R.string.nt_backup_failed, Toast.LENGTH_SHORT).show()
                } else {
                    showAcceptDataDialog(act, raw, inspection, onRestored)
                }
            }
        }
    }

    internal fun inspectBackup(raw: String): BackupInspection? {
        if (raw.length > MAX_BACKUP_BYTES || !NothingPrefs.isSafeJsonDepth(raw)) return null
        return try {
            val dto = com.nothinglauncher.core.data.NtJson.decodeFromString<com.nothinglauncher.core.data.BackupEnvelopeHeaderDto>(raw)
            if (dto.version !in 1..1000) return null
            val encElem = dto.encryptedVault
            if (encElem != null && encElem !is kotlinx.serialization.json.JsonObject) return null
            val hasEncVault = encElem is kotlinx.serialization.json.JsonObject
            val legacyCount = dto.hiddenPackages.size
            BackupInspection(
                schemaVersion = dto.version,
                hasEncryptedVault = hasEncVault,
                hasLegacyPlaintextHidden = !hasEncVault && legacyCount > 0
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun showAcceptDataDialog(
        activity: Activity,
        raw: String,
        inspection: BackupInspection,
        onRestored: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val d = activity.resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet)
            setPadding(pad, (14 * d).toInt(), pad, pad)
        }
        container.addView(View(activity).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * d).toInt()
            }
        })
        container.addView(TextView(activity).apply {
            setText(R.string.nt_import_confirm_title)
            textSize = 18f
            setTextColor(activity.getColor(R.color.text_primary))
        })
        val sb = StringBuilder(activity.getString(R.string.nt_import_summary_setup, inspection.schemaVersion))
        when {
            inspection.hasEncryptedVault -> sb.append(activity.getString(R.string.nt_import_summary_vault_enc))
            inspection.hasLegacyPlaintextHidden -> sb.append(activity.getString(R.string.nt_import_summary_legacy_ignored))
            else -> sb.append(activity.getString(R.string.nt_import_summary_vault_kept))
        }
        container.addView(TextView(activity).apply {
            text = sb.toString()
            textSize = 13f
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding(0, (8 * d).toInt(), 0, (12 * d).toInt())
        })

        var etPass: EditText? = null
        var errorView: TextView? = null
        if (inspection.hasEncryptedVault) {
            etPass = EditText(activity).apply {
                setHint(R.string.nt_import_passphrase_hint)
                hardenPassphraseField(this)
                setBackgroundResource(R.drawable.bg_tile_dark)
                setTextColor(activity.getColor(R.color.text_primary))
                setHintTextColor(activity.getColor(R.color.text_tertiary))
                setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            }.also { container.addView(it) }
            errorView = TextView(activity).apply {
                setTextColor(activity.getColor(R.color.nothing_red))
                textSize = 12f
                visibility = View.GONE
                setPadding(0, (6 * d).toInt(), 0, 0)
            }.also { container.addView(it) }
        }

        val dialog = Sheets.create(activity, container)
        DeviceAuthGate.applySecureWindow(dialog)
        Sheets.addOnDismissListener(dialog) { etPass?.text?.clear() }

        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (16 * d).toInt() }
        }
        val btnCancel = TextView(activity).apply {
            setText(android.R.string.cancel)
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.bg_pill_outline)
            setTextColor(activity.getColor(R.color.text_secondary))
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            Tactile.press(this)
            setOnClickListener { dialog.dismiss() }
        }
        var importing = false
        val btnAccept = TextView(activity).apply {
            setText(R.string.nt_import_confirm_accept)
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.bg_pill_white)
            setTextColor(activity.getColor(R.color.pill_active_text))
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            Tactile.press(this)
            setOnClickListener {
                if (importing) return@setOnClickListener
                val pass = if (inspection.hasEncryptedVault) {
                    val editable = etPass?.text
                    if (editable != null) CharArray(editable.length) { editable[it] } else CharArray(0)
                } else null
                importing = true
                isEnabled = false
                alpha = 0.6f
                errorView?.visibility = View.GONE
                val appCtx = activity.applicationContext ?: activity
                val actRef = java.lang.ref.WeakReference(activity)
                ioExecutor.execute {
                    val status = try {
                        NothingPrefs.get(appCtx).importBackup(raw, pass, allowLegacyPlaintextVault = false)
                    } finally {
                        pass?.let { Arrays.fill(it, '\u0000') }
                    }
                    mainHandler.post {
                        importing = false
                        val act = actRef.get()
                        if (act == null || act.isFinishing || act.isDestroyed) return@post
                        isEnabled = true
                        alpha = 1f
                        when (status) {
                            NothingPrefs.ImportStatus.SUCCESS -> {
                                etPass?.text?.clear()
                                dialog.dismiss()
                                NothingIconLogic.applyStyle(act, NothingPrefs.get(act).iconStyle)
                                Toast.makeText(act, R.string.nt_backup_imported, Toast.LENGTH_SHORT).show()
                                onRestored()
                            }
                            NothingPrefs.ImportStatus.PASSPHRASE_REQUIRED,
                            NothingPrefs.ImportStatus.WRONG_PASSPHRASE -> {
                                errorView?.setText(R.string.nt_import_wrong_passphrase)
                                errorView?.visibility = View.VISIBLE
                            }
                            NothingPrefs.ImportStatus.INVALID_FORMAT -> {
                                etPass?.text?.clear()
                                dialog.dismiss()
                                Toast.makeText(act, R.string.nt_backup_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }
        actions.addView(btnCancel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(android.widget.Space(activity).apply { layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), 1) })
        actions.addView(btnAccept, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
        container.addView(actions)

        Sheets.showSafely(activity, dialog)
    }

    @JvmOverloads
    fun writeBackupToUri(context: Context, uri: Uri, passphrase: CharArray? = null): Boolean {
        return try {
            val json = NothingPrefs.get(context).exportToJson(passphrase)
            val stream = try {
                context.contentResolver.openOutputStream(uri, "wt")
            } catch (_: IllegalArgumentException) {
                context.contentResolver.openOutputStream(uri)
            }
            stream?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        } catch (_: Throwable) {
            false
        }
    }

    private const val MAX_BACKUP_BYTES = 512 * 1024

    internal fun readBoundedBackupText(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx) && c.getLong(idx) > MAX_BACKUP_BYTES) return null
                }
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    total += n
                    if (total > MAX_BACKUP_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: return null
            String(bytes, Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    @JvmOverloads
    fun readBackupFromUri(
        context: Context,
        uri: Uri,
        passphrase: CharArray? = null,
        allowLegacyPlaintextVault: Boolean = false
    ): Boolean {
        val text = readBoundedBackupText(context, uri) ?: return false
        return NothingPrefs.get(context).importFromJson(text, passphrase, allowLegacyPlaintextVault)
    }

    fun showPresetsSheet(activity: Activity, onApplied: () -> Unit): android.app.Dialog {
        val d = activity.resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet)
            setPadding(pad, (14 * d).toInt(), pad, pad)
        }
        container.addView(View(activity).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * d).toInt()
            }
        })
        container.addView(TextView(activity).apply {
            setText(R.string.nt_presets_title)
            textSize = 18f
            setTextColor(activity.getColor(R.color.text_primary))
        })
        val sheet = Sheets.create(activity, container)
        Preset.entries.forEach { preset ->
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_tile_dark)
                setPadding(pad, (12 * d).toInt(), pad, (12 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
                addView(TextView(activity).apply {
                    setText(preset.titleRes)
                    textSize = 14f
                    setTextColor(activity.getColor(R.color.text_primary))
                })
                addView(TextView(activity).apply {
                    setText(preset.subtitleRes)
                    textSize = 11.5f
                    setTextColor(activity.getColor(R.color.text_secondary))
                })
                Tactile.press(this)
                setOnClickListener {
                    Tactile.confirm(this)
                    applyPreset(activity, preset)
                    sheet.dismiss()
                    onApplied()
                }
            }
            container.addView(card)
        }
        Sheets.showSafely(activity, sheet)
        return sheet
    }

    /** Handles `nothing://setup?c=...` deep links safely by showing a visual preview before applying aesthetics. */
    fun handleIncomingSetupUri(activity: Activity, uri: Uri?, onApplied: () -> Unit = {}): Boolean {
        if (uri == null ||
            uri.scheme?.lowercase(java.util.Locale.ROOT) != "nothing" ||
            uri.host?.lowercase(java.util.Locale.ROOT) != "setup" ||
            (!uri.path.isNullOrEmpty() && uri.path != "/")
        ) {
            return false
        }
        return showSetupPreviewDialog(activity, uri.toString(), onApplied)
    }

    fun showSetupPreviewDialog(context: Context, rawCodeOrUri: String, onApplied: () -> Unit = {}): Boolean {
        val payload = com.nothinglauncher.share.SetupCodec.decode(rawCodeOrUri)
        if (payload == null) {
            Toast.makeText(context, R.string.nt_share_invalid, Toast.LENGTH_SHORT).show()
            return false
        }
        val d = context.resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet)
            setPadding(pad, (14 * d).toInt(), pad, pad)
        }
        val sheet = Sheets.create(context, container)

        container.addView(View(context).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * d).toInt()
            }
        })
        container.addView(TextView(context).apply {
            setText(R.string.nt_share_apply_title)
            textSize = 18f
            setTextColor(context.getColor(R.color.text_primary))
        })
        container.addView(TextView(context).apply {
            text = payload.recipeSummary(context)
            textSize = 14f
            setTextColor(context.getColor(R.color.text_secondary))
            setPadding(0, (6 * d).toInt(), 0, (12 * d).toInt())
        })
        val currentSummary = com.nothinglauncher.share.SetupCodec.fromPrefs(context).recipeSummary(context)
        val details = buildString {
            append("Current: ").append(currentSummary)
            append("\nNew: ").append(payload.recipeSummary(context))
            if (payload.iconPackPackage.isNotBlank()) {
                append("\nIcon pack: ").append(payload.iconPackPackage)
            }
            val flags = ArrayList<String>(4)
            if (payload.lockHomeLayout) flags += "Locks layout"
            if (payload.hideHomeLabels) flags += "Hides labels"
            if (payload.focusAutoSound) flags += "Auto focus sound"
            if (flags.isNotEmpty()) {
                append("\nChanges: ").append(flags.joinToString(" · "))
            }
            append("\n\nHidden Vault and private notes stay untouched.")
        }
        container.addView(TextView(context).apply {
            text = details
            textSize = 12.5f
            setTextColor(context.getColor(R.color.text_secondary))
            setBackgroundResource(R.drawable.bg_tile_dark)
            val cp = (14 * d).toInt()
            setPadding(cp, cp, cp, cp)
        })

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val btnCancel = TextView(context).apply {
            setText(android.R.string.cancel)
            textSize = 13f
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.bg_pill_outline)
            setTextColor(context.getColor(R.color.text_primary))
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            Tactile.press(this)
            setOnClickListener { sheet.dismiss() }
        }
        val btnApply = TextView(context).apply {
            setText(R.string.nt_share_apply_btn)
            textSize = 13f
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.bg_pill_white)
            setTextColor(context.getColor(R.color.pill_active_text))
            setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
            Tactile.press(this)
            setOnClickListener {
                Tactile.confirm(it)
                com.nothinglauncher.share.SetupCodec.applyTo(context, payload)
                NothingIconLogic.refreshAll(context)
                Toast.makeText(context, R.string.nt_share_applied, Toast.LENGTH_SHORT).show()
                sheet.dismiss()
                onApplied()
            }
        }
        actions.addView(btnCancel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(android.widget.Space(context).apply {
            layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), 1)
        })
        actions.addView(btnApply, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
        container.addView(actions)

        Sheets.showSafely(context, sheet)
        return true
    }
}
