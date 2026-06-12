package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.BorderStroke
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CheckoutLog
import com.example.data.model.GearItem
import com.example.ui.theme.*
import com.example.ui.viewmodel.GearViewModel
import com.example.ui.viewmodel.UserRole
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[GearViewModel::class.java]

        setContent {
            val isDark by viewModel.isDarkMode.collectAsStateWithLifecycle()

            MyApplicationTheme(darkTheme = isDark) {
                val context = LocalContext.current
                val sharedPreferences = remember { context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE) }
                var isLoggedIn by remember { mutableStateOf(sharedPreferences.getBoolean("is_logged_in", false)) }

                LaunchedEffect(isLoggedIn) {
                    sharedPreferences.edit().putBoolean("is_logged_in", isLoggedIn).apply()
                }

                if (isLoggedIn) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize()
                    ) { innerPadding ->
                        MainStudioDashboard(
                            viewModel = viewModel,
                            modifier = Modifier.padding(innerPadding),
                            onLogout = { isLoggedIn = false }
                        )
                    }
                } else {
                    com.example.ui.LoginScreen(
                        onLoginSuccess = { username ->
                            isLoggedIn = true
                            // Optional: Pass username to viewModel if needed
                        }
                    )
                }
            }
        }
    }
}

enum class ActiveTab {
    HOME, LOCATION, CATEGORIES, TIMELINE, BULK_IMPORT, CHECKED_OUT
}

