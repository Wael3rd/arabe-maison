package io.github.wael3rd.arabemaison.data

import java.io.File
import java.io.IOException

/**
 * Marqueur d'installation : l'identifiant d'appareil que CETTE installation a écrit dans sa base.
 *
 * Il vit hors de la base, dans un dossier que ni la sauvegarde Android ni le transfert de téléphone à téléphone
 * ne copient (noBackupFilesDir). Une base qui arrive d'un autre téléphone arrive donc sans son marqueur : le dépôt
 * le voit au chargement et prend un nouvel identifiant, au lieu d'écrire dans le compte sous celui de l'autre
 * appareil (deux appareils sous le même identifiant se fusionnent par maximum : des XP se perdraient).
 */
interface InstallMarker {
    /** Identifiant enregistré, null si le marqueur n'existe pas. Lève IOException s'il existe mais ne se lit pas. */
    @Throws(IOException::class)
    fun read(): String?

    @Throws(IOException::class)
    fun write(deviceId: String)
}

/** Marqueur dans un fichier texte (en production : `noBackupFilesDir/installation`). */
class FileInstallMarker(private val file: File) : InstallMarker {
    override fun read(): String? = if (!file.exists()) null else file.readText(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }

    override fun write(deviceId: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(deviceId, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(deviceId, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
