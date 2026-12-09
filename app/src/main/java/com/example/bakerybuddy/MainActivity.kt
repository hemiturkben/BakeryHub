package com.example.bakerybuddy

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import android.net.Uri
import android.database.DatabaseUtils
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Cream = Color(0xFFFFF8F0)
private val Cocoa = Color(0xFF60391F)
private val Toast = Color(0xFFAA6840)
private val Pale = Color(0xFFF3E4D5)
private val Green = Color(0xFF54733C)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = BakeryDb(this)
        setContent { BakeryApp(db) }
    }
}

data class Customer(val id: Long, val name: String, val phone: String)
data class Product(val id: Long, val name: String, val active: Boolean)
data class Week(val id: Long, val start: String, val end: String, val closed: Boolean)
data class OrderRow(val id: Long, val customerId: Long, val customer: String, val phone: String, val paid: Boolean, val items: String)
data class SummaryRow(val name: String, val qty: Int)

class BakeryDb(context: Context) : SQLiteOpenHelper(context, "bakery.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE customers(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT NOT NULL)")
        db.execSQL("CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE TABLE weeks(id INTEGER PRIMARY KEY AUTOINCREMENT, start_date TEXT NOT NULL, end_date TEXT NOT NULL, closed INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE week_products(week_id INTEGER NOT NULL, product_id INTEGER NOT NULL, PRIMARY KEY(week_id,product_id))")
        db.execSQL("CREATE TABLE orders(id INTEGER PRIMARY KEY AUTOINCREMENT, week_id INTEGER NOT NULL, customer_id INTEGER NOT NULL, paid INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE order_items(id INTEGER PRIMARY KEY AUTOINCREMENT, order_id INTEGER NOT NULL, product_id INTEGER NOT NULL, product_name TEXT NOT NULL, qty INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    private fun values(vararg pairs: Pair<String, Any?>) = ContentValues().apply { pairs.forEach { (k,v) -> when(v) { is String -> put(k,v); is Int -> put(k,v); is Long -> put(k,v); is Boolean -> put(k,if(v) 1 else 0); null -> putNull(k) } } }
    fun addCustomer(name:String, phone:String) = writableDatabase.insert("customers",null,values("name" to name.trim(),"phone" to phone.trim()))
    fun updateCustomer(id:Long,name:String,phone:String) { writableDatabase.update("customers",values("name" to name.trim(),"phone" to phone.trim()),"id=?", arrayOf(id.toString())) }
    fun customers():List<Customer> = readableDatabase.rawQuery("SELECT id,name,phone FROM customers ORDER BY name COLLATE NOCASE",null).use { c -> buildList { while(c.moveToNext()) add(Customer(c.getLong(0),c.getString(1),c.getString(2))) } }
    fun addProduct(name:String) = writableDatabase.insert("products",null,values("name" to name.trim(),"active" to 1))
    fun updateProduct(id:Long,name:String,active:Boolean) { writableDatabase.update("products",values("name" to name.trim(),"active" to active),"id=?",arrayOf(id.toString())) }
    fun products(all:Boolean=false):List<Product> = readableDatabase.rawQuery("SELECT id,name,active FROM products ${if(all) "" else "WHERE active=1"} ORDER BY name COLLATE NOCASE",null).use { c -> buildList { while(c.moveToNext()) add(Product(c.getLong(0),c.getString(1),c.getInt(2)==1)) } }
    fun currentWeek():Week? = readableDatabase.rawQuery("SELECT id,start_date,end_date,closed FROM weeks WHERE closed=0 ORDER BY id DESC LIMIT 1",null).use { c -> if(c.moveToFirst()) Week(c.getLong(0),c.getString(1),c.getString(2),c.getInt(3)==1) else null }
    fun weeks():List<Week> = readableDatabase.rawQuery("SELECT id,start_date,end_date,closed FROM weeks ORDER BY id DESC",null).use { c -> buildList { while(c.moveToNext()) add(Week(c.getLong(0),c.getString(1),c.getString(2),c.getInt(3)==1)) } }
    fun createWeek(start:String,end:String,ids:List<Long>):Long { val d=writableDatabase; d.execSQL("UPDATE weeks SET closed=1 WHERE closed=0"); val id=d.insert("weeks",null,values("start_date" to start,"end_date" to end,"closed" to 0)); ids.forEach { d.insert("week_products",null,values("week_id" to id,"product_id" to it)) }; return id }
    fun weekProducts(weekId:Long):List<Product> = readableDatabase.rawQuery("SELECT p.id,p.name,p.active FROM products p JOIN week_products w ON p.id=w.product_id WHERE w.week_id=? ORDER BY p.name",arrayOf(weekId.toString())).use { c -> buildList { while(c.moveToNext()) add(Product(c.getLong(0),c.getString(1),c.getInt(2)==1)) } }
    fun addOrder(week:Long,customer:Long,paid:Boolean,items:Map<Long,Pair<String,Int>>):Long { val d=writableDatabase; val id=d.insert("orders",null,values("week_id" to week,"customer_id" to customer,"paid" to paid)); items.forEach { (pid,v) -> d.insert("order_items",null,values("order_id" to id,"product_id" to pid,"product_name" to v.first,"qty" to v.second)) }; return id }
    fun replaceOrder(id:Long,customer:Long,paid:Boolean,items:Map<Long,Pair<String,Int>>) { val d=writableDatabase; d.update("orders",values("customer_id" to customer,"paid" to paid),"id=?",arrayOf(id.toString())); d.delete("order_items","order_id=?",arrayOf(id.toString())); items.forEach { (pid,v) -> d.insert("order_items",null,values("order_id" to id,"product_id" to pid,"product_name" to v.first,"qty" to v.second)) } }
    fun setPaid(id:Long,paid:Boolean) { writableDatabase.update("orders",values("paid" to paid),"id=?",arrayOf(id.toString())) }
    fun deleteOrder(id:Long) { writableDatabase.delete("order_items","order_id=?",arrayOf(id.toString())); writableDatabase.delete("orders","id=?",arrayOf(id.toString())) }
    fun orders(week:Long):List<OrderRow> = readableDatabase.rawQuery("SELECT o.id,c.id,c.name,c.phone,o.paid,COALESCE((SELECT group_concat(product_name || ' × ' || qty, ', ') FROM order_items WHERE order_id=o.id),'No items') FROM orders o JOIN customers c ON c.id=o.customer_id WHERE o.week_id=? ORDER BY c.name",arrayOf(week.toString())).use { c -> buildList { while(c.moveToNext()) add(OrderRow(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getInt(4)==1,c.getString(5))) } }
    fun orderItems(orderId:Long):Map<Long,Pair<String,Int>> = readableDatabase.rawQuery("SELECT product_id,product_name,qty FROM order_items WHERE order_id=?",arrayOf(orderId.toString())).use { c -> buildMap { while(c.moveToNext()) put(c.getLong(0),c.getString(1) to c.getInt(2)) } }
    fun summary(week:Long):List<SummaryRow> = readableDatabase.rawQuery("SELECT product_name,SUM(qty) FROM order_items i JOIN orders o ON o.id=i.order_id WHERE o.week_id=? GROUP BY product_name ORDER BY product_name",arrayOf(week.toString())).use { c -> buildList { while(c.moveToNext()) add(SummaryRow(c.getString(0),c.getInt(1))) } }
    fun customerOrdersCount(id:Long):Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM orders WHERE customer_id=?",arrayOf(id.toString())).use { it.moveToFirst(); it.getInt(0) }

    fun backupTo(context: Context, uri: Uri) {
        writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
        val source = context.getDatabasePath("bakery.db")
        context.contentResolver.openOutputStream(uri, "w")!!.use { output -> source.inputStream().use { input -> input.copyTo(output) } }
    }

    fun restoreFrom(context: Context, uri: Uri) {
        val temp = File(context.cacheDir, "bakery_restore_check.db")
        context.contentResolver.openInputStream(uri)!!.use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
        val checkDb = SQLiteDatabase.openDatabase(temp.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            checkDb.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                if (!cursor.moveToFirst() || cursor.getString(0) != "ok") throw IllegalArgumentException("This backup is not a valid My Bakery database.")
            }
            val tables = mutableSetOf<String>()
            checkDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c -> while (c.moveToNext()) tables.add(c.getString(0)) }
            val required = setOf("customers", "products", "weeks", "week_products", "orders", "order_items")
            if (!tables.containsAll(required)) throw IllegalArgumentException("This file is not a compatible My Bakery backup.")
        } finally { checkDb.close() }
        close()
        val target = context.getDatabasePath("bakery.db")
        target.parentFile?.mkdirs()
        temp.copyTo(target, overwrite = true)
        File(target.path + "-wal").delete()
        File(target.path + "-shm").delete()
        temp.delete()
        readableDatabase // Reopen and validate through SQLiteOpenHelper.
    }
}

