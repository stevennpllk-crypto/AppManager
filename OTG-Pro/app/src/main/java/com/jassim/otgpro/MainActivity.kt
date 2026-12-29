package com.jassim.otgpro

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.nio.charset.Charset
import kotlin.concurrent.thread

private const val USB_PERMISSION_ACTION = "com.jassim.otgpro.USB_PERMISSION"

class MainActivity : ComponentActivity() {
    private val usbManager by lazy { getSystemService(Context.USB_SERVICE) as UsbManager }
    private val devicesState = mutableStateOf<List<UsbDevice>>(emptyList())
    private val statusState = mutableStateOf("لم يتم فحص اتصال USB بعد.")
    private val detailsState = mutableStateOf("صِل Redmi Go بوضع Fastboot إلى Redmi A3x عبر OTG، ثم ابدأ الفحص.")
    private val busyState = mutableStateOf(false)
    private val bootImageInfoState = mutableStateOf("لم يتم اختيار ملف بعد.")
    private val bootImageState = mutableStateOf<BootImageInfo?>(null)
    private val deviceSnapshotState = mutableStateOf<FastbootDeviceSnapshot?>(null)
    private val operationStatusState = mutableStateOf("لا توجد عملية تنفيذ حالياً.")
    private var selectedBootImageUri: Uri? = null
    private var connectedFastbootDevice: UsbDevice? = null
    private var receiverRegistered = false

