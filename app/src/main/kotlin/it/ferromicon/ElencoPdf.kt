package it.ferromicon

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Trova tutti i PDF di una cartella scelta dall'utente e delle sue sottocartelle (Storage Access Framework). */
object ElencoPdf {

    fun dalCartella(ctx: Context, albero: Uri): List<Uri> {
        val trovati = mutableListOf<Uri>()
        val daVisitare = ArrayDeque<String>()
        daVisitare.add(DocumentsContract.getTreeDocumentId(albero))
        while (daVisitare.isNotEmpty()) {
            val cartella = daVisitare.removeFirst()
            val figli = DocumentsContract.buildChildDocumentsUriUsingTree(albero, cartella)
            val voci = mutableListOf<Triple<String, String, String>>()
            ctx.contentResolver.query(figli, arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
                while (c.moveToNext()) voci += Triple(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "")
            }
            for ((id, nome, mime) in voci) {
                when {
                    mime == DocumentsContract.Document.MIME_TYPE_DIR -> daVisitare.add(id)
                    mime == "application/pdf" || nome.endsWith(".pdf", ignoreCase = true) ->
                        trovati += DocumentsContract.buildDocumentUriUsingTree(albero, id)
                }
            }
        }
        return trovati.sortedBy { it.toString() }
    }
}