private enum class Page(val label:String) { HOME("Home"), ORDERS("Weekly Orders"), CUSTOMERS("Customers"), PRODUCTS("Product List"), SUMMARY("Baking Summary"), HISTORY("Previous Weeks"), SETTINGS("Settings") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun BakeryApp(db:BakeryDb) {
    var page by remember { mutableStateOf(Page.HOME) }
    var refresh by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var showCustomer by remember { mutableStateOf(false) }
    var editCustomer by remember { mutableStateOf<Customer?>(null) }
    var showProduct by remember { mutableStateOf(false) }
    var editProduct by remember { mutableStateOf<Product?>(null) }
    var showWeek by remember { mutableStateOf(false) }
    var showOrder by remember { mutableStateOf(false) }
    var editOrder by remember { mutableStateOf<OrderRow?>(null) }
    var selectedWeek by remember { mutableStateOf<Week?>(null) }
    var backupMessage by remember { mutableStateOf("") }
    val context = LocalContext.current
    val current = remember(refresh) { db.currentWeek() }
    val week = selectedWeek ?: current
    val customers = remember(refresh) { db.customers() }
    val products = remember(refresh) { db.products(true) }
    val activeProducts = remember(refresh) { db.products(false) }
    val orders = remember(refresh, week) { week?.let { db.orders(it.id) } ?: emptyList() }
    val summary = remember(refresh, week) { week?.let { db.summary(it.id) } ?: emptyList() }
    val weeks = remember(refresh) { db.weeks() }
    fun changed() { refresh++ }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.sqlite3")) { uri ->
        if (uri != null) { try { db.backupTo(context, uri); backupMessage = "Backup saved successfully." } catch (e: Exception) { backupMessage = "Backup failed: ${e.localizedMessage ?: "unknown error"}" } }
    }
    val restoreBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { try { db.restoreFrom(context, uri); changed(); selectedWeek = null; backupMessage = "Backup restored successfully." } catch (e: Exception) { backupMessage = "Restore failed: ${e.localizedMessage ?: "unknown error"}" } }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary=Cocoa, secondary=Toast, background=Cream, surface=Cream)) {
        Scaffold(containerColor=Cream, topBar={ TopAppBar(title={ Column { Text("My Bakery",fontWeight=FontWeight.Bold,color=Cocoa); Text("Bake. Share. Enjoy. ♡",fontSize=12.sp,color=Toast) } }, navigationIcon={ IconButton(onClick={menu=true}) { Icon(Icons.Default.Menu,"Menu",tint=Cocoa) } }, actions={ IconButton(onClick={page=Page.HOME;selectedWeek=null}) { Icon(Icons.Default.Home,"Home",tint=Cocoa) } }, colors=TopAppBarDefaults.topAppBarColors(containerColor=Cream)) }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).padding(horizontal=16.dp)) {
                when(page) {
                    Page.HOME -> HomeScreen(current,customers.size,orders.size,summary.sumOf{it.qty},onNewWeek={showWeek=true},onGo={page=it})
                    Page.CUSTOMERS -> CustomersScreen(customers, { editCustomer=it;showCustomer=true }, { showCustomer=true })
                    Page.PRODUCTS -> ProductsScreen(products,{editProduct=it;showProduct=true},{showProduct=true})
                    Page.ORDERS -> OrdersScreen(week,orders,{showOrder=true},{editOrder=it;showOrder=true},{id,paid->db.setPaid(id,paid);changed()},{id->db.deleteOrder(id);changed()})
                    Page.SUMMARY -> SummaryScreen(week,summary,orders)
                    Page.HISTORY -> HistoryScreen(weeks,current,{selectedWeek=it;page=Page.ORDERS})
                    Page.SETTINGS -> SettingsScreen(backupMessage, { createBackup.launch("MyBakery-Backup.db") }, { restoreBackup.launch(arrayOf("*/*")) })
                }
            }
        }
        if(menu) ModalNavigationDrawerContent(onDismiss={menu=false},onSelect={page=it;selectedWeek=null;menu=false})
        if(showCustomer) CustomerDialog(editCustomer,{name,phone-> if(editCustomer==null) db.addCustomer(name,phone) else db.updateCustomer(editCustomer!!.id,name,phone);showCustomer=false;editCustomer=null;changed()},{showCustomer=false;editCustomer=null})
        if(showProduct) ProductDialog(editProduct,{name,active->if(editProduct==null) db.addProduct(name) else db.updateProduct(editProduct!!.id,name,active);showProduct=false;editProduct=null;changed()},{showProduct=false;editProduct=null})
        if(showWeek) WeekDialog(products.filter{it.active},{start,end,ids->db.createWeek(start,end,ids);selectedWeek=null;page=Page.ORDERS;showWeek=false;changed()},{showWeek=false})
        if(showOrder) OrderDialog(customers,week?.let{db.weekProducts(it.id)}?: emptyList(),editOrder,editOrder?.let{db.orderItems(it.id)}?: emptyMap(),{customer,paid,items-> if(week!=null){if(editOrder==null) db.addOrder(week.id,customer,paid,items) else db.replaceOrder(editOrder!!.id,customer,paid,items)};showOrder=false;editOrder=null;changed()},{showOrder=false;editOrder=null})
    }
}

