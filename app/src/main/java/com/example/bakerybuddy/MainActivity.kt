
package com.example.bakerybuddy

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.os.Bundle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Cream = Color(0xFFFFF8F0)
private val Cocoa = Color(0xFF60391F)
private val Toast = Color(0xFFAA6840)
private val Pale = Color(0xFFF3E4D5)
private val Green = Color(0xFF54733C)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = BakeryDb(this)
        setContent {
            BakeryApp(db)
        }
    }
}

data class Customer(val id: Long, val name: String, val phone: String)
data class Product(val id: Long, val name: String, val active: Boolean)
data class Week(val id: Long, val start: String, val end: String, val closed: Boolean)
data class OrderRow(
    val id: Long,
    val customerId: Long,
    val customer: String,
    val phone: String,
    val paid: Boolean,
    val items: String
)
data class SummaryRow(val name: String, val qty: Int)

class BakeryDb(context: Context) :
    SQLiteOpenHelper(context, "bakery.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE customers(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1)"
        )
        db.execSQL(
            "CREATE TABLE weeks(id INTEGER PRIMARY KEY AUTOINCREMENT, start_date TEXT NOT NULL, end_date TEXT NOT NULL, closed INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE week_products(week_id INTEGER NOT NULL, product_id INTEGER NOT NULL, PRIMARY KEY(week_id,product_id))"
        )
        db.execSQL(
            "CREATE TABLE orders(id INTEGER PRIMARY KEY AUTOINCREMENT, week_id INTEGER NOT NULL, customer_id INTEGER NOT NULL, paid INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE order_items(id INTEGER PRIMARY KEY AUTOINCREMENT, order_id INTEGER NOT NULL, product_id INTEGER NOT NULL, product_name TEXT NOT NULL, qty INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun values(vararg pairs: Pair<String, Any?>) =
        ContentValues().apply {
            pairs.forEach { (key, value) ->
                when (value) {
                    is String -> put(key, value)
                    is Int -> put(key, value)
                    is Long -> put(key, value)
                    is Boolean -> put(key, if (value) 1 else 0)
                    null -> putNull(key)
                }
            }
        }

    fun addCustomer(name: String, phone: String) =
        writableDatabase.insert(
            "customers", null,
            values("name" to name.trim(), "phone" to phone.trim())
        )

    fun updateCustomer(id: Long, name: String, phone: String) {
        writableDatabase.update(
            "customers",
            values("name" to name.trim(), "phone" to phone.trim()),
            "id=?",
            arrayOf(id.toString())
        )
    }

    fun customers(): List<Customer> =
        readableDatabase.rawQuery(
            "SELECT id,name,phone FROM customers ORDER BY name COLLATE NOCASE",
            null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Customer(
                            cursor.getLong(0),
                            cursor.getString(1),
                            cursor.getString(2)
                        )
                    )
                }
            }
        }

    fun addProduct(name: String) =
        writableDatabase.insert(
            "products", null,
            values("name" to name.trim(), "active" to 1)
        )

    fun updateProduct(id: Long, name: String, active: Boolean) {
        writableDatabase.update(
            "products",
            values("name" to name.trim(), "active" to active),
            "id=?",
            arrayOf(id.toString())
        )
    }

    fun products(all: Boolean = false): List<Product> {
        val filter = if (all) "" else "WHERE active=1"
        return readableDatabase.rawQuery(
            "SELECT id,name,active FROM products $filter ORDER BY name COLLATE NOCASE",
            null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Product(
                            cursor.getLong(0),
                            cursor.getString(1),
                            cursor.getInt(2) == 1
                        )
                    )
                }
            }
        }
    }

    fun currentWeek(): Week? =
        readableDatabase.rawQuery(
            "SELECT id,start_date,end_date,closed FROM weeks WHERE closed=0 ORDER BY id DESC LIMIT 1",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                Week(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getInt(3) == 1
                )
            } else null
        }

    fun weeks(): List<Week> =
        readableDatabase.rawQuery(
            "SELECT id,start_date,end_date,closed FROM weeks ORDER BY id DESC",
            null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Week(
                            cursor.getLong(0),
                            cursor.getString(1),
                            cursor.getString(2),
                            cursor.getInt(3) == 1
                        )
                    )
                }
            }
        }

    fun createWeek(start: String, end: String, ids: List<Long>): Long {
        val db = writableDatabase
        db.execSQL("UPDATE weeks SET closed=1 WHERE closed=0")
        val id = db.insert(
            "weeks", null,
            values("start_date" to start, "end_date" to end, "closed" to 0)
        )
        ids.forEach {
            db.insert(
                "week_products", null,
                values("week_id" to id, "product_id" to it)
            )
        }
        return id
    }

    fun weekProducts(weekId: Long): List<Product> =
        readableDatabase.rawQuery(
            "SELECT p.id,p.name,p.active FROM products p JOIN week_products w ON p.id=w.product_id WHERE w.week_id=? ORDER BY p.name",
            arrayOf(weekId.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Product(
                            cursor.getLong(0),
                            cursor.getString(1),
                            cursor.getInt(2) == 1
                        )
                    )
                }
            }
        }

    fun addOrder(
        week: Long,
        customer: Long,
        paid: Boolean,
        items: Map<Long, Pair<String, Int>>
    ): Long {
        val db = writableDatabase
        val id = db.insert(
            "orders", null,
            values("week_id" to week, "customer_id" to customer, "paid" to paid)
        )
        items.forEach { (productId, item) ->
            db.insert(
                "order_items", null,
                values(
                    "order_id" to id,
                    "product_id" to productId,
                    "product_name" to item.first,
                    "qty" to item.second
                )
            )
        }
        return id
    }

    fun replaceOrder(
        id: Long,
        customer: Long,
        paid: Boolean,
        items: Map<Long, Pair<String, Int>>
    ) {
        val db = writableDatabase
        db.update(
            "orders",
            values("customer_id" to customer, "paid" to paid),
            "id=?",
            arrayOf(id.toString())
        )
        db.delete("order_items", "order_id=?", arrayOf(id.toString()))
        items.forEach { (productId, item) ->
            db.insert(
                "order_items", null,
                values(
                    "order_id" to id,
                    "product_id" to productId,
                    "product_name" to item.first,
                    "qty" to item.second
                )
            )
        }
    }

    fun setPaid(id: Long, paid: Boolean) {
        writableDatabase.update(
            "orders",
            values("paid" to paid),
            "id=?",
            arrayOf(id.toString())
        )
    }

    fun deleteOrder(id: Long) {
        writableDatabase.delete("order_items", "order_id=?", arrayOf(id.toString()))
        writableDatabase.delete("orders", "id=?", arrayOf(id.toString()))
    }

    fun orders(week: Long): List<OrderRow> =
        readableDatabase.rawQuery(
            """
            SELECT o.id,c.id,c.name,c.phone,o.paid,
            COALESCE(
                (SELECT group_concat(product_name || ' × ' || qty, ', ')
                 FROM order_items WHERE order_id=o.id),
                'No items'
            )
            FROM orders o
            JOIN customers c ON c.id=o.customer_id
            WHERE o.week_id=?
            ORDER BY c.name
            """.trimIndent(),
            arrayOf(week.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        OrderRow(
                            cursor.getLong(0),
                            cursor.getLong(1),
                            cursor.getString(2),
                            cursor.getString(3),
                            cursor.getInt(4) == 1,
                            cursor.getString(5)
                        )
                    )
                }
            }
        }

    fun orderItems(orderId: Long): Map<Long, Pair<String, Int>> =
        readableDatabase.rawQuery(
            "SELECT product_id,product_name,qty FROM order_items WHERE order_id=?",
            arrayOf(orderId.toString())
        ).use { cursor ->
            buildMap {
                while (cursor.moveToNext()) {
                    put(
                        cursor.getLong(0),
                        cursor.getString(1) to cursor.getInt(2)
                    )
                }
            }
        }

    fun summary(week: Long): List<SummaryRow> =
        readableDatabase.rawQuery(
            """
            SELECT product_name,SUM(qty)
            FROM order_items i
            JOIN orders o ON o.id=i.order_id
            WHERE o.week_id=?
            GROUP BY product_name
            ORDER BY product_name
            """.trimIndent(),
            arrayOf(week.toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(SummaryRow(cursor.getString(0), cursor.getInt(1)))
                }
            }
        }

    fun backupTo(context: Context, uri: Uri) {
        writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use {
            it.moveToFirst()
        }
        val source = context.getDatabasePath("bakery.db")
        context.contentResolver.openOutputStream(uri, "w")!!.use { output ->
            source.inputStream().use { input ->
                input.copyTo(output)
            }
        }
    }

    fun restoreFrom(context: Context, uri: Uri) {
        val temp = File(context.cacheDir, "bakery_restore_check.db")

        context.contentResolver.openInputStream(uri)!!.use { input ->
            temp.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        val checkDb = SQLiteDatabase.openDatabase(
            temp.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )

        try {
            checkDb.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                if (!cursor.moveToFirst() || cursor.getString(0) != "ok") {
                    throw IllegalArgumentException(
                        "This backup is not a valid My Bakery database."
                    )
                }
            }

            val tables = mutableSetOf<String>()
            checkDb.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table'",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    tables.add(cursor.getString(0))
                }
            }

            val required = setOf(
                "customers", "products", "weeks",
                "week_products", "orders", "order_items"
            )

            if (!tables.containsAll(required)) {
                throw IllegalArgumentException(
                    "This file is not a compatible My Bakery backup."
                )
            }
        } finally {
            checkDb.close()
        }

        close()

        val target = context.getDatabasePath("bakery.db")
        target.parentFile?.mkdirs()
        temp.copyTo(target, overwrite = true)

        File(target.path + "-wal").delete()
        File(target.path + "-shm").delete()
        temp.delete()

        readableDatabase
    }
}

