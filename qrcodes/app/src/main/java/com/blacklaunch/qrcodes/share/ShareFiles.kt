package com.blacklaunch.qrcodes.share

import android.content.Context
import android.content.Intent
import java.io.File

/** Тимчасові файли для «Поділитися». */
object ShareFiles {
    private const val KEEP_MS = 60 * 60 * 1000L

    /**
     * Своя тека на кожне надсилання: месенджер ще може читати попередній файл, тож його не чіпаємо — прибирається лише
     * старше за годину.
     */
    fun newDir(context: Context, now: Long = System.currentTimeMillis()): File {
        val root = File(context.cacheDir, "share").apply { mkdirs() }
        root.listFiles()?.forEach { if (now - it.lastModified() > KEEP_MS) it.deleteRecursively() }
        return generateSequence(now) { it + 1 }.map { File(root, it.toString()) }.first { !it.exists() }.apply { mkdirs() }
    }

    /** Відкрити системне «Поділитися»; false — не вийшло (напр., забагато картинок за раз). */
    fun send(context: Context, intent: Intent, title: String): Boolean = runCatching {
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.isSuccess
}