@Composable private fun HomeScreen(week:Week?,customerCount:Int,orderCount:Int,itemCount:Int,onNewWeek:()->Unit,onGo:(Page)->Unit) {
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(4.dp))
        Card(colors=CardDefaults.cardColors(containerColor=Pale),shape=RoundedCornerShape(24.dp)) { Box(Modifier.fillMaxWidth().height(174.dp)) { androidx.compose.foundation.Image(painterResource(R.drawable.bakery_hero),contentDescription="Watercolour sourdough loaf and cinnamon roll",modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop); Column(Modifier.align(Alignment.CenterStart).padding(16.dp).widthIn(max=190.dp)) { Text("A little something fresh ♡",color=Cocoa,fontSize=13.sp,fontWeight=FontWeight.SemiBold); Text(if(week==null) "No active week yet" else "${week.start} – ${week.end}",fontSize=20.sp,fontWeight=FontWeight.Bold,color=Cocoa); Text(if(week==null) "Start a week to begin taking orders" else "Your weekly bakery at a glance",color=Cocoa,fontSize=12.sp) } } }
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { StatCard("Customers",customerCount.toString(),Modifier.weight(1f)); StatCard("Orders",orderCount.toString(),Modifier.weight(1f)); StatCard("Items to bake",itemCount.toString(),Modifier.weight(1f)) }
        Text("Your bakery",fontWeight=FontWeight.Bold,fontSize=18.sp,color=Cocoa)
        val nav = listOf(Page.ORDERS,Page.CUSTOMERS,Page.PRODUCTS,Page.SUMMARY,Page.HISTORY)
        nav.chunked(2).forEach { pair -> Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { pair.forEach { p -> Card(Modifier.weight(1f).height(76.dp).clickable{onGo(p)},colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(18.dp)) { Box(Modifier.fillMaxSize().padding(14.dp),contentAlignment=Alignment.CenterStart) { Text(p.label,fontWeight=FontWeight.SemiBold,color=Cocoa) } } }; if(pair.size==1) Spacer(Modifier.weight(1f)) } }
        Button(onClick=onNewWeek,modifier=Modifier.fillMaxWidth().height(54.dp),colors=ButtonDefaults.buttonColors(containerColor=Cocoa),shape=RoundedCornerShape(16.dp)) { Icon(Icons.Default.Add,null); Spacer(Modifier.width(8.dp)); Text("Start New Week") }
        Text("Offline by design · Your bakery data stays on this device",fontSize=11.sp,color=Toast)
    }
}
@Composable private fun StatCard(label:String,value:String,modifier:Modifier=Modifier) { Card(modifier,colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(16.dp)) { Column(Modifier.padding(12.dp)) { Text(value,fontSize=23.sp,fontWeight=FontWeight.Bold,color=Cocoa); Text(label,fontSize=11.sp,color=Toast) } } }