private enum class Page(val label: String) {
    HOME("Home"),
    ORDERS("Weekly Orders"),
    CUSTOMERS("Customers"),
    PRODUCTS("Product List"),
    SUMMARY("Baking Summary"),
    HISTORY("Previous Weeks"),
    SETTINGS("Settings")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BakeryApp(db: BakeryDb) {
    var page by remember { mutableStateOf(Page.HOME) }
    var refresh by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }

    var showCustomer by remember { mutableStateOf(false) }
    var showInlineCustomer by remember { mutableStateOf(false) }
    var newlyAddedCustomerId by remember { mutableLongStateOf(-1L) }
    var editCustomer by remember { mutableStateOf<Customer?>(null) }

    var showProduct by remember { mutableStateOf(false) }
    var editProduct by remember { mutableStateOf<Product?>(null) }

    var showWeek by remember { mutableStateOf(false) }
    var showOrder by remember { mutableStateOf(false) }
    var editOrder by remember { mutableStateOf<OrderRow?>(null) }

    var selectedWeek by remember { mutableStateOf<Week?>(null) }
    var backupMessage by remember { mutableStateOf("") }

    val context = LocalContext.current

    BackHandler(
        enabled = !showWeek && !showOrder && !showCustomer &&
            !showInlineCustomer && !showProduct && !menu
    ) {
        if (page != Page.HOME) {
            page = Page.HOME
            selectedWeek = null
        } else {
            (context as? Activity)?.finish()
        }
    }