    private val openBootImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) inspectBootImage(uri)
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, incomingIntent: Intent?) {
            val intent = incomingIntent ?: return
            when (intent.action) {
                USB_PERMISSION_ACTION -> {
                    val device = usbDeviceFrom(intent)
                    if (device == null) {
                        statusState.value = "تعذّر تحديد جهاز USB."
                        return
                    }
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                        performReadOnlyProbe(device)
                    } else {
                        statusState.value = "لم تمنح إذن USB."
                        detailsState.value = "اسمح للتطبيق بالوصول إلى جهاز USB حتى يتمكن من قراءة معلومات Fastboot فقط."
                    }
                }

                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    refreshUsbDevices()
                    statusState.value = "تم توصيل جهاز USB."
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    refreshUsbDevices()
                    statusState.value = "تم فصل جهاز USB."
                    detailsState.value = "أعد توصيل Redmi Go عبر OTG عند الحاجة."
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val filter = IntentFilter().apply {
            addAction(USB_PERMISSION_ACTION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(usbReceiver, filter)
        }
        receiverRegistered = true
        refreshUsbDevices()

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = Color(0xFF69A7FF),
                        secondary = Color(0xFF52D6C5),
                        background = Color(0xFF071426),
                        surface = Color(0xFF10233C)
                    )
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = Color(0xFF071426)
                    ) {
                        OtgProScreen(
                            deviceNames = devicesState.value.map { usbDeviceLabel(it) },
                            status = statusState.value,
                            details = detailsState.value,
                            isBusy = busyState.value,
                            bootImageInfo = bootImageInfoState.value,
                            deviceInfo = deviceSnapshotState.value,
                            operationStatus = operationStatusState.value,
                            onRefresh = { refreshUsbDevices() },
                            onProbe = { requestReadOnlyProbe() },
                            onSelectBootImage = { openBootImage.launch(arrayOf("application/octet-stream", "image/*", "*/*")) },
                            onRebootToSystem = { rebootTarget(false) },
                            onRebootToBootloader = { rebootTarget(true) }
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(usbReceiver)
            } catch (_: IllegalArgumentException) {
                // Receiver was already unregistered by the system.
            }
        }
        super.onDestroy()
    }

    private fun refreshUsbDevices() {
        devicesState.value = usbManager.deviceList.values.toList()
        if (devicesState.value.isEmpty()) {
            statusState.value = "لم يتم العثور على جهاز USB."
            detailsState.value = "تحقق من أن Redmi A3x يعمل كمضيف OTG، وأن Redmi Go في شاشة Fastboot، وأن الكابل يدعم نقل البيانات."
        } else {
            statusState.value = "تم العثور على ${devicesState.value.size} جهاز USB."
            detailsState.value = devicesState.value.joinToString("\n") { usbDeviceLabel(it) }
        }
    }

    private fun requestReadOnlyProbe() {
        val device = devicesState.value.firstOrNull { FastbootUsb.locate(it) != null }
        if (device == null) {
            val visibleDevices = devicesState.value
            statusState.value = if (visibleDevices.isEmpty()) {
                "لم يتم العثور على جهاز USB."
            } else {
                "تم اكتشاف USB لكن واجهة Fastboot لم تُكتشف."
            }
            detailsState.value = if (visibleDevices.isEmpty()) {
                "تحقق من أن Redmi A3x يعمل كمضيف OTG، وأن Redmi Go في شاشة Fastboot، وأن الكابل يدعم نقل البيانات."
            } else {
                visibleDevices.joinToString("\n") { usbDeviceLabel(it) } +
                    "\n\nلم يُعثر على واجهة Fastboot المطابقة. تحقق من وضع الهاتف والكابل."
            }
            return
        }

        if (usbManager.hasPermission(device)) {
            performReadOnlyProbe(device)
            return
        }

        statusState.value = "بانتظار إذن USB من Android."
        val intent = Intent(USB_PERMISSION_ACTION).setPackage(packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            device.deviceId,
            intent,
            flags
        )
        usbManager.requestPermission(device, pendingIntent)
    }

    private fun performReadOnlyProbe(device: UsbDevice) {
        if (busyState.value) return
        busyState.value = true
        statusState.value = "جارٍ قراءة متغيرات Fastboot..."
        detailsState.value = "هذه عملية قراءة فقط. لن يتم فتح محمّل الإقلاع أو كتابة أي قسم."

        thread(name = "otg-pro-read-only") {
            val result = FastbootReader.readDevice(usbManager, device)
            runOnUiThread {
                busyState.value = false
                statusState.value = result.status
                detailsState.value = result.details
                deviceSnapshotState.value = result.snapshot
                connectedFastbootDevice = device
            }
        }
    }

    private fun inspectBootImage(uri: Uri) {
        bootImageInfoState.value = "جارٍ فحص الملف محلياً وحساب SHA-256..."
        thread(name = "otg-pro-image-check") {
            val result = try {
                selectedBootImageUri = uri
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // Some document providers do not support persistable grants.
                }
                var displayName = uri.lastPathSegment ?: "ملف مختار"
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0) {
                            displayName = cursor.getString(nameIndex) ?: displayName
                        }
                    }
                }

                val digest = MessageDigest.getInstance("SHA-256")
                val magic = "ANDROID!".toByteArray(Charset.forName("US-ASCII"))
                val firstBytes = ByteArray(4096)
                var captured = 0
                var totalBytes = 0L

                val stream = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("تعذّر فتح الملف المختار.")

                stream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue

                        totalBytes += count.toLong()
                        if (totalBytes > 256L * 1024L * 1024L) {
                            throw IllegalArgumentException("حجم الملف يتجاوز حد الفحص المحلي البالغ 256 MiB.")
                        }

                        digest.update(buffer, 0, count)
                        if (captured < firstBytes.size) {
                            val copyCount = minOf(count, firstBytes.size - captured)
                            System.arraycopy(buffer, 0, firstBytes, captured, copyCount)
                            captured += copyCount
                        }
                    }
                }

                val hasAndroidMagic = captured >= magic.size &&
                    firstBytes.copyOfRange(0, magic.size).contentEquals(magic)
                val parsedHeader = if (hasAndroidMagic) {
                    BootImageAnalyzer.analyze(firstBytes, captured, totalBytes)
                } else null
                val sha256 = digest.digest().joinToString("") {
                    "%02x".format(it.toInt() and 0xff)
                }
                val sizeMiB = totalBytes.toDouble() / (1024.0 * 1024.0)

                val headerSummary = parsedHeader?.let { header ->
                    buildString {
                        appendLine("إصدار الترويسة: v${header.version}")
                        appendLine("حجم الصفحة: ${header.pageSize} bytes")
                        appendLine("Kernel: ${header.kernelSize} bytes")
                        appendLine("Ramdisk: ${header.ramdiskSize} bytes")
                        appendLine("Second stage: ${header.secondSize} bytes")
                        if (header.productName.isNotBlank()) appendLine("اسم المنتج: ${header.productName}")
                        append("تخطيط الصورة: ${if (header.layoutValid) "سليم مبدئياً" else "غير صالح أو غير مكتمل"}")
                    }
                } ?: "تعذّر تحليل بنية صورة الإقلاع."

                bootImageState.value = parsedHeader?.let { header ->
                    BootImageInfo(
                        displayName, totalBytes, sha256, hasAndroidMagic,
                        header.version, header.pageSize, header.kernelSize,
                        header.ramdiskSize, header.secondSize, header.productName,
                        header.layoutValid
                    )
                }

                buildString {
                    appendLine("اسم الملف: $displayName")
                    appendLine("الحجم: %.2f MiB".format(sizeMiB))
                    appendLine("SHA-256: $sha256")
                    appendLine(if (hasAndroidMagic) "ترويسة ANDROID!: موجودة." else "ترويسة ANDROID!: غير موجودة.")
                    appendLine(headerSummary)
                    appendLine()
                    append("فحص البنية لا يثبت أن الملف مطابق للبرنامج الثابت أو أنه معدّل بـ Magisk.")
                }
            } catch (exception: Exception) {
                "فشل فحص الملف: ${exception.message ?: exception.javaClass.simpleName}"
            }

            runOnUiThread {
                bootImageInfoState.value = result
                operationStatusState.value = if (bootImageState.value?.layoutValid == true) {
                    "اكتمل تحليل صورة الإقلاع."
                } else {
                    "ملف الإقلاع غير صالح أو لم يكتمل تحليله."
                }
            }
        }
    }

    private fun rebootTarget(intoBootloader: Boolean) {
        val device = connectedFastbootDevice
        if (device == null || !usbManager.hasPermission(device)) {
            operationStatusState.value = "لا يوجد اتصال Fastboot مصرح به. أعد فحص الجهاز أولاً."
            return
        }
        if (busyState.value) return
        busyState.value = true
        operationStatusState.value = if (intoBootloader) {
            "جارٍ إرسال أمر إعادة التشغيل إلى Fastboot..."
        } else {
            "جارٍ إرسال أمر إعادة التشغيل إلى النظام..."
        }

        thread(name = "otg-pro-reboot") {
            val result = FastbootControl.reboot(usbManager, device, intoBootloader)
            runOnUiThread {
                busyState.value = false
                operationStatusState.value = result
            }
        }
    }

    private fun usbDeviceFrom(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }

    private fun usbDeviceLabel(device: UsbDevice): String {
        val maker = device.manufacturerName?.takeIf { it.isNotBlank() }
        val product = device.productName?.takeIf { it.isNotBlank() }
        val name = listOfNotNull(maker, product).joinToString(" ")
            .ifBlank { "جهاز USB" }
        return "$name — VID ${device.vendorId.toString(16)} / PID ${device.productId.toString(16)}"
    }
}

