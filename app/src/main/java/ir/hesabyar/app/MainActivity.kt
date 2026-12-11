package ir.hesabyar.app

import android.os.Bundle
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

private val Navy = Color(0xFF102B58)
private val Royal = Color(0xFF194987)
private val Gold = Color(0xFFD6AD52)
private val Teal = Color(0xFF21B8AD)
private val Green = Color(0xFF15966C)
private val Red = Color(0xFFD95362)
private val Bg = Color(0xFFF3F6FB)
private val nf = NumberFormat.getNumberInstance(Locale("fa", "IR"))

data class Tx(val id: Long, val title: String, val amount: Long, val type: String, val category: String, val date: String)
data class Account(val id: Long, val name: String, val opening: Long)
data class Budget(val category: String, val amount: Long)

class Store(context: Context) {
    private val db = context.getSharedPreferences("hesabyar_local_v1", Context.MODE_PRIVATE)
    fun read(): JSONObject = try { JSONObject(db.getString("data", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
    fun write(data: JSONObject) { db.edit().putString("data", data.toString()).apply() }
    fun export(): String = read().toString(2)
    fun import(raw: String) { write(JSONObject(raw)) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16,43,88)
        window.navigationBarColor = android.graphics.Color.rgb(16,43,88)
        setContent { HesabyarApp() }
    }
}

@Composable
fun HesabyarApp() {
    val context = LocalContext.current
    val store = remember { Store(context) }
    var data by remember { mutableStateOf(store.read()) }
    var tab by remember { mutableStateOf("خانه") }
    var showAdd by remember { mutableStateOf(false) }
    var addType by remember { mutableStateOf("expense") }
    var showAccount by remember { mutableStateOf(false) }
    var showBudget by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("سایر هزینه") }
    var accountName by remember { mutableStateOf("") }
    var budgetAmount by remember { mutableStateOf("") }

    fun txs(): List<Tx> {
        val a = data.optJSONArray("transactions") ?: JSONArray()
        return (0 until a.length()).mapNotNull { i -> try {
            val o=a.getJSONObject(i); Tx(o.optLong("id"),o.optString("title"),o.optLong("amount"),o.optString("type"),o.optString("category"),o.optString("date"))
        } catch (_:Exception) { null } }.sortedByDescending { it.id }
    }
    fun accounts(): List<Account> {
        val a=data.optJSONArray("accounts") ?: JSONArray()
        return (0 until a.length()).mapNotNull { i -> try { val o=a.getJSONObject(i); Account(o.optLong("id"),o.optString("name"),o.optLong("opening")) } catch (_:Exception){null} }
    }
    fun persist(o: JSONObject) { store.write(o); data=JSONObject(o.toString()) }
    fun total(): Long {
        val opening=accounts().sumOf { it.opening }
        return opening + txs().sumOf { if(it.type=="income") it.amount else -it.amount }
    }
    fun income()=txs().filter{it.type=="income"}.sumOf{it.amount}
    fun expense()=txs().filter{it.type=="expense"}.sumOf{it.amount}

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) try { context.contentResolver.openOutputStream(uri)?.use { it.write(store.export().toByteArray(Charsets.UTF_8)) } } catch (_:Exception) {}
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) try { val raw=context.contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()} ?: ""; store.import(raw); data=store.read() } catch (_:Exception) {}
    }

    MaterialTheme(colorScheme=lightColorScheme(primary=Royal, secondary=Gold, background=Bg, surface=Color.White)) {
        CompositionLocalProvider(LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Scaffold(containerColor=Bg, bottomBar={
                NavigationBar(containerColor=Color.White) {
                    listOf("خانه" to "⌂","تراکنش" to "⇄","حساب‌ها" to "▣","بودجه" to "▤","گزارش" to "▥").forEach { (name,icon) ->
                        NavigationBarItem(selected=tab==name,onClick={tab=name},icon={Text(icon,fontSize=19.sp)},label={Text(name,fontSize=10.sp)},colors=NavigationBarItemDefaults.colors(selectedIconColor=Royal,selectedTextColor=Royal,indicatorColor=Color(0xFFEAF0F9)))
                    }
                }
            }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    Header(total())
                    when(tab) {
                        "خانه" -> Dashboard(total(),income(),expense(),txs().take(5),accounts(),onAdd={addType=it;title="";amount="";showAdd=true},onTab={tab=it})
                        "تراکنش" -> Transactions(txs(),onAdd={addType="expense";showAdd=true})
                        "حساب‌ها" -> Accounts(accounts(),txs(),onAdd={accountName="";showAccount=true})
                        "بودجه" -> Budgets(data,txs(),onAdd={showBudget=true})
                        else -> Reports(income(),expense(),total(),txs(),onBackup={exportLauncher.launch("hesabyar-backup.json")},onRestore={importLauncher.launch(arrayOf("application/json"))})
                    }
                }
            }
        }
        if(showAdd) AlertDialog(onDismissRequest={showAdd=false},title={Text(if(addType=="income")"ثبت درآمد" else "ثبت هزینه",fontWeight=FontWeight.Bold)},text={
            Column {
                OutlinedTextField(value=title,onValueChange={title=it},label={Text("عنوان")},singleLine=true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value=amount,onValueChange={amount=it.filter{c->c.isDigit()}},label={Text("مبلغ به تومان")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                Spacer(Modifier.height(8.dp))
                var cat by remember { mutableStateOf(category) }
                val cats=if(addType=="income") listOf("حقوق","فریلنسری","فروش","هدیه","سایر درآمد") else listOf("خوراک","حمل‌ونقل","خرید","قبوض","سلامت","تفریح","مسکن","آموزش","سایر هزینه")
                ExposedDropdownMenuBox(expanded=false,onExpandedChange={}) { OutlinedTextField(value=cat,onValueChange={cat=it},label={Text("دسته‌بندی")},singleLine=true) }
                category=cat
            }
        },confirmButton={TextButton(onClick={
            val v=amount.toLongOrNull()
            if(title.isNotBlank() && v!=null && v>0) {
                val arr=data.optJSONArray("transactions") ?: JSONArray()
                arr.put(JSONObject().put("id",System.currentTimeMillis()).put("title",title).put("amount",v).put("type",addType).put("category",category).put("date",java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(java.util.Date())))
                persist(data.put("transactions",arr)); showAdd=false
            }
        }){Text("ثبت",color=Royal)}},dismissButton={TextButton(onClick={showAdd=false}){Text("انصراف")}})
        if(showAccount) AlertDialog(onDismissRequest={showAccount=false},title={Text("افزودن حساب")},text={Column { OutlinedTextField(value=accountName,onValueChange={accountName=it},label={Text("نام حساب")}) }},confirmButton={TextButton(onClick={if(accountName.isNotBlank()){val a=data.optJSONArray("accounts")?:JSONArray();a.put(JSONObject().put("id",System.currentTimeMillis()).put("name",accountName).put("opening",0));persist(data.put("accounts",a));showAccount=false}}){Text("ذخیره")}},dismissButton={TextButton(onClick={showAccount=false}){Text("انصراف")}})
        if(showBudget) AlertDialog(onDismissRequest={showBudget=false},title={Text("بودجه ماهانه")},text={Column { OutlinedTextField(value=category,onValueChange={category=it},label={Text("دسته هزینه")});OutlinedTextField(value=budgetAmount,onValueChange={budgetAmount=it.filter{c->c.isDigit()}},label={Text("سقف بودجه تومان")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number)) }},confirmButton={TextButton(onClick={val b=data.optJSONArray("budgets")?:JSONArray();val v=budgetAmount.toLongOrNull()?:0;if(v>0){b.put(JSONObject().put("category",category).put("amount",v));persist(data.put("budgets",b));showBudget=false}}){Text("ذخیره")}},dismissButton={TextButton(onClick={showBudget=false}){Text("انصراف")}})
    }
}

