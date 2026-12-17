package com.hego.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.util.concurrent.TimeUnit

private val Gold = Color(0xFFD9A441)
private val GoldLight = Color(0xFFFFE4A3)
private val Night = Color(0xFF160F0A)
private val Panel = Color(0xFF2A1B10)
private const val AGORA_APP_ID = "YOUR_AGORA_APP_ID"

data class VoiceRoom(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val emoji: String = "🎙",
    val hostUid: String = "",
    val hostName: String = "مستخدم",
    val participantsCount: Int = 1
)

data class RoomParticipant(
    val uid: String = "",
    val name: String = "",
    val isMuted: Boolean = true
)

data class RoomChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val createdAtMillis: Long = 0L
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HegoApp() }
    }
}

@Composable
fun HegoApp() {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var level by remember { mutableIntStateOf(1) }
    var coinBalance by remember { mutableLongStateOf(0L) }
    var isAdmin by remember { mutableStateOf(false) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { currentUser = it.currentUser }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(currentUser?.uid) {
        val user = currentUser ?: run {
            level = 1; coinBalance = 0L; isAdmin = false
            return@LaunchedEffect
        }
        db.collection("users").document(user.uid).addSnapshotListener { doc, _ ->
            if (doc != null && doc.exists()) {
                level = (doc.getLong("level") ?: 1L).toInt()
                coinBalance = doc.getLong("coinBalance") ?: 0L
                isAdmin = doc.getString("role") == "admin"
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Night, surface = Panel)) {
        val user = currentUser
        if (user == null) {
            AuthScreen(auth, db)
        } else {
            MainContainer(
                uid = user.uid,
                email = user.email.orEmpty(),
                phone = user.phoneNumber.orEmpty(),
                level = level,
                coins = coinBalance.toString(),
                isAdmin = isAdmin,
                db = db,
                onSignOut = { auth.signOut() }
            )
        }
    }
}

@Composable
fun AuthScreen(auth: FirebaseAuth, db: FirebaseFirestore) {
    var method by remember { mutableStateOf("email") }
    var isRegister by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val activity = LocalContext.current as ComponentActivity

    fun showError(error: Exception?) {
        busy = false
        message = error?.localizedMessage ?: "حدث خطأ، حاول مرة أخرى."
    }

    fun ensureUserProfile(user: FirebaseUser) {
        val ref = db.collection("users").document(user.uid)
        ref.get().addOnSuccessListener { snapshot ->
            if (!snapshot.exists()) {
                ref.set(
                    hashMapOf(
                        "uid" to user.uid,
                        "email" to (user.email ?: ""),
                        "phone" to (user.phoneNumber ?: ""),
                        "level" to 1,
                        "coinBalance" to 0L,
                        "role" to "user",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).addOnSuccessListener { busy = false }.addOnFailureListener { showError(it) }
            } else busy = false
        }.addOnFailureListener { showError(it) }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF624018), Night, Night))).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("♛", color = GoldLight, fontSize = 54.sp)
        Text("هيجو", color = GoldLight, fontSize = 34.sp, fontWeight = FontWeight.Black)
        Text("HEGO · عالمك الملكي", color = Color(0xFFE5C88D), fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(5.dp)) {
            AuthTab("البريد الإلكتروني", method == "email", Modifier.weight(1f)) { method = "email"; message = "" }
            AuthTab("رقم الهاتف", method == "phone", Modifier.weight(1f)) { method = "phone"; message = "" }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { isRegister = true; message = "" }) { Text("إنشاء حساب", color = if (isRegister) GoldLight else Color.LightGray) }
            TextButton(onClick = { isRegister = false; message = "" }) { Text("تسجيل الدخول", color = if (!isRegister) GoldLight else Color.LightGray) }
        }
        if (method == "email") {
            OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("البريد الإلكتروني") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("كلمة المرور") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Button(
                enabled = !busy && email.isNotBlank() && password.length >= 6,
                onClick = {
                    busy = true; message = ""
                    val task = if (isRegister) auth.createUserWithEmailAndPassword(email.trim(), password) else auth.signInWithEmailAndPassword(email.trim(), password)
                    task.addOnSuccessListener { it.user?.let { u -> ensureUserProfile(u) } ?: run { busy = false } }.addOnFailureListener { showError(it) }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Night)
            ) { Text(if (isRegister) "إنشاء الحساب بالبريد" else "دخول بالبريد", fontWeight = FontWeight.Bold) }
        } else {
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف +963...") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            if (verificationId == null) {
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = !busy && phone.startsWith("+") && phone.length >= 8,
                    onClick = {
                        busy = true; message = ""
                        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                            override fun onVerificationCompleted(c: PhoneAuthCredential) {
                                auth.signInWithCredential(c).addOnSuccessListener { it.user?.let { u -> ensureUserProfile(u) } ?: run { busy = false } }.addOnFailureListener { showError(it) }
                            }
                            override fun onVerificationFailed(e: FirebaseException) { showError(e) }
                            override fun onCodeSent(id: String, t: PhoneAuthProvider.ForceResendingToken) { verificationId = id; busy = false; message = "تم إرسال الرمز." }
                        }
                        PhoneAuthProvider.verifyPhoneNumber(PhoneAuthOptions.newBuilder(auth).setPhoneNumber(phone.trim()).setTimeout(60L, TimeUnit.SECONDS).setActivity(activity).setCallbacks(callbacks).build())
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Night)
                ) { Text("إرسال رمز SMS", fontWeight = FontWeight.Bold) }
            } else {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = smsCode, onValueChange = { smsCode = it }, label = { Text("رمز التحقق") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Button(
                    enabled = !busy && smsCode.length >= 6,
                    onClick = {
                        busy = true
                        auth.signInWithCredential(PhoneAuthProvider.getCredential(verificationId!!, smsCode.trim()))
                            .addOnSuccessListener { it.user?.let { u -> ensureUserProfile(u) } ?: run { busy = false } }
                            .addOnFailureListener { showError(it) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Night)
                ) { Text("تأكيد الرمز والدخول", fontWeight = FontWeight.Bold) }
            }
        }
        if (busy) { Spacer(Modifier.height(10.dp)); CircularProgressIndicator(color = GoldLight) }
        if (message.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(message, color = GoldLight, textAlign = TextAlign.Center, fontSize = 12.sp) }
    }
}

