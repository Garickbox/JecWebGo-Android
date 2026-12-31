package com.garickbox.jecwebgo.util

import java.io.File

internal fun writeAtomicText(target: File, content: String) {
    val tmp = File(target.parentFile, "${target.name}.tmp")
    tmp.writeText(content)
    if (!tmp.renameTo(target)) {
        target.writeText(content)
        tmp.delete()
    }
}