    val current = remember(refresh) { db.currentWeek() }
    val week = selectedWeek ?: current
    val customers = remember(refresh) { db.customers() }
    val products = remember(refresh) { db.products(true) }
    val orders = remember(refresh, week) {
        week?.let { db.orders(it.id) } ?: emptyList()
    }
    val summary = remember(refresh, week) {
        week?.let { db.summary(it.id) } ?: emptyList()
    }
    val weeks = remember(refresh) { db.weeks() }

    fun changed() {
        refresh++
    }

    val createBackup =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/vnd.sqlite3")
        ) { uri ->
            if (uri != null) {
                try {
                    db.backupTo(context, uri)
                    backupMessage = "Backup saved successfully."
                } catch (e: Exception) {
                    backupMessage = "Backup failed: ${e.localizedMessage ?: "unknown error"}"
                }
            }
        }

    val restoreBackup =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                try {
                    db.restoreFrom(context, uri)
                    changed()
                    selectedWeek = null
                    backupMessage = "Backup restored successfully."
                } catch (e: Exception) {
                    backupMessage = "Restore failed: ${e.localizedMessage ?: "unknown error"}"
                }
            }
        }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Cocoa,
            secondary = Toast,
            background = Cream,
            surface = Cream
        )
    ) {
        Scaffold(
            containerColor = Cream,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "My Bakery",
                                fontWeight = FontWeight.Bold,
                                color = Cocoa
                            )
                            Text(
                                "Bake. Share. Enjoy. ♡",
                                fontSize = 12.sp,
                                color = Toast
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.Menu, "Menu", tint = Cocoa)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            page = Page.HOME
                            selectedWeek = null
                        }) {
                            Icon(Icons.Default.Home, "Home", tint = Cocoa)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Cream
                    )
                )
            }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp)
            ) {
                when (page) {
                    Page.HOME -> HomeScreen(
                        current,
                        customers.size,
                        orders.size,
                        summary.sumOf { it.qty },
                        onNewWeek = { showWeek = true },
                        onGo = { page = it }
                    )

                    Page.CUSTOMERS -> CustomersScreen(
                        customers,
                        {
                            editCustomer = it
                            showCustomer = true
                        },
                        { showCustomer = true }
                    )

                    Page.PRODUCTS -> ProductsScreen(
                        products,
                        {
                            editProduct = it
                            showProduct = true
                        },
                        { showProduct = true }
                    )

                    Page.ORDERS -> OrdersScreen(
                        week,
                        orders,
                        {
                            if (week == null) showWeek = true else showOrder = true
                        },
                        {
                            editOrder = it
                            showOrder = true
                        },
                        { id, paid ->
                            db.setPaid(id, paid)
                            changed()
                        },
                        { id ->
                            db.deleteOrder(id)
                            changed()
                        }
                    )

                    Page.SUMMARY -> SummaryScreen(week, summary, orders)

                    Page.HISTORY -> HistoryScreen(weeks) {
                        selectedWeek = it
                        page = Page.ORDERS
                    }

                    Page.SETTINGS -> SettingsScreen(
                        backupMessage,
                        { createBackup.launch("MyBakery-Backup.db") },
                        { restoreBackup.launch(arrayOf("*/*")) }
                    )
                }
            }
        }

        if (menu) {
            ModalNavigationDrawerContent(
                onDismiss = { menu = false },
                onSelect = {
                    page = it
                    selectedWeek = null
                    menu = false
                }
            )
        }

        if (showCustomer) {
            CustomerDialog(
                editCustomer,
                { name, phone ->
                    if (editCustomer == null) {
                        db.addCustomer(name, phone)
                    } else {
                        db.updateCustomer(editCustomer!!.id, name, phone)
                    }
                    showCustomer = false
                    editCustomer = null
                    changed()
                },
                {
                    showCustomer = false
                    editCustomer = null
                }
            )
        }

        if (showProduct) {
            ProductDialog(
                editProduct,
                { name, active ->
                    if (editProduct == null) {
                        db.addProduct(name)
                    } else {
                        db.updateProduct(editProduct!!.id, name, active)
                    }
                    showProduct = false
                    editProduct = null
                    changed()
                },
                {
                    showProduct = false
                    editProduct = null
                }
            )
        }

        if (showWeek) {
            WeekDialog(
                products.filter { it.active },
                { start, end, ids ->
                    db.createWeek(start, end, ids)
                    selectedWeek = null
                    page = Page.ORDERS
                    showWeek = false
                    changed()
                },
                { showWeek = false }
            )
        }

        if (showOrder) {
            OrderDialog(
                customers,
                week?.let { db.weekProducts(it.id) } ?: emptyList(),
                editOrder,
                editOrder?.let { db.orderItems(it.id) } ?: emptyMap(),
                newlyAddedCustomerId,
                { customer, paid, items ->
                    if (week != null) {
                        if (editOrder == null) {
                            db.addOrder(week.id, customer, paid, items)
                        } else {
                            db.replaceOrder(editOrder!!.id, customer, paid, items)
                        }
                    }
                    showOrder = false
                    editOrder = null
                    changed()
                },
                {
                    showOrder = false
                    editOrder = null
                },
                { showInlineCustomer = true }
            )
        }

        if (showInlineCustomer) {
            CustomerDialog(
                null,
                { name, phone ->
                    newlyAddedCustomerId = db.addCustomer(name, phone)
                    showInlineCustomer = false
                    changed()
                },
                { showInlineCustomer = false }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    week: Week?,
    customerCount: Int,
    orderCount: Int,
    itemCount: Int,
    onNewWeek: () -> Unit,
    onGo: (Page) -> Unit
) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(4.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Pale),
            shape = RoundedCornerShape(24.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(174.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.bakery_hero),
                    contentDescription = "Watercolour sourdough loaf and cinnamon roll",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                Column(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(16.dp)
                        .widthIn(max = 190.dp)
                ) {
                    Text(
                        "A little something fresh ♡",
                        color = Cocoa,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (week == null) "No active week yet"
                        else "${week.start} – ${week.end}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Cocoa
                    )
                    Text(
                        if (week == null) "Start a week to begin taking orders"
                        else "Your weekly bakery at a glance",
                        color = Cocoa,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Customers", customerCount.toString(), Modifier.weight(1f))
            StatCard("Orders", orderCount.toString(), Modifier.weight(1f))
            StatCard("Items to bake", itemCount.toString(), Modifier.weight(1f))
        }

        Text(
            "Your bakery",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = Cocoa
        )

        val navigation = listOf(
            Page.ORDERS,
            Page.CUSTOMERS,
            Page.PRODUCTS,
            Page.SUMMARY,
            Page.HISTORY
        )

        navigation.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { destination ->
                    Card(
                        Modifier
                            .weight(1f)
                            .height(76.dp)
                            .clickable { onGo(destination) },
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                destination.label,
                                fontWeight = FontWeight.SemiBold,
                                color = Cocoa
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        Button(
            onClick = onNewWeek,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Cocoa),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Start New Week")
        }

        Text(
            "Offline by design · Your bakery data stays on this device",
            fontSize = 11.sp,
            color = Toast
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                value,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = Cocoa
            )
            Text(label, fontSize = 11.sp, color = Toast)
        }
    }
}

@Composable
private fun CustomersScreen(
    rows: List<Customer>,
    onEdit: (Customer) -> Unit,
    onAdd: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Header("Customers", "Customer name and mobile number", onAdd)

        if (rows.isEmpty()) {
            EmptyMessage(
                "No customers yet",
                "Add her first customer to get started"
            )
        } else {
            LazyColumn {
                items(rows) { customer ->
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onEdit(customer) },
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        )
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    customer.name,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Cocoa
                                )
                                Text(
                                    customer.phone,
                                    color = Toast,
                                    fontSize = 13.sp
                                )
                            }
                            Icon(Icons.Default.Edit, null, tint = Toast)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductsScreen(
    rows: List<Product>,
    onEdit: (Product) -> Unit,
    onAdd: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Header("Product List", "Permanent catalogue · tap to edit", onAdd)

        if (rows.isEmpty()) {
            EmptyMessage(
                "No products yet",
                "Add sourdough, cinnamon rolls and other favourites"
            )
        } else {
            LazyColumn {
                items(rows) { product ->
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onEdit(product) },
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        )
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                product.name,
                                Modifier.weight(1f),
                                fontWeight = FontWeight.SemiBold,
                                color = Cocoa
                            )
                            Text(
                                if (product.active) "Active" else "Inactive",
                                color = if (product.active) Green else Toast,
                                fontSize = 12.sp
                            )
                            Icon(
                                Icons.Default.Edit,
                                null,
                                tint = Toast,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrdersScreen(
    week: Week?,
    rows: List<OrderRow>,
    onAdd: () -> Unit,
    onEdit: (OrderRow) -> Unit,
    onPaid: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Header(
            "Weekly Orders",
            week?.let { "${it.start} – ${it.end}" }
                ?: "Create a week before adding orders",
            onAdd,
            false,
            if (week == null) "Create Week" else "Add"
        )

        if (week == null) {
            EmptyMessage(
                "No active week",
                "Tap Create Week above to choose the products on offer and choose the products on offer"
            )
        } else if (rows.isEmpty()) {
            EmptyMessage("No orders yet", "Add the first customer order")
        } else {
            LazyColumn {
                items(rows) { order ->
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clickable { onEdit(order) }
                                ) {
                                    Text(
                                        order.customer,
                                        fontWeight = FontWeight.Bold,
                                        color = Cocoa
                                    )
                                    Text(
                                        order.phone,
                                        fontSize = 12.sp,
                                        color = Toast
                                    )
                                }
                                TextButton(onClick = { onEdit(order) }) {
                                    Text("Edit")
                                }
                            }

                            Text(order.items, color = Cocoa, fontSize = 13.sp)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (order.paid) "Paid" else "Unpaid",
                                    color = if (order.paid) Green else Toast,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { onPaid(order.id, !order.paid) }
                                ) {
                                    Text(if (order.paid) "Mark unpaid" else "Mark paid")
                                }
                                TextButton(onClick = { onDelete(order.id) }) {
                                    Text("Cancel", color = Color(0xFF9B3E32))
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
private fun SummaryScreen(
    week: Week?,
    rows: List<SummaryRow>,
    orders: List<OrderRow>
) {
    Column(Modifier.fillMaxSize()) {
        Text(
            "Baking Summary",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Cocoa
        )
        Text(
            week?.let { "${it.start} – ${it.end}" } ?: "No selected week",
            color = Toast
        )
        Spacer(Modifier.height(14.dp))

        if (week == null || rows.isEmpty()) {
            EmptyMessage(
                "Nothing to bake yet",
                "Customer orders will be totalled here"
            )
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(16.dp)) {
                    rows.forEach { row ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                row.name,
                                Modifier.weight(1f),
                                color = Cocoa,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                row.qty.toString(),
                                color = Cocoa,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                        }
                        HorizontalDivider(color = Pale)
                    }

                    Text(
                        "${rows.sumOf { it.qty }} total items · ${orders.size} customer orders",
                        Modifier.padding(top = 12.dp),
                        color = Toast,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(
    weeks: List<Week>,
    onOpen: (Week) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Text(
            "Previous Weeks",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Cocoa
        )
        Text("Choose a week to review its orders", color = Toast)
        Spacer(Modifier.height(12.dp))

        if (weeks.isEmpty()) {
            EmptyMessage("No weeks saved", "Your completed weeks will appear here")
        } else {
            LazyColumn {
                items(weeks) { week ->
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onOpen(week) },
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        )
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${week.start} – ${week.end}",
                                    fontWeight = FontWeight.SemiBold,
                                    color = Cocoa
                                )
                                Text(
                                    if (week.closed) "Completed" else "Current week",
                                    fontSize = 12.sp,
                                    color = Toast
                                )
                            }
                            Icon(
                                Icons.Default.ChevronRight,
                                null,
                                tint = Toast
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    message: String,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Text(
            "Settings",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Cocoa
        )
        Spacer(Modifier.height(12.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Offline storage",
                    fontWeight = FontWeight.Bold,
                    color = Cocoa
                )
                Text(
                    "Customers, products and orders are stored on this Android device.\n" +
                        "The app works without internet or an account.",
                    color = Toast
                )

                HorizontalDivider(color = Pale)

                Text(
                    "Backup and restore",
                    fontWeight = FontWeight.Bold,
                    color = Cocoa
                )
                Text(
                    "Save a complete database backup to a location you choose, such as Downloads or Google Drive.\n" +
                        "Restore a previous My Bakery backup when needed.",
                    color = Toast
                )

                Button(
                    onClick = onBackup,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Backup, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Back up data")
                }

                OutlinedButton(
                    onClick = onRestore,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Restore, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Restore backup")
                }

                Text(
                    "Important: restoring replaces all current app data with the selected backup.\n" +
                        "Back up your current data first if you want to keep it.",
                    color = Toast,
                    fontSize = 12.sp
                )

                if (message.isNotBlank()) {
                    Text(
                        message,
                        color = Cocoa,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(
    title: String,
    subtitle: String,
    onAdd: () -> Unit,
    disabled: Boolean = false,
    actionLabel: String = "Add"
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = Cocoa
            )
            Text(subtitle, fontSize = 12.sp, color = Toast)
        }

        FilledTonalButton(
            onClick = onAdd,
            enabled = !disabled
        ) {
            Icon(Icons.Default.Add, null)
            Text(actionLabel)
        }
    }
}

@Composable
private fun EmptyMessage(title: String, subtitle: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("🍞", fontSize = 42.sp)
        Spacer(Modifier.height(8.dp))
        Text(title, fontWeight = FontWeight.Bold, color = Cocoa)
        Text(subtitle, color = Toast, fontSize = 13.sp)
    }
}

@Composable
private fun ModalNavigationDrawerContent(
    onDismiss: () -> Unit,
    onSelect: (Page) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("My Bakery", color = Cocoa) },
        text = {
            Column {
                Page.values().forEach { page ->
                    TextButton(
                        onClick = { onSelect(page) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            page.label,
                            Modifier.fillMaxWidth(),
                            color = Cocoa
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
        containerColor = Cream
    )
}

@Composable
private fun CustomerDialog(
    existing: Customer?,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "Add Customer" else "Edit Customer")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("Customer name") },
                    singleLine = true
                )
                OutlinedTextField(
                    phone,
                    { phone = it },
                    label = { Text("Mobile number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, phone) },
                enabled = name.isNotBlank() && phone.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ProductDialog(
    existing: Product?,
    onSave: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var active by remember { mutableStateOf(existing?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "Add Product" else "Edit Product")
        },
        text = {
            Column {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("Product name") },
                    singleLine = true
                )

                if (existing != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(active, { active = it })
                        Text("Available in catalogue")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, active) },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekDialog(
    products: List<Product>,
    onSave: (String, String, List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val today = remember { System.currentTimeMillis() }
    var startMillis by remember { mutableLongStateOf(today) }
    var endMillis by remember { mutableLongStateOf(today + 7L * 24L * 60L * 60L * 1000L) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    val chosen = remember { mutableStateListOf<Long>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start New Week") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showStartPicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarToday, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start: ${dateFormat.format(Date(startMillis))}")
                }

                OutlinedButton(
                    onClick = { showEndPicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Event, null)
                    Spacer(Modifier.width(8.dp))
                    Text("End: ${dateFormat.format(Date(endMillis))}")
                }

                Text(
                    "The end date is set to 7 days after the start date. You can change it if needed.",
                    color = Toast,
                    fontSize = 12.sp
                )

                HorizontalDivider(color = Pale)
                Text("Select the products offered this week", fontWeight = FontWeight.SemiBold)

                if (products.isEmpty()) {
                    Text("Add products in Product List first", color = Toast)
                } else {
                    Column(Modifier.heightIn(max = 220.dp)) {
                        products.forEach { product ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = chosen.contains(product.id),
                                    onCheckedChange = { checked ->
                                        if (checked) chosen.add(product.id)
                                        else chosen.remove(product.id)
                                    }
                                )
                                Text(product.name)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        dateFormat.format(Date(startMillis)),
                        dateFormat.format(Date(endMillis)),
                        chosen.toList()
                    )
                },
                enabled = endMillis >= startMillis && chosen.isNotEmpty()
            ) {
                Text("Create Week")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showStartPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = startMillis)
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { selected ->
                        startMillis = selected
                        endMillis = selected + 7L * 24L * 60L * 60L * 1000L
                    }
                    showStartPicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showEndPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = endMillis)
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { endMillis = it }
                    showEndPicker = false
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showEndPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderDialog(
    customers: List<Customer>,
    products: List<Product>,
    existing: OrderRow?,
    initial: Map<Long, Pair<String, Int>>,
    newlyAddedCustomerId: Long,
    onSave: (Long, Boolean, Map<Long, Pair<String, Int>>) -> Unit,
    onDismiss: () -> Unit,
    onAddCustomer: () -> Unit
) {
    var customerId by remember {
        mutableLongStateOf(
            existing?.customerId ?: customers.firstOrNull()?.id ?: -1L
        )
    }

    var paid by remember { mutableStateOf(existing?.paid ?: false) }

    val quantities = remember {
        mutableStateMapOf<Long, String>().apply {
            initial.forEach { (id, item) ->
                put(id, item.second.toString())
            }
        }
    }

    var customerExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(newlyAddedCustomerId) {
        if (newlyAddedCustomerId > 0L) customerId = newlyAddedCustomerId
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "New Order" else "Edit Order")
        },
        text = {
            Column(
                Modifier.heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (customers.isEmpty()) {
                    Text("No customers yet. Add one below.", color = Toast)
                } else {
                    ExposedDropdownMenuBox(
                        expanded = customerExpanded,
                        onExpandedChange = { customerExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = customers.firstOrNull {
                                it.id == customerId
                            }?.name ?: "Select customer",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Customer") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(
                                    customerExpanded
                                )
                            },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )

                        ExposedDropdownMenu(
                            expanded = customerExpanded,
                            onDismissRequest = {
                                customerExpanded = false
                            }
                        ) {
                            customers.forEach { customer ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${customer.name} · ${customer.phone}")
                                    },
                                    onClick = {
                                        customerId = customer.id
                                        customerExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onAddCustomer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PersonAdd, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add a new customer")
                }

                Text(
                    "Products for this week",
                    fontWeight = FontWeight.SemiBold,
                    color = Cocoa
                )

                if (products.isEmpty()) {
                    Text(
                        "No products selected for this week",
                        color = Toast
                    )
                } else {
                    products.forEach { product ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                product.name,
                                Modifier.weight(1f),
                                color = Cocoa,
                                fontSize = 13.sp
                            )

                            OutlinedTextField(
                                value = quantities[product.id] ?: "",
                                onValueChange = { value ->
                                    quantities[product.id] =
                                        value.filter { it.isDigit() }.take(3)
                                },
                                label = { Text("Qty") },
                                singleLine = true,
                                modifier = Modifier.width(86.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number
                                )
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = paid,
                        onCheckedChange = { paid = it }
                    )
                    Text("Payment received")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val items = products.mapNotNull { product ->
                        val quantity =
                            quantities[product.id]?.toIntOrNull() ?: 0

                        if (quantity > 0) {
                            product.id to (product.name to quantity)
                        } else {
                            null
                        }
                    }.toMap()

                    if (customerId > 0 && items.isNotEmpty()) {
                        onSave(customerId, paid, items)
                    }
                },
                enabled = customerId > 0 &&
                    quantities.values.any {
                        (it.toIntOrNull() ?: 0) > 0
                    }
            ) {
                Text("Save Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}