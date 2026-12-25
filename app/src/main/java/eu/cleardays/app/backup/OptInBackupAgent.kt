package eu.cleardays.app.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.Build
import android.os.ParcelFileDescriptor
import eu.cleardays.app.data.Settings
import eu.cleardays.app.settingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** To Google only when switched on; straight to a new phone always, as far as Android tells the two apart. */
fun mayBackUp(switchedOn: Boolean, apiLevel: Int, transportFlags: Int): Boolean =
    switchedOn || (apiLevel >= Build.VERSION_CODES.P && transportFlags and BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER != 0)

/** Android has no switch for one app's backup, so this hands over nothing while it is off. */
class OptInBackupAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) data.transportFlags else 0
        // Android runs this without the app's own Application.
        val on = runBlocking { Settings(settingsStore).googleBackup.first() }
        if (mayBackUp(on, Build.VERSION.SDK_INT, flags)) super.onFullBackup(data)
    }

    // Never called, as the manifest asks for full backups only.
    override fun onBackup(old: ParcelFileDescriptor?, data: BackupDataOutput?, new: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, new: ParcelFileDescriptor?) = Unit
}