@Composable
fun MainContainer(uid: String, email: String, phone: String, level: Int, coins: String, isAdmin: Boolean, db: FirebaseFirestore, onSignOut: () -> Unit) {
    var selectedTab by remember { mutableStateOf("الرئيسية") }
    var activeRoom by remember { mutableStateOf<VoiceRoom?>(null) }
    var showCreateRoom by remember { mutableStateOf(false) }

    val defaultRooms = remember {
        listOf(
            VoiceRoom("royal", "مجلس هيجو الملكي", "غرفة اجتماعية · متاحة للانضمام", "👑", "system", "الإدارة", 12),
            VoiceRoom("friends", "ملتقى الأصدقاء", "تعارف ودردشة صوتية", "✨", "system", "المشرفون", 7),
            VoiceRoom("family", "عائلة هيجو", "اجتمع مع أفراد العائلة", "🏰", "system", "العائلة", 5)
        )
    }

    var liveRooms by remember { mutableStateOf<List<VoiceRoom>>(emptyList()) }
    LaunchedEffect(Unit) {
        db.collection("rooms").orderBy("createdAt", Query.Direction.DESCENDING).addSnapshotListener { snap, _ ->
            if (snap != null) {
                liveRooms = snap.documents.mapNotNull { d ->
                    val title = d.getString("title") ?: return@mapNotNull null
                    VoiceRoom(d.id, title, d.getString("subtitle") ?: "غرفة صوتية نشطة", d.getString("emoji") ?: "🎙", d.getString("hostUid") ?: "", d.getString("hostName") ?: "مستخدم", (d.getLong("participantsCount") ?: 1L).toInt())
                }
            }
        }
    }

    val allRooms = liveRooms + defaultRooms
    if (activeRoom != null) {
        VoiceRoomScreen(activeRoom!!, uid, email.ifBlank { phone.ifBlank { "عضو هيجو" } }, db) { activeRoom = null }
        return
    }

    Scaffold(
        containerColor = Night,
        floatingActionButton = {
            if (selectedTab == "الغرف") {
                FloatingActionButton(onClick = { showCreateRoom = true }, containerColor = Gold, contentColor = Night) {
                    Icon(Icons.Default.Add, contentDescription = "إنشاء غرفة")
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF21150D), contentColor = GoldLight) {
                val tabs = listOf("الرئيسية", "الغرف", "العائلة", "المحفظة", "حسابي")
                val icons = listOf(Icons.Default.Home, Icons.Default.Headset, Icons.Default.Groups, Icons.Default.AccountBalanceWallet, Icons.Default.Person)
                tabs.forEachIndexed { idx, tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(icons[idx], contentDescription = tab) },
                        label = { Text(tab, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = GoldLight, selectedTextColor = GoldLight, indicatorColor = Color(0xFF59401D), unselectedIconColor = Color.LightGray, unselectedTextColor = Color.LightGray)
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            "الرئيسية" -> LazyColumn(Modifier.padding(padding).fillMaxSize().background(Night), contentPadding = PaddingValues(bottom = 24.dp)) {
                item { Header(onSignOut) }
                item { ProfileSummary(level, coins, if (isAdmin) "الإدارة" else "مستخدم", email.ifBlank { phone }) }
                item { SectionTitle("اكتشف عالم هيجو") }
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FeatureCard("🎙", "الغرف الصوتية", "تواصل مع الأصدقاء", Modifier.weight(1f)) { selectedTab = "الغرف" }
                        FeatureCard("👑", "العائلات", "كوّن عائلتك", Modifier.weight(1f)) { selectedTab = "العائلة" }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FeatureCard("🪙", "المحفظة", "رصيدك ومستواك", Modifier.weight(1f)) { selectedTab = "المحفظة" }
                        FeatureCard("👤", "حسابي", "بيانات الحساب", Modifier.weight(1f)) { selectedTab = "حسابي" }
                    }
                }
                item { SectionTitle("الغرف المميزة") }
                items(allRooms.take(4), key = { it.id }) { room -> RoomRow(room) { activeRoom = room } }
            }
            "الغرف" -> LazyColumn(Modifier.padding(padding).fillMaxSize().background(Night), contentPadding = PaddingValues(top = 12.dp, bottom = 84.dp)) {
                item { SectionTitle("جميع الغرف الصوتية (${allRooms.size})") }
                items(allRooms, key = { it.id }) { room -> RoomRow(room) { activeRoom = room } }
            }
            "العائلة" -> CenterInfo(Modifier.padding(padding), "👑", "العائلات في هيجو", "إدارة العائلات والتحديات قيد التطوير.")
            "المحفظة" -> Column(Modifier.padding(padding).fillMaxSize().background(Night).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("المحفظة والمستوى", color = GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("الرصيد الحالي", color = Color.LightGray, fontSize = 13.sp)
                        Text("$coins عملة", color = GoldLight, fontSize = 28.sp, fontWeight = FontWeight.Black)
                        Text("المستوى: Lv.$level", color = Color(0xFFE5C88D), fontSize = 14.sp)
                    }
                }
            }
            "حسابي" -> Column(Modifier.padding(padding).fillMaxSize().background(Night).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("حسابي", color = GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                ProfileSummary(level, coins, if (isAdmin) "الإدارة" else "مستخدم", email.ifBlank { phone })
                Text("المعرّف: $uid", color = Color.Gray, fontSize = 11.sp)
                Button(onClick = onSignOut, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5A1E1E), contentColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                    Text("تسجيل الخروج", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showCreateRoom) {
        CreateRoomDialog(uid, email.ifBlank { phone.ifBlank { "مستخدم" } }, db, { showCreateRoom = false }) { created ->
            showCreateRoom = false
            activeRoom = created
        }
    }
}

@Composable
fun CreateRoomDialog(uid: String, hostName: String, db: FirebaseFirestore, onDismiss: () -> Unit, onCreated: (VoiceRoom) -> Unit) {
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("إنشاء غرفة صوتية", color = GoldLight) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("اسم الغرفة") }, singleLine = true)
                OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("وصف مختصر") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && title.isNotBlank(),
                onClick = {
                    saving = true
                    val doc = db.collection("rooms").document()
                    val sub = subtitle.ifBlank { "غرفة صوتية جديدة" }
                    val data = hashMapOf("title" to title.trim(), "subtitle" to sub.trim(), "emoji" to "🎙", "hostUid" to uid, "hostName" to hostName, "participantsCount" to 1, "createdAt" to FieldValue.serverTimestamp())
                    doc.set(data).addOnSuccessListener { saving = false; onCreated(VoiceRoom(doc.id, title.trim(), sub.trim(), "🎙", uid, hostName, 1)) }.addOnFailureListener { saving = false }
                }
            ) { Text("إنشاء", color = Gold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = Color.LightGray) } }
    )
}

