package com.pzverkov.socialapp.feature.itemlist.data

import com.pzverkov.socialapp.feature.itemlist.data.dto.ItemDto
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The last good item list, as one JSON file. A failed read or write costs only the offline copy. */
class ItemDiskCache(private val dir: File) {

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ItemDto.serializer())
    private val file get() = File(dir, "items.json")

    suspend fun write(items: List<ItemDto>) {
        withContext(Dispatchers.IO) {
            runCatching {
                // Rename over the old file, so a process killed mid-write leaves the old copy whole.
                val temp = File(dir, "items.json.tmp")
                temp.writeText(json.encodeToString(serializer, items))
                temp.renameTo(file)
            }
        }
    }

    suspend fun read(): List<ItemDto>? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(serializer, file.readText()) }.getOrNull()
    }
}
