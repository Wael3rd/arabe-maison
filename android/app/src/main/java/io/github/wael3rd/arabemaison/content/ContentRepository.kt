package io.github.wael3rd.arabemaison.content

import kotlinx.coroutines.flow.StateFlow

/**
 * Le cours. Lu d'abord depuis la copie embarquée (assets/content.json), puis la version publiée
 * (https://wael3rd.github.io/arabe-maison/content.json) si elle est plus récente et garde tous les
 * identifiants. CONTRAT : interface figée.
 */
interface ContentRepository {
    val content: StateFlow<Content?>
    suspend fun load()
    /** Va chercher la version en ligne. Renvoie true si le contenu a changé. */
    suspend fun refresh(): Boolean
}