@Composable private fun CustomersScreen(rows:List<Customer>,onEdit:(Customer)->Unit,onAdd:()->Unit) { Column(Modifier.fillMaxSize()) { Header("Customers","Customer name and mobile number",onAdd); if(rows.isEmpty()) EmptyMessage("No customers yet","Add her first customer to get started") else LazyColumn { items(rows){ c-> Card(Modifier.fillMaxWidth().padding(vertical=4.dp).clickable{onEdit(c)},colors=CardDefaults.cardColors(containerColor=Color.White)) { Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(c.name,fontWeight=FontWeight.SemiBold,color=Cocoa); Text(c.phone,color=Toast,fontSize=13.sp) }; Icon(Icons.Default.Edit,null,tint=Toast) } } } } } }
@Composable private fun ProductsScreen(rows:List<Product>,onEdit:(Product)->Unit,onAdd:()->Unit) { Column(Modifier.fillMaxSize()) { Header("Product List","Permanent catalogue · tap to edit",onAdd); if(rows.isEmpty()) EmptyMessage("No products yet","Add sourdough, cinnamon rolls and other favourites") else LazyColumn { items(rows){ p-> Card(Modifier.fillMaxWidth().padding(vertical=4.dp).clickable{onEdit(p)},colors=CardDefaults.cardColors(containerColor=Color.White)) { Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) { Text(p.name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,color=Cocoa); Text(if(p.active) "Active" else "Inactive",color=if(p.active) Green else Toast,fontSize=12.sp); Icon(Icons.Default.Edit,null,tint=Toast,modifier=Modifier.padding(start=10.dp)) } } } } } }
@Composable private fun OrdersScreen(week:Week?,rows:List<OrderRow>,onAdd:()->Unit,onEdit:(OrderRow)->Unit,onPaid:(Long,Boolean)->Unit,onDelete:(Long)->Unit) { Column(Modifier.fillMaxSize()) { Header("Weekly Orders",week?.let{"${it.start} – ${it.end}"}?:"Create a week before adding orders",onAdd,week==null); if(week==null) EmptyMessage("No active week","Start a new week and choose the products she plans to offer") else if(rows.isEmpty()) EmptyMessage("No orders yet","Add the first customer order") else LazyColumn { items(rows){ o-> Card(Modifier.fillMaxWidth().padding(vertical=5.dp),colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(16.dp)) { Column(Modifier.padding(14.dp)) { Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f).clickable{onEdit(o)}) { Text(o.customer,fontWeight=FontWeight.Bold,color=Cocoa); Text(o.phone,fontSize=12.sp,color=Toast) }; TextButton(onClick={onEdit(o)}) { Text("Edit") } }; Text(o.items,color=Cocoa,fontSize=13.sp); Row(verticalAlignment=Alignment.CenterVertically) { Text(if(o.paid) "Paid" else "Unpaid",color=if(o.paid) Green else Toast,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f)); TextButton(onClick={onPaid(o.id,!o.paid)}) { Text(if(o.paid) "Mark unpaid" else "Mark paid") }; TextButton(onClick={onDelete(o.id)}) { Text("Cancel",color=Color(0xFF9B3E32)) } } } } } } } } }
@Composable private fun SummaryScreen(week:Week?,rows:List<SummaryRow>,orders:List<OrderRow>) { Column(Modifier.fillMaxSize()) { Text("Baking Summary",fontSize=24.sp,fontWeight=FontWeight.Bold,color=Cocoa); Text(week?.let{"${it.start} – ${it.end}"}?:"No selected week",color=Toast); Spacer(Modifier.height(14.dp)); if(week==null||rows.isEmpty()) EmptyMessage("Nothing to bake yet","Customer orders will be totalled here") else { Card(colors=CardDefaults.cardColors(containerColor=Color.White)) { Column(Modifier.padding(16.dp)) { rows.forEach { r-> Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) { Text(r.name,Modifier.weight(1f),color=Cocoa,fontWeight=FontWeight.Medium); Text("${r.qty}",color=Cocoa,fontWeight=FontWeight.Bold,fontSize=20.sp) }; HorizontalDivider(color=Pale) }; Text("${rows.sumOf{it.qty}} total items · ${orders.size} customer orders",Modifier.padding(top=12.dp),color=Toast,fontSize=13.sp) } } } } }
@Composable private fun HistoryScreen(weeks:List<Week>,current:Week?,onOpen:(Week)->Unit) { Column(Modifier.fillMaxSize()) { Text("Previous Weeks",fontSize=24.sp,fontWeight=FontWeight.Bold,color=Cocoa); Text("Choose a week to review its orders",color=Toast); Spacer(Modifier.height(12.dp)); if(weeks.isEmpty()) EmptyMessage("No weeks saved","Your completed weeks will appear here") else LazyColumn { items(weeks){ w-> Card(Modifier.fillMaxWidth().padding(vertical=4.dp).clickable{onOpen(w)},colors=CardDefaults.cardColors(containerColor=Color.White)) { Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("${w.start} – ${w.end}",fontWeight=FontWeight.SemiBold,color=Cocoa); Text(if(w.closed) "Completed" else "Current week",fontSize=12.sp,color=Toast) }; Icon(Icons.Default.ChevronRight,null,tint=Toast) } } } } } }
@Composable private fun SettingsScreen(message:String,onBackup:()->Unit,onRestore:()->Unit) { Column(Modifier.fillMaxSize()) { Text("Settings",fontSize=24.sp,fontWeight=FontWeight.Bold,color=Cocoa); Spacer(Modifier.height(12.dp)); Card(colors=CardDefaults.cardColors(containerColor=Color.White)) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) { Text("Offline storage",fontWeight=FontWeight.Bold,color=Cocoa); Text("Customers, products and orders are stored on this Android device. The app works without internet or an account.",color=Toast); HorizontalDivider(color=Pale); Text("Backup and restore",fontWeight=FontWeight.Bold,color=Cocoa); Text("Save a complete database backup to a location you choose, such as Downloads or Google Drive. Restore a previous My Bakery backup when needed.",color=Toast); Button(onClick=onBackup,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Backup,null); Spacer(Modifier.width(8.dp)); Text("Back up data") }; OutlinedButton(onClick=onRestore,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Restore,null); Spacer(Modifier.width(8.dp)); Text("Restore backup") }; Text("Important: restoring replaces all current app data with the selected backup. Back up your current data first if you want to keep it.",color=Toast,fontSize=12.sp); if(message.isNotBlank()) Text(message,color=Cocoa,fontWeight=FontWeight.SemiBold) } } } }
@Composable private fun Header(title:String,subtitle:String,onAdd:()->Unit,disabled:Boolean=false) { Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title,fontSize=23.sp,fontWeight=FontWeight.Bold,color=Cocoa); Text(subtitle,fontSize=12.sp,color=Toast) }; FilledTonalButton(onClick=onAdd,enabled=!disabled) { Icon(Icons.Default.Add,null); Text("Add") } } }
@Composable private fun EmptyMessage(title:String,subtitle:String) { Column(Modifier.fillMaxWidth().padding(top=60.dp),horizontalAlignment=Alignment.CenterHorizontally) { Text("🍞",fontSize=42.sp); Spacer(Modifier.height(8.dp)); Text(title,fontWeight=FontWeight.Bold,color=Cocoa); Text(subtitle,color=Toast,fontSize=13.sp) } }

