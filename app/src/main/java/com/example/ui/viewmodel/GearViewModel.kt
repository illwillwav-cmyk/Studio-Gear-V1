package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.model.CheckoutLog
import com.example.data.model.GearItem
import com.example.data.repository.GearRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class UserRole {
    ADMIN, TECHNICIAN, VIEWER
}

class GearViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: GearRepository
    val allItems: StateFlow<List<GearItem>>
    val allLogs: StateFlow<List<CheckoutLog>>

    // User Role management
    val currentUserRole = MutableStateFlow(UserRole.ADMIN)

    // Dark Mode management
    val isDarkMode = MutableStateFlow(false)

    // Filters UI state
    val searchQuery = MutableStateFlow("")
    val selectedCategory = MutableStateFlow<String?>(null)
    val selectedLocation = MutableStateFlow<String?>(null)
    val selectedStatus = MutableStateFlow<String?>(null) // "Checked In", "Checked Out", or null for all

    // Aggregate reactive filter flow
    val filteredItems: StateFlow<List<GearItem>>

    // Locations & Categories constant definitions
    val studioLocations = listOf(
        "Studio B", "Studio C", "Studio D", "Closet", "Warehouse",
        "Buzz Room", "Iso Hallway", "Lobby", "Live Room",
        "Drawer 1", "Drawer #4", "Drawer #5", "Drawer #6", "Drawer 7", "Drawer 8", "C800 Case", "Coles Case", "Unknown"
    )

    val studioCategories = listOf(
        "Compressors", "EQs", "Microphones", "Guitar Pedals",
        "Cables", "Rack Gear", "Synths", "Pianos & Keyboards", "Unknown"
    )

    init {
        val database = AppDatabase.getDatabase(application)
        repository = GearRepository(database.gearDao())
        allItems = repository.allGearItems.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        allLogs = repository.allLogs.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // Combine all source streams to produce a single filtered output which feeds the main checklist
        filteredItems = combine(
            allItems,
            searchQuery,
            selectedCategory,
            selectedLocation,
            selectedStatus
        ) { items, query, category, location, status ->
            items.filter { item ->
                // Soldiers & archived sold items are excluded from active search results
                if (item.status == "Sold") return@filter false

                val matchesQuery = query.isEmpty() ||
                        item.name.contains(query, ignoreCase = true) ||
                        item.manufacturer.contains(query, ignoreCase = true) ||
                        item.serialNumber.contains(query, ignoreCase = true) ||
                        item.notes.contains(query, ignoreCase = true) ||
                        item.itemNumber.contains(query, ignoreCase = true)

                val matchesCategory = category == null || item.category == category
                val matchesLocation = location == null || item.location == location
                val matchesStatus = status == null || item.status == status

                matchesQuery && matchesCategory && matchesLocation && matchesStatus
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // Prepopulate database with default items if empty only for the very first time
        val prefs = application.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
        val hasPrepopulated = prefs.getBoolean("has_prepopulated", false)
        if (!hasPrepopulated) {
            viewModelScope.launch {
                val initialItems = repository.allGearItems.first()
                if (initialItems.isEmpty()) {
                    prepopulateDefaults()
                }
                prefs.edit().putBoolean("has_prepopulated", true).apply()
            }
        }
    }

    // CRUD operations
    fun addGearItem(
        itemNumber: String,
        name: String,
        manufacturer: String,
        category: String,
        location: String,
        notes: String,
        serialNumber: String
    ) {
        viewModelScope.launch {
            val item = GearItem(
                itemNumber = itemNumber.trim(),
                name = name.trim(),
                manufacturer = manufacturer.trim(),
                category = category,
                location = location,
                notes = notes.trim(),
                serialNumber = serialNumber.trim(),
                status = "Checked In"
            )
            val insertId = repository.insertGearItem(item)
            val log = CheckoutLog(
                gearItemId = insertId.toInt(),
                gearItemName = item.name,
                action = "Add Item",
                user = "System",
                fromLocation = "-",
                toLocation = item.location,
                notes = "Item registered in studio database."
            )
            repository.insertLog(log)
        }
    }

    fun updateGearItem(
        id: Int,
        itemNumber: String,
        name: String,
        manufacturer: String,
        category: String,
        location: String,
        status: String,
        checkedOutTo: String?,
        notes: String,
        serialNumber: String,
        acquiredFrom: String? = null,
        priceToSell: String? = null
    ) {
        viewModelScope.launch {
            val oldItem = repository.getGearItemById(id) ?: return@launch
            val updatedItem = oldItem.copy(
                itemNumber = itemNumber.trim(),
                name = name.trim(),
                manufacturer = manufacturer.trim(),
                category = category,
                location = location,
                status = status,
                checkedOutTo = checkedOutTo?.trim(),
                notes = notes.trim(),
                serialNumber = serialNumber.trim(),
                acquiredFrom = acquiredFrom?.trim() ?: oldItem.acquiredFrom,
                priceToSell = priceToSell?.trim() ?: oldItem.priceToSell,
                lastUpdated = System.currentTimeMillis()
            )
            repository.insertGearItem(updatedItem)

            if (oldItem.location != updatedItem.location) {
                val log = CheckoutLog(
                    gearItemId = oldItem.id,
                    gearItemName = updatedItem.name,
                    action = "Move",
                    user = "System",
                    fromLocation = oldItem.location,
                    toLocation = updatedItem.location,
                    notes = "Room transfer updated in edit menu."
                )
                repository.insertLog(log)
            }
        }
    }

    fun deleteGearItem(item: GearItem) {
        viewModelScope.launch {
            repository.deleteGearItem(item)
            val log = CheckoutLog(
                gearItemId = item.id,
                gearItemName = item.name,
                action = "Delete",
                user = "System",
                fromLocation = item.location,
                toLocation = "-",
                notes = "Item removed from inventory."
            )
            repository.insertLog(log)
        }
    }

    // Checking out Workflow
    fun checkOutItem(id: Int, engineer: String, notes: String, location: String? = null) {
        viewModelScope.launch {
            val oldItem = repository.getGearItemById(id) ?: return@launch
            val updated = oldItem.copy(
                status = "Checked Out",
                checkedOutTo = engineer.trim(),
                checkedOutAt = System.currentTimeMillis(),
                location = location ?: oldItem.location
            )
            repository.insertGearItem(updated)

            val log = CheckoutLog(
                gearItemId = oldItem.id,
                gearItemName = oldItem.name,
                action = "Check Out",
                user = engineer.trim(),
                fromLocation = oldItem.location,
                toLocation = oldItem.location,
                notes = notes.trim().ifEmpty { "Checked out for tracking" }
            )
            repository.insertLog(log)
        }
    }

    // Checking In Workflow
    fun checkInItem(id: Int, notes: String) {
        viewModelScope.launch {
            val oldItem = repository.getGearItemById(id) ?: return@launch
            val updated = oldItem.copy(
                status = "Checked In",
                checkedOutTo = null,
                checkedOutAt = null
            )
            repository.insertGearItem(updated)

            val log = CheckoutLog(
                gearItemId = oldItem.id,
                gearItemName = oldItem.name,
                action = "Check In",
                user = oldItem.checkedOutTo ?: "System",
                fromLocation = oldItem.location,
                toLocation = oldItem.location,
                notes = notes.trim().ifEmpty { "Returned in good order" }
            )
            repository.insertLog(log)
        }
    }

    // Changing Room (Location Moving) Workflow
    fun moveItem(id: Int, newLocation: String, user: String = "Staff") {
        viewModelScope.launch {
            val oldItem = repository.getGearItemById(id) ?: return@launch
            val updated = oldItem.copy(
                location = newLocation,
                lastUpdated = System.currentTimeMillis()
            )
            repository.insertGearItem(updated)

            val log = CheckoutLog(
                gearItemId = oldItem.id,
                gearItemName = oldItem.name,
                action = "Move",
                user = user,
                fromLocation = oldItem.location,
                toLocation = newLocation,
                notes = "Transferred location live in app"
            )
            repository.insertLog(log)
        }
    }

    // Bulk movements
    fun bulkCheckOutItems(ids: List<Int>, engineer: String, notes: String, location: String?) {
        viewModelScope.launch {
            ids.forEach { id ->
                val oldItem = repository.getGearItemById(id) ?: return@forEach
                val updatedLocation = location ?: oldItem.location
                val updated = oldItem.copy(
                    status = "Checked Out",
                    checkedOutTo = engineer.trim(),
                    checkedOutAt = System.currentTimeMillis(),
                    location = updatedLocation
                )
                repository.insertGearItem(updated)

                val log = CheckoutLog(
                    gearItemId = oldItem.id,
                    gearItemName = oldItem.name,
                    action = "Bulk Check Out",
                    user = engineer.trim(),
                    fromLocation = oldItem.location,
                    toLocation = updatedLocation,
                    notes = notes.trim().ifEmpty { "Bulk checked out for tracking" }
                )
                repository.insertLog(log)
            }
        }
    }

    fun bulkCheckInItems(ids: List<Int>, notes: String) {
        viewModelScope.launch {
            ids.forEach { id ->
                val oldItem = repository.getGearItemById(id) ?: return@forEach
                val updated = oldItem.copy(
                    status = "Checked In",
                    checkedOutTo = null,
                    checkedOutAt = null
                )
                repository.insertGearItem(updated)

                val log = CheckoutLog(
                    gearItemId = oldItem.id,
                    gearItemName = oldItem.name,
                    action = "Bulk Check In",
                    user = oldItem.checkedOutTo ?: "System",
                    fromLocation = oldItem.location,
                    toLocation = oldItem.location,
                    notes = notes.trim().ifEmpty { "Bulk returned in good order" }
                )
                repository.insertLog(log)
            }
        }
    }

    fun bulkMoveItems(ids: List<Int>, newLocation: String, user: String = "Staff") {
        viewModelScope.launch {
            ids.forEach { id ->
                val oldItem = repository.getGearItemById(id) ?: return@forEach
                val updated = oldItem.copy(
                    location = newLocation,
                    lastUpdated = System.currentTimeMillis()
                )
                repository.insertGearItem(updated)

                val log = CheckoutLog(
                    gearItemId = oldItem.id,
                    gearItemName = oldItem.name,
                    action = "Bulk Move",
                    user = user,
                    fromLocation = oldItem.location,
                    toLocation = newLocation,
                    notes = "Bulk move location transfer to $newLocation"
                )
                repository.insertLog(log)
            }
        }
    }

    fun bulkChangeCategory(ids: List<Int>, newCategory: String, user: String = "Staff") {
        viewModelScope.launch {
            ids.forEach { id ->
                val oldItem = repository.getGearItemById(id) ?: return@forEach
                val updated = oldItem.copy(
                    category = newCategory,
                    lastUpdated = System.currentTimeMillis()
                )
                repository.insertGearItem(updated)

                val log = CheckoutLog(
                    gearItemId = oldItem.id,
                    gearItemName = oldItem.name,
                    action = "Bulk Category Code Change",
                    user = user,
                    fromLocation = oldItem.location,
                    toLocation = oldItem.location,
                    notes = "Bulk change category to $newCategory"
                )
                repository.insertLog(log)
            }
        }
    }

    // Spreadsheet parsing
    fun importSpreadsheetData(clipboardText: String): Int {
        val parsedList = parseImportData(clipboardText)
        val validList = mutableListOf<GearItem>()
        
        if (parsedList.isNotEmpty()) {
            val existingItemNums = allItems.value.mapNotNull { it.itemNumber.takeIf { s -> s.isNotBlank() }?.lowercase() }.toMutableSet()
            
            for (item in parsedList) {
                val itemNumLower = item.itemNumber.lowercase()
                if (itemNumLower.isBlank() || !existingItemNums.contains(itemNumLower)) {
                    validList.add(item)
                    if (itemNumLower.isNotBlank()) existingItemNums.add(itemNumLower)
                }
            }
            
            if (validList.isNotEmpty()) {
                viewModelScope.launch {
                    repository.insertGearItems(validList)
                    // Add log entry for general imported state
                    val log = CheckoutLog(
                        gearItemId = 0,
                        gearItemName = "Multiple Items",
                        action = "Import",
                        user = "Staff",
                        fromLocation = "-",
                        toLocation = "-",
                        notes = "Imported ${validList.size} items from spreadsheet."
                    )
                    repository.insertLog(log)
                }
            }
        }
        return validList.size
    }

    fun resetInventoryToDefaults() {
        viewModelScope.launch {
            repository.clearAllGearAndInsertDefaults(getDefaultItems())
            val log = CheckoutLog(
                gearItemId = 0,
                gearItemName = "Full Catalog",
                action = "Reset",
                user = "Admin",
                fromLocation = "-",
                toLocation = "-",
                notes = "Database restored to standard high-end recording studio items."
            )
            repository.insertLog(log)
        }
    }

    fun clearAuditLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    fun deleteAllGear() {
        viewModelScope.launch {
            repository.deleteAllGear()
            val log = CheckoutLog(
                gearItemId = 0,
                gearItemName = "All Catalog",
                action = "Clear All",
                user = "Admin",
                fromLocation = "-",
                toLocation = "-",
                notes = "All inventory items deleted permanently."
            )
            repository.insertLog(log)
        }
    }

    fun bulkDeleteItems(ids: List<Int>) {
        viewModelScope.launch {
            ids.forEach { id ->
                val oldItem = repository.getGearItemById(id) ?: return@forEach
                repository.deleteGearItem(oldItem)
                val log = CheckoutLog(
                    gearItemId = oldItem.id,
                    gearItemName = oldItem.name,
                    action = "Bulk Delete",
                    user = "Admin",
                    fromLocation = oldItem.location,
                    toLocation = "-",
                    notes = "Bulk delete execution."
                )
                repository.insertLog(log)
            }
        }
    }

    private suspend fun prepopulateDefaults() {
        repository.insertGearItems(getDefaultItems())
        val log = CheckoutLog(
            gearItemId = 0,
            gearItemName = "Default Gear",
            action = "Init",
            user = "System",
            fromLocation = "-",
            toLocation = "-",
            notes = "Database formatted. Ambient gear seeded successfully."
        )
        repository.insertLog(log)
    }

    private fun getDefaultItems(): List<GearItem> {
        return parseImportData(INVENTORY_DATA_TSV)
    }

    private fun parseImportData(clipboardText: String): List<GearItem> {
        val lines = clipboardText.split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.isEmpty()) return emptyList()

        val firstLine = lines[0]
        val delimiter = when {
            firstLine.contains('\t') -> '\t'
            firstLine.contains(';') -> ';'
            else -> ','
        }

        fun splitLine(line: String, delim: Char): List<String> {
            val result = mutableListOf<String>()
            val cur = java.lang.StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                if (c == '"') {
                    inQuotes = !inQuotes
                } else if (c == delim && !inQuotes) {
                    result.add(cur.toString().trim())
                    cur.setLength(0)
                } else {
                    cur.append(c)
                }
                i++
            }
            result.add(cur.toString().trim())
            return result
        }

        val parsedLines = lines.map { splitLine(it, delimiter) }.filter { it.isNotEmpty() && it.any { cell -> cell.isNotBlank() } }
        if (parsedLines.isEmpty()) return emptyList()

        val headers = parsedLines[0].map { it.lowercase().replace("\"", "").trim() }
        val hasHeaders = headers.any {
            it.contains("name") || it.contains("item") || it.contains("category") || it.contains("location") || 
            it.contains("mb") || it.contains("model") || it.contains("seri") || it.contains("sier") || 
            it.contains("asset") || it.contains("tag") || it.contains("price") || it.contains("s/n") || it == "sn"
        }

        val startIndex = if (hasHeaders) 1 else 0
        val gearList = mutableListOf<GearItem>()

        var itemNumIdx = -1
        var nameIdx = -1
        var manufIdx = -1
        var catIdx = -1
        var serialIdx = -1
        var locIdx = -1
        var acquiredIdx = -1
        var notesIdx = -1
        var priceIdx = -1

        if (hasHeaders) {
            val cleanHeaders = headers.map { it.lowercase().replace(Regex("[^a-z0-9]"), "") }
            
            itemNumIdx = cleanHeaders.indexOfFirst { it.contains("mb") || it.contains("asset") || it.contains("tag") || it.contains("barcode") || (it.contains("item") && it.contains("number")) || it == "id" }
            nameIdx = cleanHeaders.indexOfFirst { (it.contains("name") || it.contains("model") || it.contains("title") || it.contains("description") || it.contains("gear")) && !it.contains("number") && !it.contains("mb") && !it.contains("tag") && !it.contains("asset") }
            if (nameIdx == -1) nameIdx = cleanHeaders.indexOfFirst { it.contains("item") }
            
            manufIdx = cleanHeaders.indexOfFirst { it.contains("manufacturer") || it.contains("brand") || it.contains("make") || it.contains("builder") }
            catIdx = cleanHeaders.indexOfFirst { it.contains("category") || it.contains("type") || it.contains("class") }
            serialIdx = cleanHeaders.indexOfFirst { it.contains("sn") || it.contains("seri") || it.contains("sier") || it.contains("seir") || it.contains("snumber") }
            locIdx = cleanHeaders.indexOfFirst { it.contains("location") || it.contains("room") || it.contains("place") || it.contains("studio") }
            acquiredIdx = cleanHeaders.indexOfFirst { it.contains("acquired") || it.contains("aquired") || it.contains("from") || it.contains("source") }
            notesIdx = cleanHeaders.indexOfFirst { it.contains("note") || it.contains("desc") || it.contains("comment") || it.contains("info") || it.contains("condition") }
            priceIdx = cleanHeaders.indexOfFirst { it.contains("price") || it.contains("cost") || it.contains("value") || it.contains("sell") }
            
            // fallback if serial checking didn't find anything
            if (serialIdx == -1) {
                 serialIdx = headers.indexOfFirst { it.contains("s/n") || it.contains("s.n") }
            }
        }

        // Fallback for completely unrecognized columns if we have at least some data
        if (nameIdx == -1) {
            nameIdx = if (itemNumIdx == 0) 1 else 0
        }

        for (idx in startIndex until parsedLines.size) {
            val tokens = parsedLines[idx]
            
            val safeGet = { index: Int -> if (index in tokens.indices && tokens[index].isNotBlank()) tokens[index] else "" }

            val rawItemNum = safeGet(itemNumIdx).ifEmpty { "Unknown" }
            val rawName = safeGet(nameIdx).ifEmpty { "Unknown" }
            val rawManuf = safeGet(manufIdx).ifEmpty { "Unknown" }
            val rawSerial = safeGet(serialIdx).ifEmpty { "Unknown" }
            val rawAcquired = safeGet(acquiredIdx).ifEmpty { "Unknown" }
            val rawNotes = safeGet(notesIdx)
            val rawLoc = safeGet(locIdx).ifEmpty { "Unknown" }
            val rawPrice = safeGet(priceIdx)

            val matchedLocation = if (rawLoc == "Unknown") "Unknown" else {
                studioLocations.firstOrNull {
                    it.equals(rawLoc, ignoreCase = true) ||
                    rawLoc.lowercase().replace(" ", "").contains(it.lowercase().replace(" ", "")) ||
                    it.lowercase().replace(" ", "").contains(rawLoc.lowercase().replace(" ", ""))
                } ?: rawLoc
            }

            var rawCat = safeGet(catIdx).ifEmpty { "Unknown" }
            
            if (rawCat.equals("Unknown", ignoreCase = true) && !rawName.equals("Unknown", ignoreCase = true)) {
                val searchStr = (rawName + " " + rawNotes + " " + rawManuf).lowercase()
                rawCat = when {
                    searchStr.contains("mic") || searchStr.contains("condenser") || searchStr.contains("dynamic") -> "Microphones"
                    searchStr.contains("comp") || searchStr.contains("limit") -> "Compressors"
                    searchStr.contains("eq") || searchStr.contains("equalizer") -> "EQs"
                    searchStr.contains("pedal") || searchStr.contains("fuzz") || searchStr.contains("overdrive") || searchStr.contains("chorus") || searchStr.contains("delay") || searchStr.contains("boss") || searchStr.contains("mxr") -> "Guitar Pedals"
                    searchStr.contains("synth") || searchStr.contains("keyboard") || searchStr.contains("piano") || searchStr.contains("moog") || searchStr.contains("roland") -> "Synths & Keyboards"
                    searchStr.contains("amp") || searchStr.contains("head") || searchStr.contains("cab") || searchStr.contains("fender") || searchStr.contains("marshall") -> "Amps"
                    searchStr.contains("cable") || searchStr.contains("patch") || searchStr.contains("snake") -> "Cables"
                    searchStr.contains("preamp") || searchStr.contains("channel") || searchStr.contains("rack") -> "Rack Gear"
                    searchStr.contains("drum") || searchStr.contains("cymbal") || searchStr.contains("snare") || searchStr.contains("kick") || searchStr.contains("tambourine") || searchStr.contains("shaker") -> "Drums & Percussion"
                    searchStr.contains("guitar") || searchStr.contains("bass") || searchStr.contains("strat") || searchStr.contains("les paul") -> "Guitars & Basses"
                    else -> "Unknown"
                }
            }

            val matchedCategory = if (rawCat.equals("Unknown", ignoreCase = true)) "Unknown" else {
                studioCategories.firstOrNull {
                    it.equals(rawCat, ignoreCase = true) ||
                    rawCat.lowercase().contains(it.lowercase().substringBefore(" &")) ||
                    it.lowercase().contains(rawCat.lowercase())
                } ?: rawCat
            }

            // Fallback for manual order if no headers were found and the row has typical columns
            val finalItemNum = if (!hasHeaders && tokens.size >= 4 && itemNumIdx == -1) tokens[0] else rawItemNum
            val finalName = if (!hasHeaders && tokens.size >= 4 && nameIdx == -1) tokens[1] else rawName
            val finalManuf = if (!hasHeaders && tokens.size >= 4 && manufIdx == -1) tokens[2] else rawManuf
            val finalSerial = if (!hasHeaders && tokens.size >= 4 && serialIdx == -1) tokens[3] else rawSerial
            val finalLoc = if (!hasHeaders && tokens.size >= 5 && locIdx == -1) tokens[4] else matchedLocation
            val finalAcq = if (!hasHeaders && tokens.size >= 6 && acquiredIdx == -1) tokens[5] else rawAcquired
            val finalNotes = if (!hasHeaders && tokens.size >= 7 && notesIdx == -1) tokens[6] else rawNotes

            gearList.add(
                GearItem(
                    itemNumber = finalItemNum,
                    name = finalName,
                    manufacturer = finalManuf,
                    category = matchedCategory,
                    location = finalLoc,
                    acquiredFrom = finalAcq,
                    serialNumber = finalSerial,
                    priceToSell = rawPrice,
                    notes = finalNotes,
                    status = "Checked In"
                )
            )
        }

        return gearList
    }

    fun createLocalSave() {
        val prefs = getApplication<Application>().getSharedPreferences("local_saves", android.content.Context.MODE_PRIVATE)
        val currentItems = allItems.value
        val itemsStr = currentItems.joinToString("\n") { 
            "${it.itemNumber}\t${it.name}\t${it.manufacturer}\t${it.category}\t${it.location}\t${it.acquiredFrom}\t${it.serialNumber}\t${it.notes}\t${it.status}\t${it.checkedOutTo}\t${it.checkedOutAt}"
        }
        prefs.edit().putString("save_slot_1", itemsStr).apply()
    }

    fun restoreLocalSave(): Boolean {
        val prefs = getApplication<Application>().getSharedPreferences("local_saves", android.content.Context.MODE_PRIVATE)
        val data = prefs.getString("save_slot_1", null) ?: return false
        
        val itemsList = data.split("\n").mapNotNull { line ->
            val tokens = line.split("\t")
            if (tokens.size >= 11) {
                GearItem(
                    itemNumber = tokens[0],
                    name = tokens[1],
                    manufacturer = tokens[2],
                    category = tokens[3],
                    location = tokens[4],
                    acquiredFrom = tokens[5],
                    serialNumber = tokens[6],
                    notes = tokens[7],
                    status = tokens[8],
                    checkedOutTo = if (tokens[9] == "null") null else tokens[9],
                    checkedOutAt = if (tokens[10] == "null") null else tokens[10].toLongOrNull()
                )
            } else null
        }
        
        if (itemsList.isNotEmpty()) {
            viewModelScope.launch {
                repository.deleteAllGear()
                repository.insertGearItems(itemsList)
            }
            return true
        }
        return false
    }
}
