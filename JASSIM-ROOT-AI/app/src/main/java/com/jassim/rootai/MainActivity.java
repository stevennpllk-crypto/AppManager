package com.jassim.rootai;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int BG = 0xFF070B18;
    private static final int CARD = 0xFF111A31;
    private static final int CARD_ALT = 0xFF17223F;
    private static final int BLUE = 0xFF6D8CFF;
    private static final int PURPLE = 0xFF9A78FF;
    private static final int WHITE = 0xFFF2F5FF;
    private static final int MUTED = 0xFF9AA8C7;
    private static final int GREEN = 0xFF55D6A2;
    private static final int AMBER = 0xFFFFC86B;
    private static final int RED = 0xFFFF7D87;

    private TextView summaryText, bootText, rootText, reportText, analysisText;
    private Button scanButton;
    private String latestReport = "لم يتم إجراء الفحص بعد.";
    private boolean scanning = false;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        buildUi();
        runScan();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root);

        TextView brand = text("JASSIM ROOT AI", 25, WHITE, true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand, matchWrap());
        TextView tagline = text("مركز تشخيص وفهم صلاحيات النظام", 14, MUTED, false);
        tagline.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams taglineLp = matchWrap();
        taglineLp.bottomMargin = dp(18);
        root.addView(tagline, taglineLp);

        LinearLayout hero = card(CARD_ALT);
        hero.addView(text("فحص ذكي محلي للجهاز", 18, WHITE, true), matchWrap());
        TextView heroBody = text("يحلّل معلومات Android وحالة الإقلاع ووجود su. لا يتصل بالإنترنت ولا يغيّر ملفات النظام.", 13, MUTED, false);
        heroBody.setPadding(0, dp(8), 0, 0);
        hero.addView(heroBody, matchWrap());
        root.addView(hero, matchWrap());

        summaryText = text("جارٍ فحص الجهاز...", 15, WHITE, true);
        summaryText.setPadding(dp(14), dp(14), dp(14), dp(14));
        summaryText.setBackground(background(CARD, 16));
        LinearLayout.LayoutParams summaryLp = matchWrap();
        summaryLp.topMargin = dp(12);
        root.addView(summaryText, summaryLp);

        LinearLayout statuses = new LinearLayout(this);
        statuses.setOrientation(LinearLayout.HORIZONTAL);
        statuses.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams statusesLp = matchWrap();
        statusesLp.topMargin = dp(10);
        root.addView(statuses, statusesLp);

        LinearLayout bootCard = card(CARD);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(106), 1f);
        half.setMargins(0, 0, dp(5), 0);
        statuses.addView(bootCard, half);
        bootCard.addView(text("حالة Bootloader", 12, MUTED, true), matchWrap());
        bootText = text("غير معروفة", 17, AMBER, true);
        bootText.setPadding(0, dp(12), 0, 0);
        bootCard.addView(bootText, matchWrap());

        LinearLayout rootCard = card(CARD);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, dp(106), 1f);
        half2.setMargins(dp(5), 0, 0, 0);
        statuses.addView(rootCard, half2);
        rootCard.addView(text("صلاحيات Root", 12, MUTED, true), matchWrap());
        rootText = text("غير مفحوص", 17, AMBER, true);
        rootText.setPadding(0, dp(12), 0, 0);
        rootCard.addView(rootText, matchWrap());

        root.addView(sectionTitle("تحليل الجهاز"), matchWrapWithTop(16));
        analysisText = text("بانتظار نتيجة الفحص.", 14, WHITE, false);
        analysisText.setPadding(dp(14), dp(14), dp(14), dp(14));
        analysisText.setBackground(background(CARD, 16));
        root.addView(analysisText, matchWrap());

        root.addView(sectionTitle("معلومات النظام"), matchWrapWithTop(16));
        reportText = text("سيظهر تقرير الجهاز هنا بعد الفحص.", 12, MUTED, false);
        reportText.setTextIsSelectable(true);
        reportText.setPadding(dp(14), dp(14), dp(14), dp(14));
        reportText.setBackground(background(CARD, 16));
        root.addView(reportText, matchWrap());

        scanButton = button("إعادة فحص الجهاز", BLUE);
        scanButton.setOnClickListener(v -> runScan());
        root.addView(scanButton, matchWrapWithTop(16));
        Button copyButton = button("نسخ تقرير الفحص", PURPLE);
        copyButton.setOnClickListener(v -> copyReport());
        root.addView(copyButton, matchWrapWithTop(8));
        Button helpButton = button("ما الذي يمكن فعله بعد الفحص؟", CARD_ALT);
        helpButton.setOnClickListener(v -> showHelp());
        root.addView(helpButton, matchWrapWithTop(8));

        TextView foot = text("تنبيه: هذا التطبيق لا يتجاوز Bootloader ولا ينشئ Root تلقائياً. لا توجد طريقة آمنة عامة لعمل ذلك من تطبيق عادي على Android 8.1.", 12, AMBER, false);
        foot.setPadding(dp(12), dp(12), dp(12), dp(12));
        foot.setBackground(background(0xFF282111, 14));
        root.addView(foot, matchWrapWithTop(14));
        TextView privacy = text("الخصوصية: الفحص محلي بالكامل • لا إنترنت • لا جمع بيانات", 11, MUTED, false);
        privacy.setGravity(Gravity.CENTER);
        root.addView(privacy, matchWrapWithTop(14));
        setContentView(scroll);
    }

    private void runScan() {
        if (scanning) return;
        scanning = true;
        if (scanButton != null) {
            scanButton.setEnabled(false);
            scanButton.setText("جارٍ الفحص...");
        }
        summaryText.setText("جارٍ قراءة خصائص النظام وفحص وجود su...");
        new Thread(() -> {
            DeviceReport result = collectReport();
            runOnUiThread(() -> {
                latestReport = result.fullReport;
                summaryText.setText(result.summary);
                bootText.setText(result.bootLabel);
                bootText.setTextColor(result.bootColor);
                rootText.setText(result.rootLabel);
                rootText.setTextColor(result.rootColor);
                analysisText.setText(result.analysis);
                reportText.setText(result.details);
                scanning = false;
                scanButton.setEnabled(true);
                scanButton.setText("إعادة فحص الجهاز");
            });
        }).start();
    }

    private DeviceReport collectReport() {
        String flashLocked = readProp("ro.boot.flash.locked");
        String vbmetaState = readProp("ro.boot.vbmeta.device_state");
        String verifiedState = readProp("ro.boot.verifiedbootstate");
        String secure = readProp("ro.secure");
        String debuggable = readProp("ro.debuggable");
        String buildType = readProp("ro.build.type");
        String bootloader = readProp("ro.boot.bootloader");

        String bootLabel = "غير معروفة";
        int bootColor = AMBER;
        boolean unlocked = false, locked = false;
        if ("0".equals(flashLocked) || "unlocked".equalsIgnoreCase(vbmetaState)) {
            unlocked = true; bootLabel = "مفتوح"; bootColor = GREEN;
        } else if ("1".equals(flashLocked) || "locked".equalsIgnoreCase(vbmetaState)) {
            locked = true; bootLabel = "مقفل"; bootColor = RED;
        }

        RootStatus rootStatus = checkRoot();
        String rootLabel = rootStatus == RootStatus.ROOTED ? "موجود" :
                rootStatus == RootStatus.NOT_ROOTED ? "غير موجود" : "غير مؤكد";
        int rootColor = rootStatus == RootStatus.ROOTED ? GREEN :
                rootStatus == RootStatus.NOT_ROOTED ? RED : AMBER;

        String analysis, summary;
        if (rootStatus == RootStatus.ROOTED) {
            summary = "تم العثور على صلاحيات Root عاملة.";
            analysis = "يبدو أن الجهاز يملك صلاحيات Root. هذا التطبيق يكتفي بالتحقق ولا ينفّذ أوامر تغيير النظام. استخدم صلاحيات Root فقط للتعديلات التي تفهم آثارها.";
        } else if (unlocked) {
            summary = "Bootloader مفتوح، لكن لم يتم تأكيد Root.";
            analysis = "قد يكون مسار Magisk التقليدي ممكناً عند توفر صورة boot.img أصلية ومطابقة تماماً لرقم البناء. هذا التطبيق لا ينزّل صورة ولا يفلش أقساماً. لا تستخدم ملفاً من طراز أو إصدار آخر.";
        } else if (locked) {
            summary = "Bootloader مقفل ولا توجد صلاحيات Root مؤكدة.";
            analysis = "لا يستطيع تطبيق Android عادي منح نفسه Root أو تجاوز قفل Bootloader. لم يتم العثور من هذا الفحص على مسار محلي موثوق لعمل Root مباشرة من داخل الهاتف. تجنّب تطبيقات one-click-root المجهولة وملفات الاستغلال غير الموثقة.";
        } else {
            summary = "تعذّر تحديد حالة Bootloader بدقة.";
            analysis = "بعض الشركات لا تعرض خصائص حالة الإقلاع للتطبيقات العادية. النتيجة غير حاسمة؛ لا تعتبر غياب قيمة الخاصية دليلاً على أن Bootloader مفتوح أو مقفل.";
        }

        StringBuilder details = new StringBuilder();
        details.append("الشركة: ").append(Build.MANUFACTURER).append('\n');
        details.append("الطراز: ").append(Build.MODEL).append('\n');
        details.append("اسم الجهاز: ").append(Build.DEVICE).append('\n');
        details.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        details.append("البناء: ").append(Build.DISPLAY).append('\n');
        details.append("ABI: ").append(join(Build.SUPPORTED_ABIS)).append('\n');
        details.append("Kernel: ").append(readFirstLine("/proc/version")).append("\n\n");
        details.append("ro.boot.flash.locked: ").append(showEmpty(flashLocked)).append('\n');
        details.append("ro.boot.vbmeta.device_state: ").append(showEmpty(vbmetaState)).append('\n');
        details.append("ro.boot.verifiedbootstate: ").append(showEmpty(verifiedState)).append('\n');
        details.append("ro.boot.bootloader: ").append(showEmpty(bootloader)).append('\n');
        details.append("ro.secure: ").append(showEmpty(secure)).append('\n');
        details.append("ro.debuggable: ").append(showEmpty(debuggable)).append('\n');
        details.append("ro.build.type: ").append(showEmpty(buildType)).append('\n');
        details.append("فحص su: ").append(rootStatus.description).append('\n');
        details.append("\nملاحظة: خصائص getprop قد تكون غير متاحة أو معدّلة من الشركة المصنّعة.");

        String full = "JASSIM ROOT AI — DEVICE DIAGNOSTIC\n" + summary +
                "\nBootloader: " + bootLabel + "\nRoot: " + rootLabel + "\n\n" + details;
        return new DeviceReport(summary, bootLabel, bootColor, rootLabel, rootColor,
                analysis, details.toString(), full);
    }

    private RootStatus checkRoot() {
        if (android.os.Process.myUid() == 0) return RootStatus.ROOTED;
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su",
                "/su/bin/su", "/system/bin/.ext/.su", "/system/usr/we-need-root/su"};
        boolean found = false;
        for (String path : paths) {
            File file = new File(path);
            if (file.exists() && file.canExecute()) { found = true; break; }
        }
        String output = runCommand(new String[]{"su", "-c", "id"}, 2200);
        if (output != null && output.contains("uid=0")) return RootStatus.ROOTED;
        if (found) return RootStatus.UNKNOWN;
        return RootStatus.NOT_ROOTED;
    }

    private String readProp(String key) {
        String value = runCommand(new String[]{"getprop", key}, 1000);
        return value == null ? "" : value.trim();
    }

    private String runCommand(String[] command, long timeoutMs) {
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroy();
                return null;
            }
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (output.length() > 1500) break;
                    output.append(line).append('\n');
                }
            }
            return output.toString().trim();
        } catch (Exception ignored) {
            if (process != null) process.destroy();
            return null;
        }
    }

    private String readFirstLine(String path) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(path)))) {
            String line = reader.readLine();
            return line == null ? "غير متاح" : line;
        } catch (Exception ignored) { return "غير متاح"; }
    }

    private String join(String[] values) {
        return values == null || values.length == 0 ? "غير متاح" : TextUtils.join(", ", values);
    }
    private String showEmpty(String value) { return TextUtils.isEmpty(value) ? "غير متاح" : value; }

    private void copyReport() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("JASSIM ROOT AI report", latestReport));
        Toast.makeText(this, "تم نسخ التقرير", Toast.LENGTH_SHORT).show();
    }

    private void showHelp() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("ما الذي يمكن فعله؟")
                .setMessage("هذا التطبيق أداة تشخيص فقط. إذا كان Bootloader مفتوحاً، فقد يكون تثبيت Magisk ممكناً بعد الحصول على boot.img أصلي ومطابق تماماً للبناء. إذا كان Bootloader مقفلاً، فلا يمكن لتطبيق عادي فتحه أو منح نفسه Root من دون مسار أمني خاص موثّق. لا توجد طريقة عامة وآمنة لتجاوز الحماية بالذكاء الاصطناعي وحده.\n\nلا يفلش التطبيق أي قسم، ولا يحذف بياناتك، ولا يطلب صلاحيات خاصة.")
                .setPositiveButton("حسناً", null).show();
    }

    private LinearLayout card(int color) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        layout.setPadding(dp(14), dp(14), dp(14), dp(14));
        layout.setBackground(background(color, 16));
        return layout;
    }
    private TextView sectionTitle(String value) { return text(value, 16, BLUE, true); }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        view.setTextDirection(View.TEXT_DIRECTION_RTL);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setLineSpacing(dp(3), 1.0f);
        return view;
    }
    private Button button(String label, int color) {
        Button button = new Button(this);
        button.setText(label); button.setTextSize(14); button.setTextColor(WHITE);
        button.setAllCaps(false); button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(background(color, 14));
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        return button;
    }
    private GradientDrawable background(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color); drawable.setCornerRadius(dp(radius));
        return drawable;
    }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private LinearLayout.LayoutParams matchWrapWithTop(int top) {
        LinearLayout.LayoutParams lp = matchWrap(); lp.topMargin = dp(top); return lp;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private enum RootStatus {
        ROOTED("تم تنفيذ su -c id وإرجاع uid=0"),
        NOT_ROOTED("لم يتم اكتشاف su عامل"),
        UNKNOWN("تم العثور على su لكن لم يتم إثبات uid=0");
        final String description;
        RootStatus(String description) { this.description = description; }
    }
    private static class DeviceReport {
        final String summary, bootLabel, rootLabel, analysis, details, fullReport;
        final int bootColor, rootColor;
        DeviceReport(String summary, String bootLabel, int bootColor, String rootLabel, int rootColor,
                     String analysis, String details, String fullReport) {
            this.summary = summary; this.bootLabel = bootLabel; this.bootColor = bootColor;
            this.rootLabel = rootLabel; this.rootColor = rootColor;
            this.analysis = analysis; this.details = details; this.fullReport = fullReport;
        }
    }
}
