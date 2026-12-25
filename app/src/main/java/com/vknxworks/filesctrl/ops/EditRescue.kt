package com.vknxworks.filesctrl.ops

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.app.NotificationCompat
import com.vknxworks.filesctrl.App
import com.vknxworks.filesctrl.MainActivity
import com.vknxworks.filesctrl.R
import com.vknxworks.filesctrl.fs.Paths
import com.vknxworks.filesctrl.ui.lock.AppLockState
import java.io.File

/**
 * Another app edited a file on a server and closed it, and then it couldn't be saved. The other app is long gone by then, so
 * the edited copy goes to Download and a notification says so.
 */
object EditRescue {
    fun keep(ctx: Context, edited: File, name: String) {
        val kept = try {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            val to = File(dir, Paths.unique(dir.path, name) { File(it).exists() })
            edited.copyTo(to)
            to.name
        } catch (_: Exception) { null }
        tell(ctx, name, kept?.let { App.str(R.string.edit_kept_where, it) } ?: App.str(R.string.edit_not_kept))
    }

    fun notSaved(ctx: Context, name: String) = tell(ctx, name, App.str(R.string.edit_not_kept))

    private fun tell(ctx: Context, name: String, text: String) {
        val hidden = NotificationCompat.Builder(ctx, OpService.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_files)
            .setContentTitle(App.str(R.string.app_name))
            .setContentText(App.str(R.string.save_failed))
            .build()
        val n = NotificationCompat.Builder(ctx, OpService.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_files)
            .setContentTitle(App.str(R.string.edit_kept, name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            // File names stay off the lock screen, as for finished operations.
            .setVisibility(if (AppLockState.enabled) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .build()
        try { OpService.createChannels(ctx); ctx.getSystemService(NotificationManager::class.java).notify(name.hashCode() or 0x10000, n) } catch (_: Exception) {}
    }
}