@Composable private fun ModalNavigationDrawerContent(onDismiss:()->Unit,onSelect:(Page)->Unit) { AlertDialog(onDismissRequest=onDismiss,title={Text("My Bakery",color=Cocoa)},text={Column { Page.values().forEach { p-> TextButton(onClick={onSelect(p)},modifier=Modifier.fillMaxWidth()) { Text(p.label,Modifier.fillMaxWidth(),color=Cocoa) } } }},confirmButton={TextButton(onClick=onDismiss){Text("Close")}},containerColor=Cream) }

@Composable private fun CustomerDialog(existing:Customer?,onSave:(String,String)->Unit,onDismiss:()->Unit) { var name by remember { mutableStateOf(existing?.name?:"") }; var phone by remember { mutableStateOf(existing?.phone?:"") }; AlertDialog(onDismissRequest=onDismiss,title={Text(if(existing==null) "Add Customer" else "Edit Customer")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedTextField(name,{name=it},label={Text("Customer name")},singleLine=true); OutlinedTextField(phone,{phone=it},label={Text("Mobile number")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone)) }},confirmButton={TextButton(onClick={onSave(name,phone)},enabled=name.isNotBlank()&&phone.isNotBlank()){Text("Save")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}}) }
@Composable private fun ProductDialog(existing:Product?,onSave:(String,Boolean)->Unit,onDismiss:()->Unit) { var name by remember { mutableStateOf(existing?.name?:"") }; var active by remember { mutableStateOf(existing?.active?:true) }; AlertDialog(onDismissRequest=onDismiss,title={Text(if(existing==null) "Add Product" else "Edit Product")},text={Column { OutlinedTextField(name,{name=it},label={Text("Product name")},singleLine=true); if(existing!=null) Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(active,{active=it}); Text("Available in catalogue") } }},confirmButton={TextButton(onClick={onSave(name,active)},enabled=name.isNotBlank()){Text("Save")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}}) }
@Composable
private fun WeekDialog(
    products: List<Product>,
    onSave: (String, String, List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    var start by remember {
        mutableStateOf(
            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        )
    }
    var end by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<Long>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start New Week") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it },
                    label = { Text("Start date") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it },
                    label = { Text("End date") },
                    singleLine = true
                )

                Text(
                    "Select the products offered this week",
                    fontWeight = FontWeight.SemiBold
                )

                if (products.isEmpty()) {
                    Text("Add products in Product List first", color = Toast)
                } else {
                    products.forEach { product ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = chosen.contains(product.id),
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        chosen.add(product.id)
                                    } else {
                                        chosen.remove(product.id)
                                    }
                                }
                            )
                            Text(product.name)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(start, end, chosen.toList()) },
                enabled = start.isNotBlank() &&
                    end.isNotBlank() &&
                    chosen.isNotEmpty()
            ) {
                Text("Create Week")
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
@Composable private fun OrderDialog(customers:List<Customer>,products:List<Product>,existing:OrderRow?,initial:Map<Long,Pair<String,Int>>,onSave:(Long,Boolean,Map<Long,Pair<String,Int>>)->Unit,onDismiss:()->Unit) {
    var customerId by remember { mutableLongStateOf(existing?.customerId?:customers.firstOrNull()?.id?:-1L) }
    var paid by remember { mutableStateOf(existing?.paid?:false) }
    val quantities= remember { mutableStateMapOf<Long,String>().apply { initial.forEach{(id,v)->put(id,v.second.toString())} } }
    var customerExpanded by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(existing==null) "New Order" else "Edit Order")},text={Column(Modifier.heightIn(max=480.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        if(customers.isEmpty()) Text("Add a customer first",color=Toast) else { ExposedDropdownMenuBox(expanded=customerExpanded,onExpandedChange={customerExpanded=it}) { OutlinedTextField(value=customers.firstOrNull{it.id==customerId}?.name?:"Select customer",onValueChange={},readOnly=true,label={Text("Customer")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(customerExpanded)},modifier=Modifier.menuAnchor().fillMaxWidth()); ExposedDropdownMenu(expanded=customerExpanded,onDismissRequest={customerExpanded=false}) { customers.forEach { c-> DropdownMenuItem(text={Text("${c.name} · ${c.phone}")},onClick={customerId=c.id;customerExpanded=false}) } } } }
        Text("Products for this week",fontWeight=FontWeight.SemiBold,color=Cocoa)
        if(products.isEmpty()) Text("No products selected for this week",color=Toast) else products.forEach { p-> Row(verticalAlignment=Alignment.CenterVertically) { Text(p.name,Modifier.weight(1f),color=Cocoa,fontSize=13.sp); OutlinedTextField(value=quantities[p.id]?:"",onValueChange={v->quantities[p.id]=v.filter{it.isDigit()}.take(3)},label={Text("Qty")},singleLine=true,modifier=Modifier.width(86.dp),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number)) } }
        Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(paid,{paid=it}); Text("Payment received") }
    }},confirmButton={TextButton(onClick={val items=products.mapNotNull{p->val q=quantities[p.id]?.toIntOrNull()?:0;if(q>0) p.id to (p.name to q) else null}.toMap(); if(customerId>0&&items.isNotEmpty()) onSave(customerId,paid,items)},enabled=customerId>0&&quantities.values.any{(it.toIntOrNull()?:0)>0}){Text("Save Order")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