@androidx.compose.runtime.Composable
private fun OtgProScreen(
    deviceNames: List<String>,
    status: String,
    details: String,
    isBusy: Boolean,
    bootImageInfo: String,
    deviceInfo: FastbootDeviceSnapshot?,
    operationStatus: String,
    onRefresh: () -> Unit,
    onProbe: () -> Unit,
    onSelectBootImage: () -> Unit,
    onRebootToSystem: () -> Unit,
    onRebootToBootloader: () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF071426))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Text(
                text = "OTG pro",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "أداة فحص Redmi Go من هاتف Redmi A3x",
                color = Color(0xFFB5C7DD),
                fontSize = 14.sp
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF10233C))
            ) {
                Column(
                    modifier = Modifier.padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("حالة اتصال OTG", color = Color(0xFF74B7FF), fontWeight = FontWeight.Bold)
                    Text(status, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(details, color = Color(0xFFC3D0E0), fontSize = 13.sp, lineHeight = 20.sp)

                    Spacer(Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isBusy
                    ) {
                        Text("إعادة فحص USB")
                    }
                    Button(
                        onClick = onProbe,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2869C7))
                    ) {
                        Text(if (isBusy) "جارٍ الفحص..." else "قراءة معلومات Fastboot")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF10233C))
            ) {
                Column(
                    modifier = Modifier.padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("أجهزة USB المكتشفة", color = Color(0xFF74B7FF), fontWeight = FontWeight.Bold)
                    if (deviceNames.isEmpty()) {
                        Text("لا توجد أجهزة ظاهرة حالياً.", color = Color(0xFFC3D0E0))
                    } else {
                        deviceNames.forEach { name ->
                            Text("• $name", color = Color(0xFFE1EAF5), fontSize = 13.sp)
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF10233C))
            ) {
                Column(
                    modifier = Modifier.padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("معلومات Bootloader", color = Color(0xFF74B7FF), fontWeight = FontWeight.Bold)
                    if (deviceInfo == null) {
                        Text("لم تُقرأ معلومات الجهاز بعد.", color = Color(0xFFC3D0E0), fontSize = 13.sp)
                    } else {
                        Text("المنتج: ${deviceInfo.product}", color = Color.White, fontSize = 13.sp)
                        Text(
                            "حالة القفل: ${when (deviceInfo.unlocked) { true -> "مفتوح"; false -> "مغلق"; null -> "غير معروفة" }}",
                            color = Color(0xFFE1EAF5), fontSize = 13.sp
                        )
                        Text("Secure: ${deviceInfo.secure}", color = Color(0xFFE1EAF5), fontSize = 13.sp)
                        Text(
                            "حجم قسم boot: ${deviceInfo.bootPartitionSize?.let { "%.2f MiB".format(it / (1024.0 * 1024.0)) } ?: "غير متاح"}",
                            color = Color(0xFFE1EAF5), fontSize = 13.sp
                        )
                        Text(
                            "حد تنزيل Fastboot: ${deviceInfo.maxDownloadSize?.let { "%.2f MiB".format(it / (1024.0 * 1024.0)) } ?: "غير متاح"}",
                            color = Color(0xFFE1EAF5), fontSize = 13.sp
                        )
                        Text(
                            "Boot slots: ${deviceInfo.hasBootSlot?.let { if (it) "متعدد" else "منفرد" } ?: "غير معروف"}" +
                                if (deviceInfo.currentSlot.isNotBlank()) " — الحالي: ${deviceInfo.currentSlot}" else "",
                            color = Color(0xFFE1EAF5), fontSize = 13.sp
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF132B45))
            ) {
                Column(
                    modifier = Modifier.padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text("فحص ملف boot.img", color = Color(0xFF74B7FF), fontWeight = FontWeight.Bold)
                    Text(
                        "اختر صورة إقلاع أصلية أو معدّلة لتحليل بنية Android، أحجام kernel/ramdisk، والصفحة وبصمة SHA-256 محلياً.",
                        color = Color(0xFFC3D0E0),
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    OutlinedButton(
                        onClick = onSelectBootImage,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("اختيار ملف للفحص")
                    }
                    Text(
                        bootImageInfo,
                        color = Color(0xFFE1EAF5),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF162D3D))
            ) {
                Column(
                    modifier = Modifier.padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("حالة الروت", color = Color(0xFF62D9C4), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "فحص فقط",
                            color = Color(0xFF62D9C4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val imageReady = bootImageInfo.contains("تخطيط الصورة: سليم مبدئياً")
                    val targetReady = deviceInfo?.product.equals("tiare", ignoreCase = true)
                    val unlocked = deviceInfo?.unlocked == true
                    Text(
                        when {
                            deviceInfo == null -> "افحص Fastboot أولاً لمعرفة حالة الجهاز."
                            !targetReady -> "الجهاز المكتشف ليس tiare؛ لا تستخدم ملفات Redmi Go عليه."
                            !unlocked -> "Bootloader ليس مفتوحاً بشكل مؤكد؛ لا يمكن متابعة مرحلة الروت."
                            !imageReady -> "اختر صورة boot.img سليمة لتحليل بنيتها."
                            else -> "اكتملت فحوص الهوية والقفل والبنية المبدئية. ما زال يلزم تطابق صورة الإقلاع مع إصدار النظام بدقة."
                        },
                        color = Color(0xFFD0DCE6),
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                    Text(
                        "هذه النسخة لا تفتح Bootloader ولا تكتب إلى الأقسام. فحص البنية لا يثبت أن الصورة من نفس إصدار النظام أو أنها معدّلة بـ Magisk.",
                        color = Color(0xFFFFD28A),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF10233C))
            ) {
                Column(
                    modifier = Modifier.padding(17.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text("إجراءات غير مدمّرة", color = Color(0xFF74B7FF), fontWeight = FontWeight.Bold)
                    Text(operationStatus, color = Color(0xFFC3D0E0), fontSize = 13.sp, lineHeight = 19.sp)
                    OutlinedButton(
                        onClick = onRebootToSystem,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isBusy && deviceInfo != null
                    ) { Text("إعادة تشغيل Redmi Go إلى النظام") }
                    OutlinedButton(
                        onClick = onRebootToBootloader,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isBusy && deviceInfo != null
                    ) { Text("إعادة التشغيل إلى Fastboot") }
                }
            }

            Text(
                "الجهاز المستهدف: Redmi Go (tiare) — Android 8.1",
                color = Color(0xFF90A8C4),
                fontSize = 12.sp
            )
            Text(
                "تنبيه: ظهور USB لا يعني نجاح Fastboot، وقراءة معلومات الجهاز لا تعني أن الروت أصبح مفعّلاً.",
                color = Color(0xFFFFD28A),
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}

private data class FastbootEndpoints(
    val usbInterface: UsbInterface,
    val input: UsbEndpoint,
    val output: UsbEndpoint
)

private data class FastbootDeviceSnapshot(
    val product: String,
    val unlocked: Boolean?,
    val secure: String,
    val bootPartitionSize: Long?,
    val maxDownloadSize: Long?,
    val hasBootSlot: Boolean?,
    val currentSlot: String
)

private data class BootImageInfo(
    val displayName: String,
    val sizeBytes: Long,
    val sha256: String,
    val hasAndroidMagic: Boolean,
    val headerVersion: Int,
    val pageSize: Long,
    val kernelSize: Long,
    val ramdiskSize: Long,
    val secondSize: Long,
    val productName: String,
    val layoutValid: Boolean
)

private data class BootHeaderReport(
    val version: Int,
    val pageSize: Long,
    val kernelSize: Long,
    val ramdiskSize: Long,
    val secondSize: Long,
    val productName: String,
    val layoutValid: Boolean
)

private data class FastbootReadResult(
    val status: String,
    val details: String,
    val snapshot: FastbootDeviceSnapshot? = null
)

private object FastbootUsb {
    fun locate(device: UsbDevice): FastbootEndpoints? {
        for (index in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(index)
            val isFastbootClass = usbInterface.interfaceClass == 0xFF &&
                usbInterface.interfaceSubclass == 0x42 &&
                usbInterface.interfaceProtocol == 0x03

            if (!isFastbootClass) continue

            var input: UsbEndpoint? = null
            var output: UsbEndpoint? = null

            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue

                if (endpoint.direction == UsbConstants.USB_DIR_IN) input = endpoint
                if (endpoint.direction == UsbConstants.USB_DIR_OUT) output = endpoint
            }

            if (input != null && output != null) {
                return FastbootEndpoints(usbInterface, input, output)
            }
        }
        return null
    }
}

private object FastbootControl {
    fun reboot(
        manager: UsbManager,
        device: UsbDevice,
        intoBootloader: Boolean
    ): String {
        val endpoints = FastbootUsb.locate(device)
            ?: return "واجهة Fastboot غير متاحة."

        val connection = manager.openDevice(device)
            ?: return "تعذّر فتح اتصال USB."

        try {
            if (!connection.claimInterface(endpoints.usbInterface, true)) {
                return "تعذّر حجز واجهة Fastboot."
            }

            val command = if (intoBootloader) "reboot-bootloader" else "reboot"
            val reply = FastbootReader.runCommand(connection, endpoints, command)
            return if (reply.startsWith("غير مدعوم أو مرفوض")) {
                "رفض الجهاز أمر إعادة التشغيل: $reply"
            } else if (reply.startsWith("لا توجد استجابة")) {
                "أُرسل الأمر لكن لم تصل استجابة تأكيد؛ تحقق من شاشة Redmi Go."
            } else {
                "أُرسل أمر ${if (intoBootloader) "reboot-bootloader" else "reboot"} بنجاح. رد الجهاز: $reply"
            }
        } catch (exception: Exception) {
            return "تعذر تنفيذ إعادة التشغيل: ${exception.message ?: exception.javaClass.simpleName}"
        } finally {
            try {
                connection.releaseInterface(endpoints.usbInterface)
            } catch (_: Exception) {
                // Ignore cleanup failures.
            }
            connection.close()
        }
    }
}

private object BootImageAnalyzer {
    fun analyze(prefix: ByteArray, prefixCount: Int, totalBytes: Long): BootHeaderReport? {
        if (prefixCount < 48 || totalBytes < 2048L) return null
        val buffer = ByteBuffer.wrap(prefix).order(ByteOrder.LITTLE_ENDIAN)

        val kernelSize = buffer.getInt(8).toLong() and 0xffffffffL
        val ramdiskSize = buffer.getInt(16).toLong() and 0xffffffffL
        val secondSize = buffer.getInt(24).toLong() and 0xffffffffL
        val pageSize = buffer.getInt(36).toLong() and 0xffffffffL
        val headerVersion = buffer.getInt(40)

        val productBytes = prefix.copyOfRange(48, 64)
        val productName = String(productBytes, Charset.forName("US-ASCII"))
            .substringBefore('\u0000').trim()

        val sanePage = pageSize in 512L..65536L && (pageSize and (pageSize - 1L)) == 0L
        // Redmi Go's Android 8.1 stock boot format uses legacy header v0.
        // Other header generations are reported but are not marked flash-ready.
        val saneVersion = headerVersion == 0
        val sizesPresent = kernelSize > 0L && ramdiskSize > 0L
        val computedEnd = if (sanePage) {
            pageSize + alignToPage(kernelSize, pageSize) +
                alignToPage(ramdiskSize, pageSize) +
                alignToPage(secondSize, pageSize)
        } else {
            Long.MAX_VALUE
        }
        val layoutValid = sanePage && saneVersion && sizesPresent &&
            computedEnd <= totalBytes && totalBytes <= 256L * 1024L * 1024L

        return BootHeaderReport(
            version = headerVersion,
            pageSize = pageSize,
            kernelSize = kernelSize,
            ramdiskSize = ramdiskSize,
            secondSize = secondSize,
            productName = productName,
            layoutValid = layoutValid
        )
    }

    private fun alignToPage(value: Long, pageSize: Long): Long {
        if (value == 0L) return 0L
        if (value > Long.MAX_VALUE - pageSize) return Long.MAX_VALUE
        return ((value + pageSize - 1L) / pageSize) * pageSize
    }
}

private fun parseFastbootSize(raw: String): Long? {
    val value = Regex("(?i)0x[0-9a-f]+|[0-9]+").find(raw)?.value ?: return null
    return try {
        if (value.startsWith("0x", ignoreCase = true)) {
            value.substring(2).toLong(16)
        } else {
            value.toLong()
        }
    } catch (_: NumberFormatException) {
        null
    }
}

private object FastbootReader {
    fun readDevice(manager: UsbManager, device: UsbDevice): FastbootReadResult {
        val endpoints = FastbootUsb.locate(device)
            ?: return FastbootReadResult(
                "لم يتم العثور على واجهة Fastboot.",
                "الجهاز: VID ${device.vendorId} / PID ${device.productId}"
            )

        val connection = manager.openDevice(device)
            ?: return FastbootReadResult(
                "تعذّر فتح اتصال USB.",
                "تأكد من منح إذن USB، ومن ثبات وصلة OTG."
            )

        try {
            if (!connection.claimInterface(endpoints.usbInterface, true)) {
                return FastbootReadResult(
                    "تعذّر حجز واجهة Fastboot.",
                    "قد تستخدم خدمة أخرى واجهة USB أو قد يمنع النظام الوصول إليها."
                )
            }

            val product = query(connection, endpoints, "product")
            val version = query(connection, endpoints, "version")
            val bootloaderVersion = query(connection, endpoints, "version-bootloader")
            val userspace = query(connection, endpoints, "is-userspace")
            val unlocked = query(connection, endpoints, "unlocked")
            val secure = query(connection, endpoints, "secure")
            val bootPartitionSizeRaw = query(connection, endpoints, "partition-size:boot")
            val maxDownloadSizeRaw = query(connection, endpoints, "max-download-size")
            val hasBootSlotRaw = query(connection, endpoints, "has-slot:boot")
            val currentSlot = if (hasBootSlotRaw.equals("yes", ignoreCase = true)) {
                query(connection, endpoints, "current-slot")
            } else {
                ""
            }

            val isTiare = product.equals("tiare", ignoreCase = true)
            val oemDeviceInfo = if (isTiare && parseBooleanState(unlocked) == null) {
                runCommand(connection, endpoints, "oem device-info")
            } else {
                ""
            }
            val unlockedFromOem = Regex(
                "(?i)device\\s+unlocked\\s*:\\s*(true|false)"
            ).find(oemDeviceInfo)?.groupValues?.getOrNull(1)
            val unlockedState = parseBooleanState(unlocked)
                ?: unlockedFromOem?.let { it.equals("true", ignoreCase = true) }
            val bootloaderState = when (unlockedState) {
                true -> "مفتوح حسب رد محمّل الإقلاع"
                false -> "مغلق حسب رد محمّل الإقلاع"
                null -> "غير معروف؛ لم يقدم الجهاز قيمة مؤكدة"
            }
            val bootPartitionSize = parseFastbootSize(bootPartitionSizeRaw)
            val maxDownloadSize = parseFastbootSize(maxDownloadSizeRaw)
            val hasBootSlot = when (hasBootSlotRaw.lowercase()) {
                "yes", "true", "1" -> true
                "no", "false", "0" -> false
                else -> null
            }

            val snapshot = FastbootDeviceSnapshot(
                product = product,
                unlocked = unlockedState,
                secure = secure.trim().lowercase(),
                bootPartitionSize = bootPartitionSize,
                maxDownloadSize = maxDownloadSize,
                hasBootSlot = hasBootSlot,
                currentSlot = currentSlot.trim().lowercase()
            )

            val summary = buildString {
                appendLine("هوية المنتج (product): $product")
                appendLine("إصدار بروتوكول Fastboot: $version")
                appendLine("إصدار Bootloader: $bootloaderVersion")
                appendLine("وضع Fastboot userspace: $userspace")
                appendLine("حالة Bootloader: $bootloaderState")
                if (oemDeviceInfo.isNotBlank()) {
                    appendLine("استجابة OEM device-info: $oemDeviceInfo")
                }
                appendLine("حجم قسم boot: ${bootPartitionSize?.let { "$it bytes (%.2f MiB)".format(it / (1024.0 * 1024.0)) } ?: bootPartitionSizeRaw}")
                appendLine("أقصى حجم تنزيل: ${maxDownloadSize?.let { "$it bytes" } ?: maxDownloadSizeRaw}")
                appendLine("قسم boot بنظام slots: $hasBootSlotRaw")
                if (currentSlot.isNotBlank()) appendLine("الـ slot الحالي: $currentSlot")
                appendLine("قيمة secure: $secure")
                appendLine()
                appendLine(
                    if (isTiare) {
                        "تطابق اسم المنتج مع tiare: نعم."
                    } else {
                        "لم يمكن تأكيد أن المنتج هو tiare؛ لا تفترض توافق أي ملف boot."
                    }
                )
                appendLine("نتيجة الفحص لا تثبت توافق صورة إقلاع ولا تفعّل الروت.")
                append("كل الأوامر المنفذة هنا هي getvar للقراءة فقط.")
            }

            return FastbootReadResult(
                "اكتمل فحص Fastboot للقراءة فقط.",
                summary,
                snapshot
            )
        } catch (exception: Exception) {
            return FastbootReadResult(
                "حدث خطأ أثناء قراءة Fastboot.",
                exception.message ?: exception.javaClass.simpleName
            )
        } finally {
            try {
                connection.releaseInterface(endpoints.usbInterface)
            } catch (_: Exception) {
                // Ignore release errors during cleanup.
            }
            connection.close()
        }
    }

    private fun parseBooleanState(value: String): Boolean? {
        return when (value.trim().lowercase()) {
            "yes", "true", "1" -> true
            "no", "false", "0" -> false
            else -> null
        }
    }

    fun query(
        connection: UsbDeviceConnection,
        endpoints: FastbootEndpoints,
        variable: String
    ): String = runCommand(connection, endpoints, "getvar:$variable")

    fun runCommand(
        connection: UsbDeviceConnection,
        endpoints: FastbootEndpoints,
        commandText: String
    ): String {
        val command = commandText.toByteArray(Charset.forName("US-ASCII"))
        val written = connection.bulkTransfer(
            endpoints.output,
            command,
            command.size,
            3000
        )

        if (written != command.size) return "لا توجد استجابة"

        val informational = StringBuilder()
        for (attempt in 0 until 12) {
            val buffer = ByteArray(256)
            val count = connection.bulkTransfer(
                endpoints.input,
                buffer,
                buffer.size,
                2500
            )
            if (count <= 0) break

            val packet = String(buffer, 0, count, Charset.forName("US-ASCII"))
                .trimEnd('\u0000', '\r', '\n')
            if (packet.length < 4) {
                if (packet.isNotBlank()) informational.append(packet)
                continue
            }

            val code = packet.substring(0, 4)
            val payload = packet.substring(4).trim()

            when (code) {
                "INFO", "TEXT" -> {
                    if (payload.isNotBlank()) {
                        if (informational.isNotEmpty()) informational.append(" | ")
                        informational.append(payload)
                    }
                }
                "FAIL" -> {
                    val reason = payload.ifBlank { "رفض محمّل الإقلاع الطلب" }
                    return "غير مدعوم أو مرفوض: $reason"
                }
                "OKAY" -> {
                    return when {
                        payload.isNotBlank() && informational.isNotEmpty() ->
                            "$informational | $payload"
                        payload.isNotBlank() -> payload
                        informational.isNotEmpty() -> informational.toString()
                        else -> "رد OKAY بلا قيمة"
                    }
                }
                "DATA" -> {
                    return "DATA$payload"
                }
                else -> {
                    return "رد Fastboot غير معروف: $packet"
                }
            }
        }

        return if (informational.isNotEmpty()) {
            "انتهت مهلة الرد بعد رسائل: $informational"
        } else {
            "لا توجد استجابة صالحة من محمّل الإقلاع"
        }
    }
}