@Composable
fun VoiceRoomScreen(room: VoiceRoom, uid: String, userLabel: String, db: FirebaseFirestore, onLeave: () -> Unit) {
    val context = LocalContext.current
    var isMuted by remember { mutableStateOf(true) }
    var hasMic by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted
        if (granted) isMuted = false
    }
    val voiceEngine: VoiceEngine = remember(room.id) { AgoraVoiceEngine(context, AGORA_APP_ID) }
    var participants by remember { mutableStateOf<List<RoomParticipant>>(emptyList()) }
    var messages by remember { mutableStateOf<List<RoomChatMessage>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    fun syncMute(muted: Boolean) {
        db.collection("rooms").document(room.id).collection("participants").document(uid)
            .set(mapOf("uid" to uid, "name" to userLabel, "isMuted" to muted, "updatedAt" to FieldValue.serverTimestamp()))
    }

    fun toggleMic() {
        if (!hasMic) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        else {
            val next = !isMuted
            isMuted = next
            voiceEngine.setMuted(next)
            syncMute(next)
        }
    }

    fun sendMsg() {
        val clean = draft.trim()
        if (clean.isEmpty() || sending) return
        sending = true
        db.collection("rooms").document(room.id).collection("messages")
            .add(hashMapOf("senderUid" to uid, "senderName" to userLabel, "text" to clean, "createdAtMillis" to System.currentTimeMillis(), "createdAt" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { draft = ""; sending = false }
            .addOnFailureListener { sending = false }
    }

    DisposableEffect(room.id, uid) {
        voiceEngine.joinRoom(room.id, uid, true)
        syncMute(true)
        val partDoc = db.collection("rooms").document(room.id).collection("participants").document(uid)
        val pReg = db.collection("rooms").document(room.id).collection("participants").addSnapshotListener { snap, _ ->
            if (snap != null) {
                val list = snap.documents.mapNotNull { d -> RoomParticipant(d.getString("uid") ?: d.id, d.getString("name") ?: "عضو", d.getBoolean("isMuted") ?: true) }
                participants = list
                if (room.hostUid != "system") db.collection("rooms").document(room.id).update("participantsCount", list.size.coerceAtLeast(1))
            }
        }
        val mReg = db.collection("rooms").document(room.id).collection("messages").orderBy("createdAtMillis", Query.Direction.ASCENDING).addSnapshotListener { snap, _ ->
            if (snap != null) {
                messages = snap.documents.mapNotNull { d ->
                    val t = d.getString("text") ?: return@mapNotNull null
                    RoomChatMessage(d.id, d.getString("senderUid") ?: "", d.getString("senderName") ?: "عضو", t, d.getLong("createdAtMillis") ?: 0L)
                }
            }
        }
        onDispose { pReg.remove(); mReg.remove(); partDoc.delete(); voiceEngine.leaveRoom() }
    }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF4A3218), Night))).padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${room.emoji} ${room.title}", color = GoldLight, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(room.subtitle, color = Color.LightGray, fontSize = 11.sp)
                }
                TextButton(onClick = onLeave) { Text("مغادرة", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Text("المتواجدون (${participants.size.coerceAtLeast(1)})", color = GoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            val members = if (participants.isEmpty()) listOf(RoomParticipant(uid, userLabel, isMuted)) else participants
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 110.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                items(members, key = { it.uid }) { m ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (m.isMuted) "🔇" else "🎙", fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(if (m.uid == uid) "${m.name} (أنت)" else m.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(if (m.isMuted) "مكتوم" else "متصل بالمايك", color = if (m.isMuted) Color.LightGray else GoldLight, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("الدردشة النصية (${messages.size})", color = GoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f).background(Panel.copy(alpha = 0.65f), RoundedCornerShape(14.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (messages.isEmpty()) {
                    item { Text("لا توجد رسائل بعد. ابدأ الدردشة!", color = Color.LightGray, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(14.dp)) }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        val mine = msg.senderUid == uid
                        Column(Modifier.fillMaxWidth().background(if (mine) Color(0xFF59401D) else Color(0xFF1E130B), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 7.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                            Text(if (mine) "أنت" else msg.senderName, color = GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(msg.text, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = draft, onValueChange = { draft = it }, placeholder = { Text("اكتب رسالة...", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            Button(enabled = !sending && draft.isNotBlank(), onClick = { sendMsg() }, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Night), contentPadding = PaddingValues(14.dp)) {
                Icon(Icons.Default.Send, contentDescription = "إرسال")
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { toggleMic() },
            colors = ButtonDefaults.buttonColors(containerColor = if (isMuted) Gold else Color(0xFF2E7D32), contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(when { !hasMic -> "السماح بالميكروفون للتحدث"; isMuted -> "فتح الميكروفون"; else -> "كتم الميكروفون" }, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable fun AuthTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(label, color = if (selected) Night else Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, modifier = modifier.background(if (selected) Brush.horizontalGradient(listOf(GoldLight, Gold)) else Brush.horizontalGradient(listOf(Panel, Panel)), RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 12.dp))
}

@Composable fun Header(onSignOut: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(176.dp).background(Brush.verticalGradient(listOf(Color(0xFF624018), Night))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("♛", color = GoldLight, fontSize = 48.sp)
            Text("هيجو", color = GoldLight, fontSize = 32.sp, fontWeight = FontWeight.Black)
            Text("HEGO · عالمك الملكي", color = Color(0xFFE5C88D), fontSize = 13.sp)
        }
        Text("خروج", color = GoldLight, fontSize = 12.sp, modifier = Modifier.align(Alignment.TopEnd).padding(18.dp).clickable { onSignOut() })
    }
}

@Composable fun ProfileSummary(level: Int, coins: String, accountType: String, identifier: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-12).dp)) {
        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(62.dp).background(Brush.linearGradient(listOf(GoldLight, Gold, Color(0xFF75430E))), CircleShape), contentAlignment = Alignment.Center) { Text("👑", fontSize = 30.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("حساب $accountType", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("المستوى · Lv.$level", color = GoldLight, fontSize = 12.sp)
                Text(identifier, color = Color.LightGray, fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("العملات", color = Color.LightGray, fontSize = 11.sp)
                Text(coins, color = GoldLight, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable fun SectionTitle(title: String) {
    Text(title, color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 12.dp))
}

@Composable fun FeatureCard(emoji: String, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.height(112.dp).background(Brush.linearGradient(listOf(Color(0xFF4A3218), Panel)), RoundedCornerShape(16.dp)).clickable { onClick() }.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(emoji, fontSize = 25.sp)
        Column {
            Text(title, color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = Color.LightGray, fontSize = 10.sp)
        }
    }
}

@Composable fun RoomRow(room: VoiceRoom, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).background(Panel, RoundedCornerShape(14.dp)).clickable { onClick() }.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(Color(0xFF59401D), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Text(room.emoji, fontSize = 23.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(room.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("${room.subtitle} · ${room.participantsCount} متصل", color = Color.LightGray, fontSize = 11.sp)
        }
        Text("دخول  ‹", color = GoldLight, fontSize = 12.sp)
    }
}

@Composable fun CenterInfo(modifier: Modifier, emoji: String, title: String, subtitle: String) {
    Column(modifier.fillMaxSize().background(Night).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(emoji, fontSize = 42.sp)
        Spacer(Modifier.height(10.dp))
        Text(title, color = GoldLight, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = Color.LightGray, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}
