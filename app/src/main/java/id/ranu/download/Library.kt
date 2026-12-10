package id.ranu.download

import android.content.Context
import android.content.ContentUris
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

internal val Context.settings get() = getSharedPreferences("ranu", Context.MODE_PRIVATE)

internal fun Context.onWifi(): Boolean {
    val manager = getSystemService(ConnectivityManager::class.java)
    return manager.getNetworkCapabilities(manager.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}

internal fun Context.deleteOutput(uri: Uri): Boolean =
    if (DocumentsContract.isDocumentUri(this, uri)) DocumentsContract.deleteDocument(contentResolver, uri)
    else contentResolver.delete(uri, null, null) > 0

internal object Library {
    private fun encode(item: Saved) = JSONObject().put("name",item.name).put("uri",item.uri.toString())
        .put("mime",item.mime).put("source",item.source)

    private fun records(ctx: Context): JSONArray {
        ctx.settings.getString("history",null)?.let { return JSONArray(it) }
        val result = JSONArray()
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        ctx.contentResolver.query(collection,arrayOf("_id","_display_name","mime_type"),
            "relative_path=? AND is_pending=0",arrayOf("Download/Ranu/"),"date_added DESC, _id DESC")?.use { rows ->
            while (rows.moveToNext()) {
                val name = rows.getString(1)
                if (name.substringAfterLast('.').lowercase() in listOf("srt","vtt")) continue
                result.put(encode(Saved(name,ContentUris.withAppendedId(collection,rows.getLong(0)),rows.getString(2))))
            }
        }
        ctx.settings.edit().putString("history",result.toString()).apply()
        return result
    }
    @Synchronized fun list(ctx: Context): List<Saved> {
        val rows = records(ctx)
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            Saved(row.getString("name"),Uri.parse(row.getString("uri")),row.getString("mime"),row.optString("source"))
        }
    }
    @Synchronized fun add(ctx: Context,item: Saved) {
        val old = list(ctx)
        val rows = JSONArray().put(encode(item))
        old.filter { it.uri != item.uri }.forEach { rows.put(encode(it)) }
        ctx.settings.edit().putString("history",rows.toString()).apply()
    }
    @Synchronized fun remove(ctx: Context,uri: Uri) {
        val rows = JSONArray()
        list(ctx).filter { it.uri != uri }.forEach { rows.put(encode(it)) }
        ctx.settings.edit().putString("history",rows.toString()).apply()
    }
    @Synchronized fun clear(ctx: Context) {
        ctx.settings.edit().putString("history","[]").apply()
    }
}