@Composable
fun MainStudioDashboard(
    viewModel: GearViewModel,
    modifier: Modifier = Modifier,
    onLogout: () -> Unit = {}
) {
    val items by viewModel.filteredItems.collectAsStateWithLifecycle()
    val rawItemsAll by viewModel.allItems.collectAsStateWithLifecycle()
    val logs by viewModel.allLogs.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val activeCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val activeLocation by viewModel.selectedLocation.collectAsStateWithLifecycle()
    val activeStatus by viewModel.selectedStatus.collectAsStateWithLifecycle()
    val currentUserRole by viewModel.currentUserRole.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val sharedPreferences = remember { context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE) }

    var activeTab by remember { mutableStateOf(ActiveTab.valueOf(sharedPreferences.getString("active_tab", ActiveTab.HOME.name) ?: ActiveTab.HOME.name)) }
    var isDockModeActive by remember { mutableStateOf(sharedPreferences.getBoolean("dock_mode", false)) }

    LaunchedEffect(activeTab) {
        sharedPreferences.edit().putString("active_tab", activeTab.name).apply()
    }
    LaunchedEffect(isDockModeActive) {
        sharedPreferences.edit().putBoolean("dock_mode", isDockModeActive).apply()
    }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showMiniGame by remember { mutableStateOf(false) }

    // Dialog trigger states
    var showAddDialog by remember { mutableStateOf(false) }
    var gearToEdit by remember { mutableStateOf<GearItem?>(null) }
    var checkoutGearItem by remember { mutableStateOf<GearItem?>(null) }
    var checkinGearItem by remember { mutableStateOf<GearItem?>(null) }
    var moveQuickGearItem by remember { mutableStateOf<GearItem?>(null) }
    
    // Barcode & QR Code simulation states
    var showVirtualScanner by remember { mutableStateOf(false) }
    var showPrintLabelItem by remember { mutableStateOf<GearItem?>(null) }

    var selectedItemIds by remember { mutableStateOf(setOf<Int>()) }
    var showPinPromptForDockMode by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    val canModifyInventory = currentUserRole == UserRole.ADMIN
    val canCheckInOut = currentUserRole == UserRole.ADMIN || currentUserRole == UserRole.TECHNICIAN

    if (isDockModeActive) {
        // High-speed visual Console Desk full screen!
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            DockModeDashboard(
                allGear = rawItemsAll,
                logs = logs,
                categories = viewModel.studioCategories,
                currentUserRole = currentUserRole,
                onRoleChange = { viewModel.currentUserRole.value = it },
                onExitDockMode = { isDockModeActive = false },
                onCheckInOutRequest = { item ->
                    if (canCheckInOut) {
                        if (item.status == "Checked Out") {
                            checkinGearItem = item
                        } else {
                            checkoutGearItem = item
                        }
                    } else {
                        Toast.makeText(context, "Viewer Role: Checkout status is read-only", Toast.LENGTH_SHORT).show()
                    }
                },
                onMoveClick = { gear ->
                    if (canModifyInventory) {
                        moveQuickGearItem = gear
                    } else {
                        Toast.makeText(context, "Administrator role required to move/transfer location", Toast.LENGTH_SHORT).show()
                    }
                },
                onEditClick = { gear ->
                    if (canModifyInventory) {
                        gearToEdit = gear
                    } else {
                        Toast.makeText(context, "Administrator role required to edit gear detail", Toast.LENGTH_SHORT).show()
                    }
                },
                onDeleteClick = { gear ->
                    if (canModifyInventory) {
                        viewModel.deleteGearItem(gear)
                        Toast.makeText(context, "Removed ${gear.name}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Administrator role required to delete items", Toast.LENGTH_SHORT).show()
                    }
                },
                onBulkCategoryChange = { ids, newCategory ->
                    if (canModifyInventory) {
                        viewModel.bulkChangeCategory(ids, newCategory, "Staff")
                        Toast.makeText(context, "Categories updated for ${ids.size} items.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Administrator role required to modify bulk categories", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f)
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 1.dp)
            TabSelectionRow(
                activeTab = activeTab,
                onTabSelected = { activeTab = it }
            )
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 1. Studio Header Panel with animated VU columns & Role selector + Dock Mode toggles
            StudioHeaderPanel(
                currentRole = currentUserRole,
                isDockModeActive = isDockModeActive,
                onDockModeToggle = { wantsDock ->
                    if (wantsDock) {
                        if (currentUserRole == UserRole.ADMIN) {
                            isDockModeActive = true
                        } else {
                            showPinPromptForDockMode = true
                        }
                    } else {
                        isDockModeActive = false
                    }
                },
                onScannerClicked = { showVirtualScanner = true },
                onSettingsClicked = { showSettingsDialog = true },
                onLogoutClicked = onLogout,
                onMiniGameClicked = { showMiniGame = true }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 1.dp)

            // 2. Render Screen Based on Active Bottom Tab Selection
            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    ActiveTab.HOME, ActiveTab.CHECKED_OUT -> {
                        val displayedItems = if (activeTab == ActiveTab.CHECKED_OUT) {
                            rawItemsAll.filter { it.status == "Checked Out" }.sortedByDescending { it.checkedOutAt ?: 0L }
                        } else {
                            items
                        }
                        InventoryScreen(
                            items = displayedItems,
                            totalItemsCount = rawItemsAll.size,
                            checkedOutItemsCount = rawItemsAll.count { it.status == "Checked Out" },
                            searchQuery = searchQuery,
                            onSearchChange = { viewModel.searchQuery.value = it },
                            currentUserRole = currentUserRole,
                            onAddNewGearItemClick = { 
                                if (canModifyInventory) {
                                    showAddDialog = true 
                                } else {
                                    Toast.makeText(context, "Administrator role required to add gear", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onCheckOutClick = { gear ->
                                if (canCheckInOut) {
                                    checkoutGearItem = gear
                                } else {
                                    Toast.makeText(context, "Read-only: Viewers cannot check out gear", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onCheckInClick = { gear ->
                                if (canCheckInOut) {
                                    checkinGearItem = gear
                                } else {
                                    Toast.makeText(context, "Read-only: Viewers cannot check in gear", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onMoveClick = { gear ->
                                if (canModifyInventory) {
                                    moveQuickGearItem = gear
                                } else {
                                    Toast.makeText(context, "Administrator role required to move/transfer location", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onEditClick = { gear ->
                                if (canModifyInventory) {
                                    gearToEdit = gear
                                } else {
                                    Toast.makeText(context, "Administrator role required to edit gear detail", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDeleteClick = { gear ->
                                if (canModifyInventory) {
                                    viewModel.deleteGearItem(gear)
                                    Toast.makeText(context, "Removed ${gear.name}", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Administrator role required to delete items", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onPrintLabelSelected = { showPrintLabelItem = it },
                            onScannerClick = { showVirtualScanner = true },
                            selectedIds = selectedItemIds,
                            onSelectionChanged = { id, isSelected ->
                                selectedItemIds = if (isSelected) {
                                    selectedItemIds + id
                                } else {
                                    selectedItemIds - id
                                }
                            },
                            onClearSelection = { selectedItemIds = emptySet() },
                            onBulkCheckIn = {
                                viewModel.bulkCheckInItems(selectedItemIds.toList(), "Bulk check-in recorded")
                                Toast.makeText(context, "Checked in ${selectedItemIds.size} items", Toast.LENGTH_SHORT).show()
                                selectedItemIds = emptySet()
                            },
                            onBulkCheckOut = { occupant, notes, loc ->
                                viewModel.bulkCheckOutItems(selectedItemIds.toList(), occupant, notes, loc)
                                Toast.makeText(context, "Checked out ${selectedItemIds.size} items to $occupant", Toast.LENGTH_SHORT).show()
                                selectedItemIds = emptySet()
                            },
                            onBulkMove = { loc ->
                                viewModel.bulkMoveItems(selectedItemIds.toList(), loc, "Bulk command move")
                                Toast.makeText(context, "Moved ${selectedItemIds.size} items to $loc", Toast.LENGTH_SHORT).show()
                                selectedItemIds = emptySet()
                            },
                            onBulkDelete = {
                                viewModel.bulkDeleteItems(selectedItemIds.toList())
                                Toast.makeText(context, "Bulk deleted ${selectedItemIds.size} items", Toast.LENGTH_SHORT).show()
                                selectedItemIds = emptySet()
                            },
                            onSellClick = { gear ->
                                viewModel.updateGearItem(
                                    id = gear.id,
                                    name = gear.name,
                                    manufacturer = gear.manufacturer,
                                    category = gear.category,
                                    location = gear.location,
                                    status = "Sold",
                                    checkedOutTo = null,
                                    notes = (gear.notes + "\n[SOLD]").trim(),
                                    itemNumber = gear.itemNumber,
                                    serialNumber = gear.serialNumber
                                )
                                Toast.makeText(context, "Marked ${gear.name} as SOLD", Toast.LENGTH_SHORT).show()
                            },
                            onBulkCategoryChange = { newCat ->
                                viewModel.bulkChangeCategory(selectedItemIds.toList(), newCat, "Staff")
                                Toast.makeText(context, "Categories updated for ${selectedItemIds.size} items", Toast.LENGTH_SHORT).show()
                                selectedItemIds = emptySet()
                            },
                            studioLocations = viewModel.studioLocations,
                            studioCategories = viewModel.studioCategories
                        )
                    }
                    ActiveTab.LOCATION -> {
                        LocationsScreen(
                            items = rawItemsAll,
                            currentUserRole = currentUserRole,
                            onCheckOutClick = { checkoutGearItem = it },
                            onCheckInClick = { checkinGearItem = it },
                            onMoveClick = { moveQuickGearItem = it },
                            onEditClick = { gearToEdit = it },
                            onDeleteClick = { gear ->
                                viewModel.deleteGearItem(gear)
                                Toast.makeText(context, "Removed ${gear.name}", Toast.LENGTH_SHORT).show()
                            },
                            onPrintLabelSelected = { showPrintLabelItem = it }
                        )
                    }
                    ActiveTab.CATEGORIES -> {
                        CategoriesScreen(
                            items = rawItemsAll,
                            currentUserRole = currentUserRole,
                            onCheckOutClick = { checkoutGearItem = it },
                            onCheckInClick = { checkinGearItem = it },
                            onMoveClick = { moveQuickGearItem = it },
                            onEditClick = { gearToEdit = it },
                            onDeleteClick = { gear ->
                                viewModel.deleteGearItem(gear)
                                Toast.makeText(context, "Removed ${gear.name}", Toast.LENGTH_SHORT).show()
                            },
                            onPrintLabelSelected = { showPrintLabelItem = it }
                        )
                    }
                    ActiveTab.TIMELINE -> {
                        TimelineScreen(
                            logs = logs,
                            onClearLogs = {
                                if (currentUserRole == UserRole.ADMIN) {
                                    viewModel.clearAuditLogs()
                                    Toast.makeText(context, "Audit logs cleared", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Administrator role required to clear audit logs", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                    ActiveTab.BULK_IMPORT -> {
                        SpreadsheetImportScreen(viewModel = viewModel)
                    }
                }
            }

            // 3. Compact Universal Navigation Bottom Bar
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 1.dp)
            TabSelectionRow(
                activeTab = activeTab,
                onTabSelected = { activeTab = it }
            )
        }
    }

    if (showPinPromptForDockMode) {
        Dialog(onDismissRequest = { showPinPromptForDockMode = false }) {
            Surface(
                modifier = Modifier
                    .width(280.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, Color.Black, RoundedCornerShape(16.dp)),
                color = Color.White
            ) {
                var pinText by remember { mutableStateOf("") }
                var hasError by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "MASTER DESK CODE",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "The Master Desk is reserved for Admin command. Enter the 4-digit PIN to unlock.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    OutlinedTextField(
                        value = pinText,
                        onValueChange = { input ->
                            if (input.length <= 4 && input.all { it.isDigit() }) {
                                pinText = input
                                hasError = false
                            }
                        },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        singleLine = true,
                        placeholder = { Text("••••", color = MaterialTheme.colorScheme.outline, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        textStyle = TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (hasError) Color.Red else Color.Black,
                            unfocusedBorderColor = if (hasError) Color.Red else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.width(120.dp)
                    )

                    if (hasError) {
                        Text(
                            text = "Incorrect PIN. Try again.",
                            color = Color.Red,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPinPromptForDockMode = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, Color.Black)
                        ) {
                            Text("Cancel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                        }

                        Button(
                            onClick = {
                                if (pinText == "6969") {
                                    viewModel.currentUserRole.value = UserRole.ADMIN
                                    isDockModeActive = true
                                    showPinPromptForDockMode = false
                                    Toast.makeText(context, "Elevated to ADMIN and loaded Master Desk", Toast.LENGTH_SHORT).show()
                                } else {
                                    hasError = true
                                    pinText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("Confirm", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        StudioSettingsDialog(
            currentRole = currentUserRole,
            onRoleSelected = { viewModel.currentUserRole.value = it },
            viewModel = viewModel,
            onDismiss = { showSettingsDialog = false }
        )
    }
    
    if (showMiniGame) {
        DataCleanupGameDialog(
            allGearItems = rawItemsAll,
            categories = viewModel.studioCategories,
            locations = viewModel.studioLocations,
            onDismiss = { showMiniGame = false },
            onSaveItem = { updatedItem ->
                viewModel.updateGearItem(
                    id = updatedItem.id,
                    itemNumber = updatedItem.itemNumber,
                    name = updatedItem.name,
                    manufacturer = updatedItem.manufacturer,
                    category = updatedItem.category,
                    location = updatedItem.location,
                    status = updatedItem.status,
                    checkedOutTo = updatedItem.checkedOutTo,
                    notes = updatedItem.notes,
                    serialNumber = updatedItem.serialNumber,
                    acquiredFrom = updatedItem.acquiredFrom,
                    priceToSell = updatedItem.priceToSell
                )
            }
        )
    }

    // --- DIALOG overlays ---

    // 1. Quick Add/Edit gear dialog
    if (showAddDialog) {
        GearFormDialog(
            isEdit = false,
            categories = viewModel.studioCategories,
            locations = viewModel.studioLocations,
            onDismiss = { showAddDialog = false },
            onSubmit = { itemNum, name, brand, cat, loc, desc, serial ->
                if (itemNum.isNotBlank() && rawItemsAll.any { it.itemNumber.equals(itemNum, ignoreCase = true) }) {
                     Toast.makeText(context, "Item Number ($itemNum) already exists!", Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.addGearItem(itemNum, name, brand, cat, loc, desc, serial)
                    showAddDialog = false
                    Toast.makeText(context, "Seeded: $name", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    gearToEdit?.let { item ->
        GearFormDialog(
            isEdit = true,
            itemToEdit = item,
            categories = viewModel.studioCategories,
            locations = viewModel.studioLocations,
            onDismiss = { gearToEdit = null },
            onSubmit = { itemNum, name, brand, cat, loc, desc, serial ->
                if (itemNum.isNotBlank() && rawItemsAll.any { it.id != item.id && it.itemNumber.equals(itemNum, ignoreCase = true) }) {
                     Toast.makeText(context, "Item Number ($itemNum) already exists!", Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.updateGearItem(
                        id = item.id,
                        itemNumber = itemNum,
                        name = name,
                        manufacturer = brand,
                        category = cat,
                        location = loc,
                        status = item.status,
                        checkedOutTo = item.checkedOutTo,
                        notes = desc,
                        serialNumber = serial
                    )
                    gearToEdit = null
                    Toast.makeText(context, "Saved updates to $name", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // 2. Checkout Dialog (asks for Engineer and Notes)
    checkoutGearItem?.let { item ->
        CheckoutSubmitDialog(
            itemName = item.name,
            currentLocation = item.location,
            locations = viewModel.studioLocations,
            onDismiss = { checkoutGearItem = null },
            onSubmit = { engineer, notes, location ->
                viewModel.checkOutItem(item.id, engineer, notes, location)
                checkoutGearItem = null
                Toast.makeText(context, "$engineer checked out ${item.name}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 3. Check-In Dialog / Confirmation (allows returned notes)
    checkinGearItem?.let { item ->
        CheckinSubmitDialog(
            itemName = item.name,
            onDismiss = { checkinGearItem = null },
            onSubmit = { notes ->
                viewModel.checkInItem(item.id, notes)
                checkinGearItem = null
                Toast.makeText(context, "Checked back in: ${item.name}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 4. Quick location/room moves
    moveQuickGearItem?.let { item ->
        QuickLocationMoveDialog(
            itemName = item.name,
            currentLocation = item.location,
            locations = viewModel.studioLocations,
            onDismiss = { moveQuickGearItem = null },
            onSelectLocation = { selectedLoc ->
                viewModel.moveItem(item.id, selectedLoc)
                moveQuickGearItem = null
                Toast.makeText(context, "Relocated ${item.name} to $selectedLoc", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Barcode / QR Label view Modal
    showPrintLabelItem?.let { item ->
        EquipmentLabelDialog(
            item = item,
            onDismiss = { showPrintLabelItem = null },
            onQuickScanSimulation = {
                showPrintLabelItem = null
                if (canCheckInOut) {
                    if (item.status == "Checked Out") {
                        checkinGearItem = item
                    } else {
                        checkoutGearItem = item
                    }
                } else {
                    Toast.makeText(context, "Viewer Role: Checkout status is read-only", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // Virtual Laser Barcode Scanner Simulator Dialogue
    if (showVirtualScanner) {
        VirtualScannerDialog(
            allGearItems = rawItemsAll,
            onDismiss = { showVirtualScanner = false },
            onScannedAndSelected = { scannedItem ->
                showVirtualScanner = false
                if (canCheckInOut) {
                    if (scannedItem.status == "Checked Out") {
                        checkinGearItem = scannedItem
                    } else {
                        checkoutGearItem = scannedItem
                    }
                } else {
                    Toast.makeText(context, "Scan Beep! Viewer permissions: View status only", Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

@Composable
fun StudioHeaderPanel(
    currentRole: UserRole = UserRole.VIEWER,
    isDockModeActive: Boolean = false,
    onDockModeToggle: (Boolean) -> Unit = {},
    onScannerClicked: () -> Unit = {},
    onSettingsClicked: () -> Unit = {},
    onLogoutClicked: () -> Unit = {},
    onMiniGameClicked: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Clean Single-line Brand Typography
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "MBS Assets",
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            // Tiny active badge showing privilege mode helper
            Box(
                modifier = Modifier
                    .background(Color.Black, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = currentRole.name,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }

        // Right side controls (Compact and minimalist)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Console Dock Mode Toggle (Visible to ADMIN Only!)
            if (currentRole == UserRole.ADMIN) {
                IconButton(
                    onClick = { onDockModeToggle(!isDockModeActive) },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                        .size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Console Dock Mode",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Mini Game Icon
            IconButton(
                onClick = onMiniGameClicked,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Build,
                    contentDescription = "Data Cleanup Game",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Settings Gear Icon (Hides spreadsheet intake and holds the role selector!)
            IconButton(
                onClick = onSettingsClicked,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant)
                    .size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Logout Icon
            IconButton(
                onClick = onLogoutClicked,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant)
                    .size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = "Logout",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun VUMeterVisualizer() {
    val infiniteTransition = rememberInfiniteTransition(label = "VU_equalizer")
    val heights = (0..5).map { idx ->
        infiniteTransition.animateFloat(
            initialValue = 0.15f,
            targetValue = 0.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 350 + idx * 90, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "meter_bar_$idx"
        )
    }

    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary

    Canvas(
        modifier = Modifier
            .width(60.dp)
            .height(28.dp)
            .testTag("vu_visualizer")
    ) {
        val widthPerBar = size.width / 6f
        val padding = 4f
        val actualBarWidth = widthPerBar - padding

        for (i in 0..5) {
            val barHeight = size.height * heights[i].value
            val startX = i * widthPerBar + padding / 2f
            val startY = size.height - barHeight

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(secondaryGlow, primaryGlow),
                    startY = startY,
                    endY = size.height
                ),
                topLeft = Offset(startX, startY),
                size = androidx.compose.ui.geometry.Size(actualBarWidth, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
            )
        }
    }
}

@Composable
fun TabSelectionRow(
    activeTab: ActiveTab,
    onTabSelected: (ActiveTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        TabButton(
            title = "Home",
            isActive = activeTab == ActiveTab.HOME,
            icon = Icons.Default.Home,
            tag = "tab_home",
            onClick = { onTabSelected(ActiveTab.HOME) }
        )
        TabButton(
            title = "Location",
            isActive = activeTab == ActiveTab.LOCATION,
            icon = Icons.Default.Place,
            tag = "tab_location",
            onClick = { onTabSelected(ActiveTab.LOCATION) }
        )
        TabButton(
            title = "Categories",
            isActive = activeTab == ActiveTab.CATEGORIES,
            icon = Icons.Default.List,
            tag = "tab_categories",
            onClick = { onTabSelected(ActiveTab.CATEGORIES) }
        )
        TabButton(
            title = "Logs",
            isActive = activeTab == ActiveTab.TIMELINE,
            icon = Icons.Default.Refresh,
            tag = "tab_timeline",
            onClick = { onTabSelected(ActiveTab.TIMELINE) }
        )
        TabButton(
            title = "Import",
            isActive = activeTab == ActiveTab.BULK_IMPORT,
            icon = Icons.Default.Add,
            tag = "tab_bulk_import",
            onClick = { onTabSelected(ActiveTab.BULK_IMPORT) }
        )
        TabButton(
            title = "Out",
            isActive = activeTab == ActiveTab.CHECKED_OUT,
            icon = Icons.Default.ShoppingCart,
            tag = "tab_checked_out",
            onClick = { onTabSelected(ActiveTab.CHECKED_OUT) }
        )
    }
}

@Composable
fun RowScope.TabButton(
    title: String,
    isActive: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val contentColor = if (isActive) Color.Black else Color(0xFF8E8E93)

    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = contentColor,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = title,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun BulkCommandPanel(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onBulkCheckIn: () -> Unit,
    onBulkCheckOut: (engineer: String, notes: String, location: String?) -> Unit,
    onBulkMove: (String) -> Unit,
    studioLocations: List<String>,
    canDelete: Boolean = false,
    onBulkDelete: () -> Unit = {},
    onBulkCategoryChange: (String) -> Unit = {},
    studioCategories: List<String> = emptyList()
) {
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }

    if (showCheckoutDialog) {
        val occupants = listOf("Will", "Rick", "Ryan", "Jack", "Dan", "Justin")
        var engineer by remember { mutableStateOf(occupants.first()) }
        var notes by remember { mutableStateOf("") }
        var location by remember { mutableStateOf(studioLocations.firstOrNull() ?: "") }
        
        var engExpanded by remember { mutableStateOf(false) }
        var locExpanded by remember { mutableStateOf(false) }

        Dialog(onDismissRequest = { showCheckoutDialog = false }) {
            Surface(
                modifier = Modifier
                    .width(320.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, NeutralGrassDark, RoundedCornerShape(16.dp)),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "BULK CHECKOUT ASSIGNMENT",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = NeutralGrassDark
                    )
                    Text(
                        text = "Checking out $selectedCount assets:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Engineer dropdown wrapper
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { engExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("occupant: " + engineer, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "toggle", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        DropdownMenu(
                            expanded = engExpanded,
                            onDismissRequest = { engExpanded = false }
                        ) {
                            occupants.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        engineer = option
                                        engExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Location dropdown wrapper
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { locExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("location: " + location, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "toggle", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        DropdownMenu(
                            expanded = locExpanded,
                            onDismissRequest = { locExpanded = false }
                        ) {
                            studioLocations.forEach { room ->
                                DropdownMenuItem(
                                    text = { Text(room) },
                                    onClick = {
                                        location = room
                                        locExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = { Text("Reason or notes (optional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeutralGrassDark,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCheckoutDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, NeutralGrassDark)
                        ) {
                            Text("Cancel", fontSize = 11.sp, color = NeutralGrassDark)
                        }

                        Button(
                            onClick = {
                                val name = if (engineer.isNotBlank()) engineer else "MBS Staff"
                                onBulkCheckOut(name, notes, location)
                                showCheckoutDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark),
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Check Out Now", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.cardColors(containerColor = NeutralGrassLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        border = BorderStroke(1.5.dp, NeutralGrassDark),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(NeutralGrassDark, CircleShape)
                            .size(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$selectedCount",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "SELECTED FOR BULK ACTIONS",
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = NeutralGrassDark,
                        letterSpacing = 0.5.sp
                    )
                }

                IconButton(onClick = onClearSelection, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear selection",
                        tint = NeutralGrassDark,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Bulk Check In button
                Button(
                    onClick = onBulkCheckIn,
                    modifier = Modifier.weight(1f).height(38.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Check In", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                // Bulk Check Out button
                Button(
                    onClick = { showCheckoutDialog = true },
                    modifier = Modifier.weight(1.1f).height(38.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.ExitToApp, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Check Out", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                // Bulk Move button
                Button(
                    onClick = { showMoveDialog = true },
                    modifier = Modifier.weight(1.1f).height(38.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Shift Location", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                // Bulk Category Change
                Button(
                    onClick = { showCategoryDialog = true },
                    modifier = Modifier.weight(1.1f).height(38.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Category", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                // Bulk Delete button (Admin only)
                if (canDelete) {
                    Button(
                        onClick = onBulkDelete,
                        modifier = Modifier.weight(1f).height(38.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }


    if (showMoveDialog) {
        Dialog(onDismissRequest = { showMoveDialog = false }) {
            Surface(
                modifier = Modifier
                    .width(290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, NeutralGrassDark, RoundedCornerShape(16.dp)),
                color = Color.White
            ) {
                var selectedRoom by remember { mutableStateOf(studioLocations.firstOrNull() ?: "Room A") }
                var dropdownExpanded by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "BULK LOCATION TRANSFER",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = NeutralGrassDark
                    )
                    Text(
                        text = "Direct multiple transfer of $selectedCount chosen assets to new studio space:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { dropdownExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(selectedRoom, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "toggle", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        DropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false }
                        ) {
                            studioLocations.forEach { room ->
                                DropdownMenuItem(
                                    text = { Text(room, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface) },
                                    onClick = {
                                        selectedRoom = room
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showMoveDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, NeutralGrassDark)
                        ) {
                            Text("Cancel", fontSize = 11.sp, color = NeutralGrassDark)
                        }

                        Button(
                            onClick = {
                                onBulkMove(selectedRoom)
                                showMoveDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark),
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Confirm Shift", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showCategoryDialog) {
        Dialog(onDismissRequest = { showCategoryDialog = false }) {
            Surface(
                modifier = Modifier
                    .width(290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, NeutralGrassDark, RoundedCornerShape(16.dp)),
                color = Color.White
            ) {
                var selectedCat by remember { mutableStateOf(studioCategories.firstOrNull() ?: "Unknown") }
                var dropdownExpanded by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "BULK CATEGORY CHANGE",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = NeutralGrassDark
                    )
                    Text(
                        text = "Assign a new category for $selectedCount selected assets:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { dropdownExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(selectedCat, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "toggle", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        DropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false }
                        ) {
                            studioCategories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface) },
                                    onClick = {
                                        selectedCat = cat
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCategoryDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, NeutralGrassDark)
                        ) {
                            Text("Cancel", fontSize = 11.sp, color = NeutralGrassDark)
                        }

                        Button(
                            onClick = {
                                onBulkCategoryChange(selectedCat)
                                showCategoryDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark),
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Confirm", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun InventoryScreen(
    items: List<GearItem>,
    totalItemsCount: Int,
    checkedOutItemsCount: Int,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    currentUserRole: UserRole,
    onAddNewGearItemClick: () -> Unit,
    onCheckOutClick: (GearItem) -> Unit,
    onCheckInClick: (GearItem) -> Unit,
    onMoveClick: (GearItem) -> Unit,
    onEditClick: (GearItem) -> Unit,
    onDeleteClick: (GearItem) -> Unit,
    onPrintLabelSelected: (GearItem) -> Unit,
    onScannerClick: () -> Unit,
    selectedIds: Set<Int> = emptySet(),
    onSelectionChanged: (Int, Boolean) -> Unit = { _, _ -> },
    onClearSelection: () -> Unit = {},
    onBulkCheckIn: () -> Unit = {},
    onBulkCheckOut: (String, String, String?) -> Unit = { _, _, _ -> },
    onBulkMove: (String) -> Unit = {},
    onBulkDelete: () -> Unit = {},
    onBulkCategoryChange: (String) -> Unit = {},
    onSellClick: (GearItem) -> Unit = {},
    studioLocations: List<String> = emptyList(),
    studioCategories: List<String> = emptyList()
) {
    var sortOption by remember { mutableStateOf("Name") }
    var sortExpanded by remember { mutableStateOf(false) }

    val sortedItems = remember(items, sortOption) {
        when (sortOption) {
            "Item Num" -> items.sortedWith { o1, o2 ->
                val int1 = o1.itemNumber.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 0
                val int2 = o2.itemNumber.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 0
                // fallback to string compare if numbers don't exist
                if (int1 != 0 || int2 != 0) int1.compareTo(int2)
                else o1.itemNumber.compareTo(o2.itemNumber)
            }
            "Name" -> items.sortedBy { it.name.lowercase() }
            "Manufacturer" -> items.sortedBy { it.manufacturer.lowercase() }
            else -> items.sortedBy { it.name.lowercase() }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Simple Single-row Unified Search, Scan & Add Action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // High-density Search field styled with Neutral Grass
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_field"),
                    placeholder = { Text("Search inventory...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = NeutralGrassDark, modifier = Modifier.size(16.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = NeutralGrassDark, modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = NeutralGrassLight,
                        focusedContainerColor = NeutralGrassLight,
                        focusedBorderColor = NeutralGrassMedium,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                // High-density "Add Inventory" CTA button (Accessible for all role metadata, with fallback handling)
                Button(
                    onClick = onAddNewGearItemClick,
                    colors = ButtonDefaults.buttonColors(containerColor = NeutralGrassDark, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(46.dp)
                        .testTag("add_gear_fab"),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add inventory item",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Add Item",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }
            }

            // Clean Mini-Header for Listing
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "INVENTORY LISTING (${items.size} ITEMS)",
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = NeutralGrassDark
                )

                if (items.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            TextButton(
                                onClick = { sortExpanded = true },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = "Sort: $sortOption",
                                    color = NeutralGrassDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Sort Icon", tint = NeutralGrassDark, modifier = Modifier.size(14.dp))
                            }
                            DropdownMenu(
                                expanded = sortExpanded,
                                onDismissRequest = { sortExpanded = false }
                            ) {
                                listOf("Item Num", "Name", "Manufacturer").forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            sortOption = option
                                            sortExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        val allSelected = items.all { selectedIds.contains(it.id) }
                        TextButton(
                            onClick = {
                                if (allSelected) {
                                    onClearSelection()
                                } else {
                                    items.forEach { onSelectionChanged(it.id, true) }
                                }
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = if (allSelected) "Deselect All" else "Select All",
                                color = NeutralGrassDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // High-density Gear Listing Viewport
            if (items.isEmpty()) {
                EmptyListPlaceholder()
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gear_lazy_list"),
                    contentPadding = PaddingValues(bottom = if (selectedIds.isNotEmpty()) 120.dp else 80.dp, start = 16.dp, end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sortedItems, key = { it.id }) { gear ->
                        GearItemCard(
                            item = gear,
                            currentUserRole = currentUserRole,
                            onCheckOutClick = { onCheckOutClick(gear) },
                            onCheckInClick = { onCheckInClick(gear) },
                            onMoveClick = { onMoveClick(gear) },
                            onEditClick = { onEditClick(gear) },
                            onDeleteClick = { onDeleteClick(gear) },
                            onPrintLabelSelected = { onPrintLabelSelected(gear) },
                            isSelected = selectedIds.contains(gear.id),
                            onSelectionChanged = { isChecked -> onSelectionChanged(gear.id, isChecked) },
                            onSellClick = { onSellClick(gear) }
                        )
                    }
                }
            }
        }

        // Overlay: Floating bulk command actions panel when items are selected
        if (selectedIds.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                BulkCommandPanel(
                    selectedCount = selectedIds.size,
                    onClearSelection = onClearSelection,
                    onBulkCheckIn = onBulkCheckIn,
                    onBulkCheckOut = onBulkCheckOut,
                    onBulkMove = onBulkMove,
                    studioLocations = studioLocations,
                    canDelete = (currentUserRole == UserRole.ADMIN),
                    onBulkDelete = onBulkDelete,
                    onBulkCategoryChange = onBulkCategoryChange,
                    studioCategories = studioCategories
                )
            }
        }
    }
}

@Composable
fun StatsBanner(total: Int, checkedOut: Int, remaining: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp) // even tighter padding
            .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        StatItemColumn(number = "$total", label = "TOTAL UNIT", color = MaterialTheme.colorScheme.onSurface)
        Box(modifier = Modifier.width(1.dp).height(32.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)).align(Alignment.CenterVertically))
        StatItemColumn(number = "$checkedOut", label = "OUT", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(modifier = Modifier.width(1.dp).height(32.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)).align(Alignment.CenterVertically))
        StatItemColumn(number = "$remaining", label = "IN HOUSE", color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun StatItemColumn(number: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = number, fontSize = 20.sp, fontWeight = FontWeight.Black, color = color)
        Text(text = label, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun FilterBadgeCompact(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    val isFiltered = value != "All" && value != "All Statuses"
    val backgroundColor = if (isFiltered) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val contentColor = if (isFiltered) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (isFiltered) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(backgroundColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .height(36.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$label: ",
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
                color = contentColor.copy(alpha = 0.7f)
            )
            Text(
                text = value,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = contentColor.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
fun GearItemCard(
    item: GearItem,
    currentUserRole: UserRole,
    onCheckOutClick: () -> Unit,
    onCheckInClick: () -> Unit,
    onMoveClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onPrintLabelSelected: () -> Unit,
    isSelected: Boolean = false,
    onSelectionChanged: (Boolean) -> Unit = {},
    onSellClick: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val isCheckedIn = item.status != "Checked Out"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (expanded) Color.Black else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { expanded = !expanded }
            .testTag("gear_item_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp) // Tighter padding for high-density spacing
        ) {
            // Collapsed Info Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Checkbox for bulk status selection
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onSelectionChanged(it) },
                    modifier = Modifier.size(24.dp),
                    colors = CheckboxDefaults.colors(
                        checkedColor = NeutralGrassDark,
                        uncheckedColor = NeutralGrassDark.copy(alpha = 0.6f)
                    )
                )

                // Status Indicator Dot: solid NeutralGrassDark for Checked In / Outline circle for Checked Out
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isCheckedIn) NeutralGrassDark else Color.White)
                        .border(1.dp, if (isCheckedIn) NeutralGrassDark else Color.Black, CircleShape)
                )

                // Main metadata Column
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.manufacturer.uppercase(Locale.getDefault()).ifEmpty { "STUDIO" },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "•",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = item.category.uppercase(Locale.getDefault()),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    Text(
                        text = item.itemNumber.ifEmpty { "N/A" },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )

                    Text(
                        text = item.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Single compact metadata line: Location room + Optional Serial
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = item.location,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (item.serialNumber.isNotEmpty()) {
                            Text(
                                text = "•",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Text(
                                text = "S/N: ${item.serialNumber}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Small Status Action Indicator & share button nesting
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    IconButton(
                        onClick = onPrintLabelSelected,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share tag",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    Text(
                        text = if (isCheckedIn) "AVAILABLE" else "OUT",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isCheckedIn) NeutralGrassDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            // Expanded details area
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    Divider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(8.dp))

                    // If checked out details
                    if (!isCheckedIn) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(5.dp).background(Color.Black, CircleShape))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Occupant: ${item.checkedOutTo ?: "Staff"} (${getRelativeTime(item.checkedOutAt)})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (item.notes.isNotEmpty()) {
                        Text(
                            text = "Hardware Notes",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = item.notes,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // More Details
                    Text(
                        text = "Asset Tag / MB Number: ${item.itemNumber}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    Text(
                        text = "Manufacturer: ${item.manufacturer.ifEmpty { "Unknown" }}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    Text(
                        text = "Category: ${item.category.ifEmpty { "Uncategorized" }}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    Text(
                        text = "Acquired From: ${item.acquiredFrom.ifEmpty { "Unknown" }}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    // Quick status change & management buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentUserRole == UserRole.VIEWER) {
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Locked",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Read-only (Viewer)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            if (!isCheckedIn) {
                                Button(
                                    onClick = onCheckInClick,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("action_checkin_cta"),
                                    contentPadding = PaddingValues(horizontal = 16.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "checkin", tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Check In Item", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = onCheckOutClick,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("action_checkout_cta"),
                                    contentPadding = PaddingValues(horizontal = 16.dp)
                                ) {
                                    Icon(Icons.Default.ArrowForward, contentDescription = "checkout", tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Check Out / Deploy", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Edit / Delete / Sell (Admin only)
                        if (currentUserRole == UserRole.ADMIN) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (onSellClick != null && item.status != "Sold") {
                                    IconButton(
                                        onClick = onSellClick,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .border(1.dp, Color(0xFF22C55E).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ShoppingCart,
                                            contentDescription = "Mark as Sold",
                                            tint = Color(0xFF22C55E),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onEditClick,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Create,
                                        contentDescription = "Edit data",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                IconButton(
                                    onClick = onDeleteClick,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Item",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyListPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = "No items",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Console Clear",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "No studio hardware matches the specified filter settings. Clear search keywords or select a different room shelf.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            lineHeight = 18.sp
        )
    }
}

@Composable
fun TimelineScreen(
    logs: List<CheckoutLog>,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "AUDIT REGISTRY",
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "History of gear checkout activity & movements",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (logs.isNotEmpty()) {
                TextButton(onClick = onClearLogs) {
                    Text("Clear Log", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        }

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No movements recorded in audit timeline yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("timeline_lazy_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(logs) { log ->
                    TimelineLogCard(log = log)
                }
            }
        }
    }
}

@Composable
fun TimelineLogCard(log: CheckoutLog) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Action Icon Badge left side
            val (icon, color) = when (log.action) {
                "Check Out" -> Icons.Default.ArrowBack to MaterialTheme.colorScheme.tertiary
                "Check In" -> Icons.Default.Check to Color(0xFF00E676)
                "Move" -> Icons.Default.Place to MaterialTheme.colorScheme.primary
                else -> Icons.Default.Info to MaterialTheme.colorScheme.secondary
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(color.copy(alpha = 0.12f), shape = CircleShape)
                    .border(1.dp, color.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = log.action, tint = color, modifier = Modifier.size(16.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = log.gearItemName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(log.timestamp)),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Detail message
                val logText = when (log.action) {
                    "Check Out" -> "Checked out by ${log.user} from ${log.fromLocation}"
                    "Check In" -> "Returned to storage drawer in ${log.toLocation} by ${log.user}"
                    "Move" -> "Transferred from ${log.fromLocation} → ${log.toLocation} by ${log.user}"
                    "Add Item" -> "Registered new item in ${log.toLocation}"
                    else -> "${log.action} action submitted."
                }

                Text(
                    text = logText,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )

                if (!log.notes.isNullOrEmpty() && log.notes != "-" && log.notes != "Checked out for tracking") {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Note: ${log.notes}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpreadsheetImportScreen(
    viewModel: GearViewModel
) {
    val context = LocalContext.current

    val csvTemplateContent = "Asset Tag,Item Name,Brand Name,Serial Number,Location,Acquired From,Notes\n" +
            "MB001,Distressor,Empirical Labs,SN992,Studio B,Sweetwater,Vocal Limiting\n" +
            "MB002,U87,Neumann,SN42,Closet,VintageKing,Main Mic\n" +
            "MB003,Tube Screamer,Ibanez,TS9001,Studio C,Guitar Center,Green pedal\n"

    val createDocumentLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.openOutputStream(it)?.use { outputStream ->
                    outputStream.write(csvTemplateContent.toByteArray())
                }
                Toast.makeText(context, "Template saved to Documents", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to write file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val openDocumentLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            try {
                val inputStream = context.contentResolver.openInputStream(it)
                val content = inputStream?.bufferedReader()?.use { reader -> reader.readText() }
                if (content != null) {
                    // Auto-parse on load
                    val rowCount = viewModel.importSpreadsheetData(content)
                    if (rowCount > 0) {
                        Toast.makeText(context, "Injected $rowCount items successfully!", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Failed to parse columns. Check standard columns format.", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to read file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Column {
            Text(
                text = "SPREADSHEET SYNCHRONIZATION",
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )
            Text(
                text = "Download template or select your CSV/Excel spreadsheet to bulk inject new hardware assets directly into the application database.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Template schema assistant guides
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.12f)),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Expected Columns (Header row is optional):",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    TextButton(
                        onClick = { createDocumentLauncher.launch("StudioGear_Template.csv") },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Download Template", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    text = "Asset Tag | Item Name | Brand Name | Serial Number | Location | Acquired From | Notes",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Example row: MB001 | Distressor | Empirical Labs | SN992 | Studio B | Sweetwater | Vocal Limiting",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Buttons row
        Button(
            onClick = {
                openDocumentLauncher.launch(arrayOf("text/comma-separated-values", "text/csv", "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "*/*"))
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.Add, contentDescription = "select file", modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Select Spreadsheet File (.csv, .xlsx)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.background)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // System Restore panel for developers / testing
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.05f)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Admin Panel",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                    modifier = Modifier.padding(start = 6.dp)
                )

                Row {
                    TextButton(
                        onClick = {
                            viewModel.resetInventoryToDefaults()
                            Toast.makeText(context, "Inventory formatted and re-seeded defaults successfully", Toast.LENGTH_LONG).show()
                        }
                    ) {
                        Text("Load Safe Defaults", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun StudioSettingsDialog(
    currentRole: UserRole,
    onRoleSelected: (UserRole) -> Unit,
    viewModel: GearViewModel,
    onDismiss: () -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var isImportSectionExpanded by remember { mutableStateOf(false) }
    var showEraseConfirm by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    var showPinPromptForRole by remember { mutableStateOf<UserRole?>(null) }
    val logs by viewModel.allLogs.collectAsStateWithLifecycle()
    val allGearRaw by viewModel.allItems.collectAsStateWithLifecycle()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(16.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(2.dp, Color.Black, RoundedCornerShape(16.dp)),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header of Dialog
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CONSOLE SETTINGS",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Divider(color = MaterialTheme.colorScheme.onSurface, thickness = 1.dp, modifier = Modifier.padding(vertical = 8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Section 1: User privilege selector
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "ENGINEER AUTHORIZATION ROLE",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                UserRole.values().forEach { r ->
                                    val isSelected = r == currentRole
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) Color.Black else MaterialTheme.colorScheme.surfaceVariant)
                                            .border(1.dp, if (isSelected) Color.Black else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                            .clickable {
                                                if (r == UserRole.ADMIN) {
                                                    showPinPromptForRole = r
                                                } else {
                                                    onRoleSelected(r)
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = when (r) {
                                                UserRole.ADMIN -> Icons.Default.Lock
                                                UserRole.TECHNICIAN -> Icons.Default.Build
                                                UserRole.VIEWER -> Icons.Default.AccountBox
                                            },
                                            contentDescription = r.name,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (isSelected) Color.White else Color.Black
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = r.name,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color.White else Color.Black
                                            )
                                            val desc = when (r) {
                                                UserRole.ADMIN -> "Full admin command: add, check-in, check-out, transfer, remove and format assets."
                                                UserRole.TECHNICIAN -> "Transfer, fast check-in and check-out tracking."
                                                UserRole.VIEWER -> "Read-only inventory dashboard review & analytics."
                                            }
                                            Text(
                                                text = desc,
                                                fontSize = 9.sp,
                                                color = if (isSelected) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant,
                                                lineHeight = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Interface Settings & Extras
                    item {
                        val isDark by viewModel.isDarkMode.collectAsStateWithLifecycle()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "INTERFACE PREFERENCES",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Dark Mode", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                }
                                androidx.compose.material3.Switch(
                                    checked = isDark,
                                    onCheckedChange = { viewModel.isDarkMode.value = it },
                                    colors = androidx.compose.material3.SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color.Black
                                    )
                                )
                            }
                        }
                    }

                    // Add User via Invite Code
                    item {
                        var inviteCode by remember { mutableStateOf("") }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "INVITE USERS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = inviteCode,
                                    onValueChange = { inviteCode = it },
                                    placeholder = { Text("Enter Invite Code", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    textStyle = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                    )
                                )
                                Button(
                                    onClick = { 
                                        if (inviteCode == "MBS-TECH") {
                                            viewModel.currentUserRole.value = UserRole.TECHNICIAN
                                            Toast.makeText(context, "Elevated to TECHNICIAN", Toast.LENGTH_SHORT).show()
                                        } else if (inviteCode == "MBS-ADMIN") {
                                            viewModel.currentUserRole.value = UserRole.ADMIN
                                            Toast.makeText(context, "Elevated to ADMIN", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Invalid Code", Toast.LENGTH_SHORT).show()
                                        }
                                        inviteCode = ""
                                    },
                                    modifier = Modifier.height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                ) {
                                    Text("Redeem", fontSize = 10.sp, color = Color.White)
                                }
                            }
                        }
                    }

                    // Organization Invitations
                    item {
                        var inviteEmail by remember { mutableStateOf("") }
                        var inviteOrgId by remember { mutableStateOf("") }
                        var inviteRoleId by remember { mutableStateOf("technician_role") }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "CROSS-ORGANIZATION INVITATIONS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Send an invite to a member of another organization to access this inventory with specific permissions.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = inviteEmail,
                                    onValueChange = { inviteEmail = it },
                                    placeholder = { Text("Invite Email", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    textStyle = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                )
                                OutlinedTextField(
                                    value = inviteOrgId,
                                    onValueChange = { inviteOrgId = it },
                                    placeholder = { Text("Target Organization ID", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    textStyle = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                )
                                Button(
                                    onClick = { 
                                        if (inviteEmail.isNotBlank() && inviteOrgId.isNotBlank()) {
                                            // Make actual network call here
                                            Toast.makeText(context, "Invite sent via Enterprise API", Toast.LENGTH_SHORT).show()
                                            inviteEmail = ""
                                            inviteOrgId = ""
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.End).height(38.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                ) {
                                    Text("Send Invite", fontSize = 10.sp, color = MaterialTheme.colorScheme.surface)
                                }
                            }
                        }
                    }

                    // Section 2: Bulk assets CSV Importer
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { isImportSectionExpanded = !isImportSectionExpanded },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Send,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Spreadsheet Intake Loader",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isImportSectionExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.ArrowDropDown,
                                        contentDescription = "Expand",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                AnimatedVisibility(visible = isImportSectionExpanded) {
                                    Column(modifier = Modifier.padding(top = 10.dp)) {
                                        Text(
                                            text = "Bulk paste TSV/CSV spreadsheet rows directly from Google Sheets or Excel to load gear. Header is optional.",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 14.sp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Cols expected: Name | Manufacturer | Category | Location | Serial | Notes",
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Spacer(modifier = Modifier.height(10.dp))

                                        OutlinedTextField(
                                            value = rawText,
                                            onValueChange = { rawText = it },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(130.dp),
                                            placeholder = { Text("Paste clipboard data here...", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = MaterialTheme.colorScheme.onSurface,
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                            ),
                                            shape = RoundedCornerShape(8.dp)
                                        )

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val clip = clipboardManager.getText()
                                                    if (clip != null) {
                                                        rawText = clip.text
                                                        Toast.makeText(context, "Loaded system clipboard", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        Toast.makeText(context, "System clipboard is empty", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(36.dp),
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(1.dp, Color.Black)
                                            ) {
                                                Text("Paste Clipboard", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                            }

                                            Button(
                                                onClick = {
                                                    if (rawText.trim().isEmpty()) {
                                                        Toast.makeText(context, "Paste data columns first!", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        val rowCount = viewModel.importSpreadsheetData(rawText)
                                                        if (rowCount > 0) {
                                                            Toast.makeText(context, "Injected $rowCount items!", Toast.LENGTH_LONG).show()
                                                            rawText = ""
                                                        } else {
                                                            Toast.makeText(context, "Parser error. Check model columns.", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .height(36.dp),
                                                shape = RoundedCornerShape(6.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                                            ) {
                                                Text("Inject Rows", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(16.dp))
                                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                        Spacer(modifier = Modifier.height(8.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Console recovery:", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            TextButton(
                                                onClick = {
                                                    viewModel.resetInventoryToDefaults()
                                                    Toast.makeText(context, "Inventory defaults re-seeded", Toast.LENGTH_SHORT).show()
                                                },
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text("Reset to Defaults", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 3: Data Backup & Deletion (Admin only)
                    if (currentRole == UserRole.ADMIN) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "DATA MANAGEMENT",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = {
                                                viewModel.createLocalSave()
                                                Toast.makeText(context, "Local Save created.", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Quick Save", fontSize = 10.sp, color = Color.White)
                                        }

                                        Button(
                                            onClick = {
                                                if (viewModel.restoreLocalSave()) {
                                                    Toast.makeText(context, "Local Save Restored.", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "No local save found.", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Load Save", fontSize = 10.sp, color = Color.White)
                                        }
                                    }
                                    
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    
                                    Button(
                                        onClick = { showEraseConfirm = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                                    ) {
                                        Text("Delete All Data", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }

                                    if (showEraseConfirm) {
                                        Dialog(onDismissRequest = { showEraseConfirm = false }) {
                                            Surface(
                                                modifier = Modifier
                                                    .width(280.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(1.5.dp, Color.Red, RoundedCornerShape(12.dp)),
                                                color = Color.White
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(16.dp),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Text("BULK DELETE EVERYTHING", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.Red)
                                                    Text("This will permanently delete all gear items inside MBS Assets. This cannot be undone.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.End,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        TextButton(onClick = { showEraseConfirm = false }) {
                                                            Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                                                        }
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Button(
                                                            onClick = {
                                                                viewModel.deleteAllGear()
                                                                showEraseConfirm = false
                                                                Toast.makeText(context, "All assets deleted permanently", Toast.LENGTH_SHORT).show()
                                                            },
                                                            colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                                                            shape = RoundedCornerShape(6.dp)
                                                        ) {
                                                            Text("ERASE DATA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 4: Sold Items Archive (Admin only)
                    if (currentRole == UserRole.ADMIN) {
                        val soldItems = allGearRaw.filter { it.status == "Sold" }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
                                
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SOLD ITEMS RECORD (${soldItems.size})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (soldItems.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "No sold items recorded in system.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp
                                        )
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        soldItems.forEach { gear ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = gear.manufacturer.uppercase(Locale.getDefault()) + " • " + gear.category.uppercase(Locale.getDefault()),
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = gear.name,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "S/N: ${gear.serialNumber.ifEmpty { "N/A" }} | Sold",
                                                        fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }

                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    // Quick Restore Button
                                                    IconButton(
                                                        onClick = {
                                                            viewModel.updateGearItem(
                                                                id = gear.id,
                                                                name = gear.name,
                                                                manufacturer = gear.manufacturer,
                                                                category = gear.category,
                                                                location = gear.location,
                                                                status = "Checked In",
                                                                checkedOutTo = null,
                                                                notes = (gear.notes + "\n[Restored from Sold]").trim(),
                                                                itemNumber = gear.itemNumber,
                                                                serialNumber = gear.serialNumber
                                                            )
                                                            Toast.makeText(context, "Restored ${gear.name} to catalogue", Toast.LENGTH_SHORT).show()
                                                        },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Refresh,
                                                            contentDescription = "Restore item",
                                                            tint = NeutralGrassDark,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }

                                                    // Hard Delete Button
                                                    IconButton(
                                                        onClick = {
                                                            viewModel.deleteGearItem(gear)
                                                            Toast.makeText(context, "Permanently erased ${gear.name}", Toast.LENGTH_SHORT).show()
                                                        },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Delete,
                                                            contentDescription = "Erase permanently",
                                                            tint = Color.Red,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 3: Audit Registry Logs (Exclusive for Admin inside settings folder)
                    if (currentRole == UserRole.ADMIN) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "AUDIT REGISTRY (ADMIN ONLY)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (logs.isNotEmpty()) {
                                        TextButton(
                                            onClick = { viewModel.clearAuditLogs() },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text("Clear Logs", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (logs.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "No history logs recorded yet.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp
                                        )
                                    }
                                } else {
                                    val logTimeFormatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        // Take the last 40 entries
                                        logs.take(40).forEach { log ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp))
                                                    .padding(8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            when (log.action) {
                                                                "Check Out", "Bulk Check Out" -> Color.Red
                                                                "Check In", "Bulk Check In" -> NeutralGrassDark
                                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                            }
                                                        )
                                                )

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${log.action.uppercase()} - ${log.gearItemName}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "By ${log.user} • Room ${log.fromLocation} -> ${log.toLocation}",
                                                        fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    val logNotes = log.notes ?: ""
                                                    if (logNotes.isNotEmpty()) {
                                                        Text(
                                                            text = "Notes: $logNotes",
                                                            fontSize = 9.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                                        )
                                                    }
                                                }

                                                Text(
                                                    text = logTimeFormatter.format(Date(log.timestamp)),
                                                    fontSize = 8.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinPromptForRole != null) {
        Dialog(onDismissRequest = { showPinPromptForRole = null }) {
            Surface(
                modifier = Modifier
                    .width(280.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, Color.Black, RoundedCornerShape(16.dp)),
                color = Color.White
            ) {
                var pinText by remember { mutableStateOf("") }
                var hasError by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ADMIN AUTHORIZATION",
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Enter 4-digit Administrator PIN to gain high command authorization.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    OutlinedTextField(
                        value = pinText,
                        onValueChange = { input ->
                            if (input.length <= 4 && input.all { it.isDigit() }) {
                                pinText = input
                                hasError = false
                            }
                        },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        singleLine = true,
                        placeholder = { Text("••••", color = MaterialTheme.colorScheme.outline, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        textStyle = TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (hasError) Color.Red else Color.Black,
                            unfocusedBorderColor = if (hasError) Color.Red else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.width(120.dp)
                    )

                    if (hasError) {
                        Text(
                            text = "Incorrect PIN code. Try again.",
                            color = Color.Red,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPinPromptForRole = null },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, Color.Black)
                        ) {
                            Text("Cancel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                        }

                        Button(
                            onClick = {
                                if (pinText == "6969") {
                                    val role = showPinPromptForRole!!
                                    onRoleSelected(role)
                                    showPinPromptForRole = null
                                    Toast.makeText(context, "Elevated to ADMIN status successfully", Toast.LENGTH_SHORT).show()
                                } else {
                                    hasError = true
                                    pinText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("Confirm", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

// --- SUB-DIALOG INTERFACES ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GearFormDialog(
    isEdit: Boolean,
    itemToEdit: GearItem? = null,
    categories: List<String>,
    locations: List<String>,
    onDismiss: () -> Unit,
    onSubmit: (itemNum: String, name: String, brand: String, category: String, location: String, notes: String, serial: String) -> Unit
) {
    var itemNum by remember { mutableStateOf(itemToEdit?.itemNumber ?: "") }
    var name by remember { mutableStateOf(itemToEdit?.name ?: "") }
    var brand by remember { mutableStateOf(itemToEdit?.manufacturer ?: "") }
    var category by remember { mutableStateOf(itemToEdit?.category ?: categories.firstOrNull() ?: "") }
    var location by remember { mutableStateOf(itemToEdit?.location ?: locations.firstOrNull() ?: "") }
    var notes by remember { mutableStateOf(itemToEdit?.notes ?: "") }
    var serial by remember { mutableStateOf(itemToEdit?.serialNumber ?: "") }

    var catExpanded by remember { mutableStateOf(false) }
    var locExpanded by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("gear_form_dialog"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isEdit) "EDIT HARDWARE INFO" else "REGISTER NEW HARDWARE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    value = itemNum,
                    onValueChange = { itemNum = it },
                    label = { Text("Item Number (MB Tag)") },
                    placeholder = { Text("e.g. MB001") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Hardware Name") },
                    placeholder = { Text("e.g. U87, LA-2A, Tube Screamer") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_field_name")
                )

                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Manufacturer / Brand") },
                    placeholder = { Text("e.g., Neumann, Shure, Moog, SSL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = serial,
                    onValueChange = { serial = it },
                    label = { Text("Serial Number (S/N)") },
                    placeholder = { Text("e.g., SN39502-B") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Category selector
                ExposedDropdownSelector(
                    label = "Category Channel",
                    options = categories,
                    selectedOption = category,
                    expanded = catExpanded,
                    onExpandChange = { catExpanded = it },
                    onOptionSelect = {
                        category = it
                        catExpanded = false
                    }
                )

                // Location selector
                ExposedDropdownSelector(
                    label = "Studio Storage Room",
                    options = locations,
                    selectedOption = location,
                    expanded = locExpanded,
                    onExpandChange = { locExpanded = it },
                    onOptionSelect = {
                        location = it
                        locExpanded = false
                    }
                )

                // Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Condition / Outboard Signal Notes") },
                    placeholder = { Text("e.g. Needs power supply, paired with standard XLR...") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("form_dismiss_cta"),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = {
                            if (name.trim().isEmpty()) {
                                // Simple toast or validation
                            } else {
                                onSubmit(itemNum, name, brand, category, location, notes, serial)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("form_submit_cta"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (isEdit) "Save" else "Register", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.background)
                    }
                }
            }
        }
    }
}

@Composable
fun ExposedDropdownSelector(
    label: String,
    options: List<String>,
    selectedOption: String,
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    onOptionSelect: (String) -> Unit
) {
    Column {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .clickable { onExpandChange(!expanded) }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = selectedOption, fontSize = 14.sp)
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Dropdown icon",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandChange(false) },
            modifier = Modifier.fillMaxWidth(0.7f)
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = { onOptionSelect(option) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutSubmitDialog(
    itemName: String,
    currentLocation: String,
    locations: List<String>,
    onDismiss: () -> Unit,
    onSubmit: (engineer: String, notes: String, location: String?) -> Unit
) {
    val occupants = listOf("Will", "Rick", "Ryan", "Jack", "Dan", "Justin")
    var engineer by remember { mutableStateOf(occupants.first()) }
    var notes by remember { mutableStateOf("") }
    var location by remember { mutableStateOf(currentLocation) }
    
    var engExpanded by remember { mutableStateOf(false) }
    var locExpanded by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkout_dialog"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "CHECK OUT GEAR",
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Logging out: $itemName",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ExposedDropdownMenuBox(
                    expanded = engExpanded,
                    onExpandedChange = { engExpanded = it }
                ) {
                    OutlinedTextField(
                        value = engineer,
                        onValueChange = { engineer = it },
                        label = { Text("Engineer / Artist Name") },
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = engExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                            .testTag("checkout_engineer_input")
                    )
                    ExposedDropdownMenu(
                        expanded = engExpanded,
                        onDismissRequest = { engExpanded = false }
                    ) {
                        occupants.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    engineer = option
                                    engExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = locExpanded,
                    onExpandedChange = { locExpanded = it }
                ) {
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("New Location") },
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = locExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = locExpanded,
                        onDismissRequest = { locExpanded = false }
                    ) {
                        locations.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    location = option
                                    locExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Session / Intended Use Notes") },
                    placeholder = { Text("Recording drums, backup vocals etc.") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = {
                            if (engineer.trim().isNotEmpty()) {
                                onSubmit(engineer, notes, location)
                            }
                        },
                        enabled = engineer.trim().isNotEmpty(),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .testTag("checkout_submit_cta"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Complete Checkout", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
fun CheckinSubmitDialog(
    itemName: String,
    onDismiss: () -> Unit,
    onSubmit: (notes: String) -> Unit
) {
    var notes by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkin_dialog"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "CHECK IN REGISTER",
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    color = Color(0xFF064E3B),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Confirm return of: $itemName",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Condition / Storage Comments") },
                    placeholder = { Text("Returned in pristine clean order...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkin_notes_input"),
                    maxLines = 2
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = { onSubmit(notes) },
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .testTag("checkin_submit_cta"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC2EFD3), contentColor = Color(0xFF064E3B)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Confirm Return", fontWeight = FontWeight.Bold, color = Color(0xFF064E3B))
                    }
                }
            }
        }
    }
}

@Composable
fun QuickLocationMoveDialog(
    itemName: String,
    currentLocation: String,
    locations: List<String>,
    onDismiss: () -> Unit,
    onSelectLocation: (String) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_move_dialog"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "TRANSFER LOCATION",
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Item: $itemName",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Currently in: $currentLocation",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Select Destination Storage Shelf:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                // 3x3 Grid or dynamic flows for rapid selection targets of rooms
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val chunked = locations.chunked(3)
                    chunked.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            row.forEach { loc ->
                                val active = loc == currentLocation
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            if (!active) {
                                                onSelectLocation(loc)
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = loc,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            // Filler boxes if last row is incomplete
                            if (row.size < 3) {
                                repeat(3 - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Close")
                }
            }
        }
    }
}

// Helper: Custom relative time formatter representing clean dynamic text
fun getRelativeTime(timestamp: Long?): String {
    if (timestamp == null) return "recently"
    val diff = System.currentTimeMillis() - timestamp
    val mins = diff / 1000 / 60
    if (mins < 1) return "just now"
    if (mins < 60) return "${mins}m ago"
    val hrs = mins / 60
    if (hrs < 24) return "${hrs}h ago"
    val days = hrs / 24
    if (days == 1L) return "yesterday"
    return "${days}d ago"
}

// Simple Compose ScrollState support
@Composable
fun rememberScrollState(): androidx.compose.foundation.ScrollState {
    return androidx.compose.foundation.rememberScrollState()
}

@Composable
fun EquipmentLabelDialog(
    item: GearItem,
    onDismiss: () -> Unit,
    onQuickScanSimulation: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .testTag("equipment_label_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "RECORDING STUDIO ASSET TAG",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "PROPERTY OF RECORDING INVENTORY HUB",
                    fontWeight = FontWeight.Medium,
                    fontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.5.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Barcoding graphical projection
                val drawColor = MaterialTheme.colorScheme.onSurface
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(55.dp)
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    val code = item.itemNumber.ifEmpty { "MB0010" }
                    val barWidth = size.width / 45f
                    var currentX = 0f
                    var alternate = true

                    for (char in code) {
                        val numBars = (char.code % 4) + 1
                        for (i in 0 until numBars) {
                            if (alternate) {
                                drawRect(
                                    color = drawColor,
                                    topLeft = Offset(currentX, 0f),
                                    size = androidx.compose.ui.geometry.Size(barWidth, size.height)
                                )
                            }
                            currentX += barWidth
                            alternate = !alternate
                        }
                        currentX += barWidth / 2f
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "*${item.itemNumber.ifEmpty { "MB" + item.id }}*",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(12.dp))

                // QR Code visual vector diagram
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(90.dp)) {
                        val cellSize = size.width / 9f
                        val codeMatrix = listOf(
                            listOf(1,1,1,1,1,1,1,0,1),
                            listOf(1,0,0,0,0,0,1,0,0),
                            listOf(1,0,1,1,1,0,1,1,1),
                            listOf(1,0,1,0,1,0,1,0,1),
                            listOf(1,0,1,1,1,0,1,1,1),
                            listOf(1,0,0,0,0,0,1,0,0),
                            listOf(1,1,1,1,1,1,1,1,1),
                            listOf(0,0,0,1,0,0,0,1,0),
                            listOf(1,1,1,0,1,1,1,0,1)
                        )
                        for (row in 0 until 9) {
                            for (col in 0 until 9) {
                                val drawActive = codeMatrix[row][col] == 1 || (row == 0 && col == 0) || (row == 8 && col == 8)
                                if (drawActive) {
                                    drawRect(
                                        color = drawColor,
                                        topLeft = Offset(col * cellSize, row * cellSize),
                                        size = androidx.compose.ui.geometry.Size(cellSize, cellSize)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = item.name.uppercase(Locale.getDefault()),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "CAT: ${item.category}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onQuickScanSimulation,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Simulate scan", tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simulate Quick Scan Tag", color = Color.White)
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close Asset Tag Preview", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataCleanupGameDialog(
    allGearItems: List<GearItem>,
    categories: List<String>,
    locations: List<String>,
    onDismiss: () -> Unit,
    onSaveItem: (GearItem) -> Unit
) {
    val itemsNeedUpdate = remember {
        val isUnknown = { s: String -> 
            s.isBlank() || s.equals("na", ignoreCase = true) || 
            s.equals("n/a", ignoreCase = true) || 
            s.equals("unknown", ignoreCase = true) || 
            s.equals("null", ignoreCase = true) || s == "-"
        }
        allGearItems.filter { 
            isUnknown(it.manufacturer) || isUnknown(it.itemNumber) || 
            isUnknown(it.serialNumber) || isUnknown(it.acquiredFrom) ||
            isUnknown(it.category) || isUnknown(it.location) || isUnknown(it.status) || isUnknown(it.priceToSell)
        }
    }

    var currentIndex by remember { mutableStateOf(0) }

    if (itemsNeedUpdate.isEmpty() || currentIndex >= itemsNeedUpdate.size) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("All Done!") },
            text = { Text("No more items with unknown information. Great job!") },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text("Awesome!")
                }
            }
        )
        return
    }

    val currentItemRaw = itemsNeedUpdate[currentIndex]
    val currentItem = allGearItems.find { it.id == currentItemRaw.id } ?: currentItemRaw

    var manufacturer by remember(currentItem) { mutableStateOf(currentItem.manufacturer) }
    var itemNumber by remember(currentItem) { mutableStateOf(currentItem.itemNumber) }
    var serialNumber by remember(currentItem) { mutableStateOf(currentItem.serialNumber) }
    var acquiredFrom by remember(currentItem) { mutableStateOf(currentItem.acquiredFrom) }
    var category by remember(currentItem) { mutableStateOf(currentItem.category) }
    var status by remember(currentItem) { mutableStateOf(currentItem.status) }
    var priceToSell by remember(currentItem) { mutableStateOf(currentItem.priceToSell) }
    var location by remember(currentItem) { mutableStateOf(currentItem.location) }

    val statusOptions = listOf("Checked In", "Checked Out", "Checked Out - Externally", "In Repair", "Sold")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.9f) // Allow it to be taller if needed
                .clip(RoundedCornerShape(16.dp)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Data Cleanup Mini-Game",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Text(
                    text = "Items remaining: ${itemsNeedUpdate.size - currentIndex}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = "Name: ${currentItem.name}", fontWeight = FontWeight.Bold)
                    }
                }
                
                var catExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = catExpanded,
                    onExpandedChange = { catExpanded = it }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                    )
                    ExposedDropdownMenu(
                        expanded = catExpanded,
                        onDismissRequest = { catExpanded = false }
                    ) {
                        categories.forEach { selOption ->
                            DropdownMenuItem(
                                text = { Text(selOption) },
                                onClick = {
                                    category = selOption
                                    catExpanded = false
                                }
                            )
                        }
                    }
                }
                
                var statusExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = statusExpanded,
                    onExpandedChange = { statusExpanded = it }
                ) {
                    OutlinedTextField(
                        value = status,
                        onValueChange = { status = it },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        label = { Text("Status") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                    )
                    ExposedDropdownMenu(
                        expanded = statusExpanded,
                        onDismissRequest = { statusExpanded = false }
                    ) {
                        statusOptions.forEach { selOption ->
                            DropdownMenuItem(
                                text = { Text(selOption) },
                                onClick = {
                                    status = selOption
                                    statusExpanded = false
                                }
                            )
                        }
                    }
                }
                
                var locExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = locExpanded,
                    onExpandedChange = { locExpanded = it }
                ) {
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        label = { Text("Location") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = locExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                    )
                    ExposedDropdownMenu(
                        expanded = locExpanded,
                        onDismissRequest = { locExpanded = false }
                    ) {
                        locations.forEach { selOption ->
                            DropdownMenuItem(
                                text = { Text(selOption) },
                                onClick = {
                                    location = selOption
                                    locExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = priceToSell ?: "",
                    onValueChange = { priceToSell = it },
                    label = { Text("Price To Sell") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = manufacturer,
                    onValueChange = { manufacturer = it },
                    label = { Text("Brand / Manufacturer") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = itemNumber,
                    onValueChange = { itemNumber = it },
                    label = { Text("Item Number") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = serialNumber,
                    onValueChange = { serialNumber = it },
                    label = { Text("Serial Number") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = acquiredFrom,
                    onValueChange = { acquiredFrom = it },
                    label = { Text("Acquired From") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { currentIndex++ }) {
                        Text("Skip")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        val updated = currentItem.copy(
                            manufacturer = manufacturer,
                            itemNumber = itemNumber,
                            serialNumber = serialNumber,
                            acquiredFrom = acquiredFrom,
                            category = category,
                            status = status,
                            priceToSell = priceToSell,
                            location = location
                        )
                        onSaveItem(updated)
                        currentIndex++
                    }) {
                        Text("Save & Next")
                    }
                }
            }
        }
    }
}

@Composable
fun VirtualScannerDialog(
    allGearItems: List<GearItem>,
    onDismiss: () -> Unit,
    onScannedAndSelected: (GearItem) -> Unit
) {
    var searchItemQuery by remember { mutableStateOf("") }
    var selectedToScan by remember { mutableStateOf<GearItem?>(null) }

    // Filter list inside simulated scanner
    val matchItems = allGearItems.filter {
        it.name.contains(searchItemQuery, ignoreCase = true) ||
        it.serialNumber.contains(searchItemQuery, ignoreCase = true) ||
        it.manufacturer.contains(searchItemQuery, ignoreCase = true)
    }.take(5)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .testTag("virtual_scanner_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF18181B)) // charcoal sleek
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "VIRTUAL LASER SCANTROL",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = Color(0xFF10B981), // Emerald
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Simulated blinking sweep laser viewfinder box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(Color.Black, RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color(0xFF10B981), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    // Sweeping Laser Beam loop animation
                    val infiniteTransition = rememberInfiniteTransition(label = "laser_sweeper")
                    val laserOffset by infiniteTransition.animateFloat(
                        initialValue = 0.1f,
                        targetValue = 0.9f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1200, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "sweeper_y"
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sweepY = size.height * laserOffset
                        drawLine(
                            color = Color(0xFFEF4444),
                            start = Offset(0f, sweepY),
                            end = Offset(size.width, sweepY),
                            strokeWidth = 3f
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Simulated viewfinder",
                            tint = Color(0xFF10B981).copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "AWAITING TAG SCAN",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981).copy(alpha = 0.7f),
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Text search/selector targeting serial or name tags
                OutlinedTextField(
                    value = searchItemQuery,
                    onValueChange = { searchItemQuery = it },
                    placeholder = { Text("Tape piece tag S/N... (e.g. MB003)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color.Black,
                        unfocusedContainerColor = Color.Black,
                        focusedBorderColor = Color(0xFF10B981)
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Target scan matching list
                if (selectedToScan == null) {
                    Text(
                        text = "SELECT MATCHED ASSET TO SCAN:",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    matchItems.forEach { gear ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(Color.Black, RoundedCornerShape(8.dp))
                                .clickable { selectedToScan = gear }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(gear.name, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("${gear.manufacturer} • ${gear.location}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = gear.itemNumber.ifEmpty { "MB: NONE" },
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF10B981)
                            )
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color.Black)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Done, contentDescription = "selected", tint = Color(0xFF10B981), modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selectedToScan!!.name, fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("MB: ${selectedToScan!!.itemNumber}", fontSize = 11.sp, color = Color(0xFF10B981), fontFamily = FontFamily.Monospace)
                            }
                            TextButton(onClick = { selectedToScan = null }) {
                                Text("Change", color = Color(0xFFEF4444))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Abort Scan", color = Color.White)
                    }

                    Button(
                        onClick = {
                            selectedToScan?.let { onScannedAndSelected(it) }
                        },
                        enabled = selectedToScan != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color.Black),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Trigger Laser Beep", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DockModeDashboard(
    allGear: List<GearItem>,
    logs: List<CheckoutLog>,
    categories: List<String>,
    currentUserRole: UserRole,
    onRoleChange: (UserRole) -> Unit,
    onExitDockMode: () -> Unit,
    onCheckInOutRequest: (GearItem) -> Unit,
    onMoveClick: (GearItem) -> Unit,
    onEditClick: (GearItem) -> Unit,
    onDeleteClick: (GearItem) -> Unit,
    onBulkCategoryChange: (List<Int>, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<Int>()) }
    var liveTimerStr by remember { mutableStateOf("00:00:00") }

    val configuration = LocalConfiguration.current
    val isWideScreen = configuration.screenWidthDp > 600

    LaunchedEffect(Unit) {
        while (true) {
            val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            liveTimerStr = formatter.format(Date())
            kotlinx.coroutines.delay(1000)
        }
    }

    val filteredGear = allGear.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
        it.manufacturer.contains(searchQuery, ignoreCase = true) ||
        it.serialNumber?.contains(searchQuery, ignoreCase = true) == true
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        // Modern Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onExitDockMode,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                        .size(if (isWideScreen) 36.dp else 28.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(if (isWideScreen) 20.dp else 16.dp))
                }
                Spacer(modifier = Modifier.width(if (isWideScreen) 12.dp else 6.dp))
                Text(
                    text = "Master Desk",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (isWideScreen) 24.sp else 18.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.5).sp
                )
                if (isWideScreen) {
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = liveTimerStr,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // UI Blocks
        val listPane = @Composable {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search equipment...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredGear) { gear ->
                        val isSelected = selectedIds.contains(gear.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    if (selectedIds.contains(gear.id)) {
                                        selectedIds = selectedIds - gear.id
                                    } else {
                                        selectedIds = selectedIds + gear.id
                                    }
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("MB Tag: ${gear.itemNumber.takeIf { it.isNotBlank() } ?: "N/A"}", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(gear.name, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            
                            val isCheckedOut = gear.status == "Checked Out"
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (isCheckedOut) Color(0xFFFF3B30).copy(alpha = 0.1f) else Color(0xFF34C759).copy(alpha = 0.1f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (isCheckedOut) "OUT" else "IN",
                                    color = if (isCheckedOut) Color(0xFFFF3B30) else Color(0xFF34C759),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        val detailsPane = @Composable {
            Column(
                modifier = Modifier
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (selectedIds.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Select equipment to view details", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                    }
                } else if (selectedIds.size == 1) {
                    val gear = allGear.firstOrNull { it.id == selectedIds.first() }
                    if (gear != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(20.dp)
                        ) {
                            Text(gear.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(gear.manufacturer, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            
                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            Text("Asset Tag: ${gear.itemNumber.ifEmpty { "N/A" }}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Category: ${gear.category}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Location: ${gear.location}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Serial: ${gear.serialNumber.ifEmpty { "N/A" }}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            
                            if (gear.status == "Checked Out") {
                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Occupant: ${gear.checkedOutTo}", fontSize = 14.sp, color = Color(0xFFFF3B30), fontWeight = FontWeight.SemiBold)
                            } else {
                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Status: Available", fontSize = 14.sp, color = Color(0xFF34C759), fontWeight = FontWeight.SemiBold)
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { onCheckInOutRequest(gear) },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (gear.status == "Checked Out") Color.Black else MaterialTheme.colorScheme.onSurface)
                                ) {
                                    Text(if (gear.status == "Checked Out") "Check In" else "Check Out", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { onMoveClick(gear) },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.background, contentColor = Color.Black)
                                ) {
                                    Text("Move")
                                }
                                Button(
                                    onClick = { onEditClick(gear) },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.background, contentColor = Color.Black)
                                ) {
                                    Text("Edit")
                                }
                            }
                        }
                        
                        // Logs block
                        if (isWideScreen) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                            ) {
                                Text("Recent Actions", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(8.dp))
                                val itemLogs = logs.filter { it.gearItemId == gear.id }.sortedByDescending { it.timestamp }
                                if (itemLogs.isEmpty()) {
                                    Text("No history", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(itemLogs) { log ->
                                            Column(
                                                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)).padding(10.dp)
                                            ) {
                                                Text("${log.action} • ${log.user}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                Text(getRelativeTime(log.timestamp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Bulk Action Mode
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                            .padding(20.dp)
                    ) {
                        Text("${selectedIds.size} Items Selected", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(16.dp))

                        var bulkCategory by remember { mutableStateOf(categories.firstOrNull() ?: "") }
                        var catExpanded by remember { mutableStateOf(false) }
                        
                        ExposedDropdownMenuBox(
                            expanded = catExpanded,
                            onExpandedChange = { catExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = bulkCategory,
                                onValueChange = { bulkCategory = it },
                                modifier = Modifier.fillMaxWidth().menuAnchor(),
                                label = { Text("Bulk Change Category") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                            )
                            ExposedDropdownMenu(
                                expanded = catExpanded,
                                onDismissRequest = { catExpanded = false }
                            ) {
                                categories.forEach { selOption ->
                                    DropdownMenuItem(
                                        text = { Text(selOption) },
                                        onClick = {
                                            bulkCategory = selOption
                                            catExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = { onBulkCategoryChange(selectedIds.toList(), bulkCategory) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Apply Bulk Category", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Layout switching based on width
        if (isWideScreen) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) { listPane() }
                Box(modifier = Modifier.weight(1f)) { detailsPane() }
            }
        } else {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) { listPane() }
                // Only show details pane if items are selected on mobile to save space
                if (selectedIds.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxHeight(0.5f)) { detailsPane() }
                }
            }
        }
    }
}

@Composable
fun LocationsScreen(
    items: List<GearItem>,
    currentUserRole: UserRole,
    onCheckOutClick: (GearItem) -> Unit,
    onCheckInClick: (GearItem) -> Unit,
    onMoveClick: (GearItem) -> Unit,
    onEditClick: (GearItem) -> Unit,
    onDeleteClick: (GearItem) -> Unit,
    onPrintLabelSelected: (GearItem) -> Unit
) {
    val activeItems = items.filter { it.status != "Sold" }
    val groupedByLoc = activeItems.groupBy { it.location.ifBlank { "Unassigned" } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "LOCATION SHELVES",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Browse and manage assets grouped by physically deployed locations",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))

        if (groupedByLoc.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No location checkpoints tracked.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                groupedByLoc.forEach { (locName, locItems) ->
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Place,
                                            contentDescription = "Shelf",
                                            tint = NeutralGrassDark,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = locName.uppercase(Locale.getDefault()),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    
                                    // High-density badge count
                                    Surface(
                                        color = NeutralGrassLight,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${locItems.size} items",
                                            color = NeutralGrassDark,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                Spacer(modifier = Modifier.height(10.dp))

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    locItems.forEach { gear ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFFF9F9FB))
                                                .border(1.dp, Color(0xFFF1F1F4), RoundedCornerShape(8.dp))
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // Icon representation for active status
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(if (gear.status == "Checked Out") Color.Red else NeutralGrassDark)
                                                )
                                                Column {
                                                    Text(
                                                        text = gear.name,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "${gear.manufacturer} • ${gear.status}",
                                                        fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }

                                            // Trigger callback action parameters
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (gear.status == "Checked Out") {
                                                    IconButton(onClick = { onCheckInClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = "checkin", tint = NeutralGrassDark, modifier = Modifier.size(14.dp))
                                                    }
                                                } else {
                                                    IconButton(onClick = { onCheckOutClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.ArrowForward, contentDescription = "checkout", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                                    }
                                                }

                                                IconButton(onClick = { onMoveClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                    Icon(Icons.Default.Place, contentDescription = "move", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                                }
                                                
                                                if (currentUserRole == UserRole.ADMIN) {
                                                    IconButton(onClick = { onEditClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.Create, contentDescription = "edit", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(14.dp))
                                                    }
                                                    IconButton(onClick = { onDeleteClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.Delete, contentDescription = "delete", tint = Color.Red, modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoriesScreen(
    items: List<GearItem>,
    currentUserRole: UserRole,
    onCheckOutClick: (GearItem) -> Unit,
    onCheckInClick: (GearItem) -> Unit,
    onMoveClick: (GearItem) -> Unit,
    onEditClick: (GearItem) -> Unit,
    onDeleteClick: (GearItem) -> Unit,
    onPrintLabelSelected: (GearItem) -> Unit
) {
    val activeItems = items.filter { it.status != "Sold" }
    val groupedByCat = activeItems.groupBy { it.category.ifBlank { "Uncategorized" } }.toSortedMap()
    val expandedStates = remember { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "ASSET CATEGORIES",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Grouped and cataloged assets categorized by studio function",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))

        if (groupedByCat.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No categorized assets found.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                groupedByCat.forEach { (catName, catItems) ->
                    val isExpanded = expandedStates[catName] ?: true
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { expandedStates[catName] = !isExpanded },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = getCategoryIcon(catName),
                                            contentDescription = "Category Icon",
                                            tint = NeutralGrassDark,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = catName.uppercase(Locale.getDefault()),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        // Count flag badge
                                        Surface(
                                            color = NeutralGrassLight,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${catItems.size} items",
                                                color = NeutralGrassDark,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Toggle",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                
                                if (isExpanded) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                    Spacer(modifier = Modifier.height(10.dp))

                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        catItems.forEach { gear ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFFF9F9FB))
                                                .border(1.dp, Color(0xFFF1F1F4), RoundedCornerShape(8.dp))
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(if (gear.status == "Checked Out") Color.Red else NeutralGrassDark)
                                                )
                                                Column {
                                                    Text(
                                                        text = gear.name,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "${gear.manufacturer} • Location: ${gear.location}",
                                                        fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }

                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (gear.status == "Checked Out") {
                                                    IconButton(onClick = { onCheckInClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = "checkin", tint = NeutralGrassDark, modifier = Modifier.size(14.dp))
                                                    }
                                                } else {
                                                    IconButton(onClick = { onCheckOutClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.ArrowForward, contentDescription = "checkout", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                                    }
                                                }

                                                IconButton(onClick = { onMoveClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                    Icon(Icons.Default.Place, contentDescription = "move", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                                }
                                                
                                                if (currentUserRole == UserRole.ADMIN) {
                                                    IconButton(onClick = { onEditClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.Create, contentDescription = "edit", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(14.dp))
                                                    }
                                                    IconButton(onClick = { onDeleteClick(gear) }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.Delete, contentDescription = "delete", tint = Color.Red, modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun getCategoryIcon(categoryName: String): androidx.compose.ui.graphics.vector.ImageVector {
    val name = categoryName.lowercase(Locale.getDefault())
    return when {
        name.contains("photo") || name.contains("camera") -> Icons.Default.PlayArrow
        name.contains("audio") || name.contains("sound") -> Icons.Default.PlayArrow
        name.contains("light") -> Icons.Default.Build
        name.contains("lens") -> Icons.Default.Search
        name.contains("computer") || name.contains("pc") || name.contains("mac") -> Icons.Default.KeyboardArrowUp
        else -> Icons.Default.List
    }
}