@Composable fun Header(balance:Long) {
    Column(Modifier.fillMaxWidth().background(Navy, RoundedCornerShape(bottomStart=26.dp,bottomEnd=26.dp)).padding(20.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(Gold,RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){Text("ح",color=Navy,fontSize=23.sp,fontWeight=FontWeight.ExtraBold)}; Spacer(Modifier.width(10.dp));Column{Text("حساب‌یار",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold);Text("مدیریت مالی شخصی",color=Color(0xFFCAD8EA),fontSize=11.sp)} }
        Spacer(Modifier.height(20.dp));Text("موجودی کل حساب‌ها",color=Color(0xFFCAD8EA),fontSize=12.sp);Text("${nf.format(balance)} تومان",color=Color.White,fontSize=27.sp,fontWeight=FontWeight.ExtraBold)
        Text("حسابداری آفلاین · تومان",color=Color(0xFFE8D39B),fontSize=11.sp)
    }
}
@Composable fun Dashboard(total:Long,inc:Long,exp:Long,txs:List<Tx>,accounts:List<Account>,onAdd:(String)->Unit,onTab:(String)->Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=15.dp)) {
        item { Spacer(Modifier.height(14.dp));Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){Metric("درآمد",inc,Green,Modifier.weight(1f));Metric("هزینه",exp,Red,Modifier.weight(1f));Metric("مانده",inc-exp,Gold,Modifier.weight(1f))} }
        item { SectionTitle("دسترسی سریع");Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){ActionTile("＋","ثبت درآمد",Modifier.weight(1f)){onAdd("income")};ActionTile("−","ثبت هزینه",Modifier.weight(1f)){onAdd("expense")};ActionTile("▣","حساب‌ها",Modifier.weight(1f)){onTab("حساب‌ها")}} }
        item { SectionTitle("تراکنش‌های اخیر") }
        if(txs.isEmpty()) item { Empty("هنوز تراکنشی ثبت نشده است.") } else items(txs){TxRow(it)}
        item { SectionTitle("حساب‌های من") }
        if(accounts.isEmpty()) item { Empty("حسابی ثبت نشده است.") } else items(accounts){a->CardRow(a.name,nf.format(a.opening)+" تومان موجودی اولیه")}
        item { Spacer(Modifier.height(15.dp)) }
    }
}
@Composable fun Metric(label:String,value:Long,color:Color,modifier:Modifier){Card(modifier,colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(16.dp)){Column(Modifier.padding(12.dp)){Text(label,color=Color.Gray,fontSize=11.sp);Text(nf.format(value),color=color,fontSize=15.sp,fontWeight=FontWeight.Bold);Text("تومان",color=Color.Gray,fontSize=9.sp)}}}
@Composable fun SectionTitle(t:String){Text(t,Modifier.padding(top=20.dp,bottom=10.dp),fontWeight=FontWeight.Bold,fontSize=15.sp,color=Navy)}
@Composable fun ActionTile(icon:String,label:String,modifier:Modifier,click:()->Unit){Card(modifier.clickable{click()},colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(16.dp)){Column(Modifier.fillMaxWidth().padding(vertical=13.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(icon,color=Royal,fontSize=22.sp);Text(label,fontSize=10.sp,fontWeight=FontWeight.SemiBold)}}}
@Composable fun TxRow(t:Tx){Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(38.dp).background(if(t.type=="income")Color(0xFFE8F7F2) else Color(0xFFFCECEF),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Text(if(t.type=="income")"↙" else "↗",color=if(t.type=="income")Green else Red,fontSize=18.sp)};Spacer(Modifier.width(10.dp));Column(Modifier.weight(1f)){Text(t.title,fontWeight=FontWeight.SemiBold,fontSize=12.sp);Text(t.category+" · "+t.date,color=Color.Gray,fontSize=10.sp)};Text((if(t.type=="income")"+" else "−")+nf.format(t.amount),color=if(t.type=="income")Green else Red,fontWeight=FontWeight.Bold,fontSize=12.sp)};Divider(color=Color(0xFFE9EEF5))}
@Composable fun CardRow(title:String,sub:String){Card(Modifier.fillMaxWidth().padding(bottom=8.dp),colors=CardDefaults.cardColors(containerColor=Color.White)){Row(Modifier.padding(15.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(title,fontWeight=FontWeight.SemiBold);Text(sub,color=Color.Gray,fontSize=11.sp)}}}
@Composable fun Empty(t:String){Text(t,Modifier.fillMaxWidth().padding(25.dp),color=Color.Gray,fontSize=12.sp)}
@Composable fun Transactions(txs:List<Tx>,onAdd:()->Unit){Column(Modifier.fillMaxSize().padding(16.dp)){Text("تراکنش‌ها",fontSize=21.sp,fontWeight=FontWeight.Bold,color=Navy);Button(onClick=onAdd,modifier=Modifier.padding(vertical=12.dp)){Text("＋ ثبت هزینه")};if(txs.isEmpty())Empty("تراکنشی وجود ندارد") else LazyColumn{items(txs){TxRow(it)}}}}
@Composable fun Accounts(accounts:List<Account>,txs:List<Tx>,onAdd:()->Unit){Column(Modifier.fillMaxSize().padding(16.dp)){Text("حساب‌ها",fontSize=21.sp,fontWeight=FontWeight.Bold,color=Navy);Button(onClick=onAdd,modifier=Modifier.padding(vertical=12.dp)){Text("＋ حساب جدید")};if(accounts.isEmpty())Empty("حسابی ثبت نشده") else LazyColumn{items(accounts){a->CardRow(a.name,"موجودی اولیه: "+nf.format(a.opening)+" تومان")}}}}
@Composable fun Budgets(data:JSONObject,txs:List<Tx>,onAdd:()->Unit){Column(Modifier.fillMaxSize().padding(16.dp)){Text("بودجه‌بندی",fontSize=21.sp,fontWeight=FontWeight.Bold,color=Navy);Button(onClick=onAdd,modifier=Modifier.padding(vertical=12.dp)){Text("＋ بودجه جدید")};val b=data.optJSONArray("budgets")?:JSONArray();if(b.length()==0)Empty("هنوز بودجه‌ای تعیین نشده است.") else LazyColumn{items((0 until b.length()).map{b.getJSONObject(it)}){o->CardRow(o.optString("category"),"سقف: "+nf.format(o.optLong("amount"))+" تومان")}}}}
@Composable fun Reports(inc:Long,exp:Long,total:Long,txs:List<Tx>,onBackup:()->Unit,onRestore:()->Unit){Column(Modifier.fillMaxSize().padding(16.dp)){Text("گزارش‌های مالی",fontSize=21.sp,fontWeight=FontWeight.Bold,color=Navy);Spacer(Modifier.height(12.dp));Metric("موجودی کل",total,Gold,Modifier.fillMaxWidth());Spacer(Modifier.height(9.dp));Metric("مجموع درآمد ثبت‌شده",inc,Green,Modifier.fillMaxWidth());Spacer(Modifier.height(9.dp));Metric("مجموع هزینه ثبت‌شده",exp,Red,Modifier.fillMaxWidth());Spacer(Modifier.height(18.dp));Button(onClick=onBackup,modifier=Modifier.fillMaxWidth()){Text("تهیه نسخه پشتیبان JSON")};OutlinedButton(onClick=onRestore,modifier=Modifier.fillMaxWidth()){Text("بازیابی نسخه پشتیبان")};Text("اطلاعات فقط در حافظه داخلی برنامه ذخیره می‌شود. مرتباً پشتیبان تهیه کنید.",fontSize=11.sp,color=Color.Gray,modifier=Modifier.padding(top=14.dp))}}
