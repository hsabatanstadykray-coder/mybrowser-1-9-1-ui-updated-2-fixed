package com.es.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.webkit.WebView;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;

/**
 * A console window for the browser.
 *
 * <p>The catalogue mixes three families of commands: commands that read the
 * page that is open right now (links, images, keywords, forms...), commands
 * that probe the site over the network (status, certificate, DNS, ports) and
 * commands that drive the browser itself. Every command can be tapped in the
 * list or typed by name.
 */
final class Terminal {

    /** What the terminal needs from the activity that owns it. */
    interface Host {
        Activity activity();
        WebView activeWebView();
        void runDrawerAction(int action);
        void runPageScript(String script);
        void sizePopup(AlertDialog dialog);
        String currentUrl();
        String currentTitle();
        ArrayList<String> recentHistory(int limit);
    }

    private static final int PAGE = 0;
    private static final int NETWORK = 1;
    private static final int ACTION = 2;
    private static final int LOCAL = 3;
    private static final int HELP = 4;

    private static final int MAX_OUTPUT = 24000;

    /** One catalogue entry. */
    private static final class Command {
        final String key;
        final String name;
        final String desc;
        final int kind;
        final int action;
        final String script;

        Command(String key, String name, String desc, int kind, int action, String script) {
            this.key = key;
            this.name = name;
            this.desc = desc;
            this.kind = kind;
            this.action = action;
            this.script = script;
        }
    }

    // --- scripts that read the open page ------------------------------------
    private static final String JS_INFO =
            "var d=document,b=d.body,t=b?(b.innerText||''):'',w=t.trim()?t.trim().split(/\\s+/).length:0;"
            + "return 'العنوان: '+(d.title||'(بلا عنوان)')+'\\n'"
            + "+'الرابط: '+location.href+'\\n'"
            + "+'النطاق: '+(location.hostname||'(صفحة محلية)')+'\\n'"
            + "+'اللغة: '+(d.documentElement.lang||'غير محددة')+'\\n'"
            + "+'عدد الكلمات: '+w+'\\n'"
            + "+'عدد الحروف: '+t.length+'\\n'"
            + "+'الروابط: '+d.links.length+'\\n'"
            + "+'الصور: '+d.images.length+'\\n'"
            + "+'النماذج: '+d.forms.length+'\\n'"
            + "+'السكربتات: '+d.scripts.length+'\\n'"
            + "+'حجم DOM: '+(d.documentElement.outerHTML.length/1024).toFixed(1)+' كيلوبايت';";

    private static final String JS_LINKS =
            "var a=d.querySelectorAll('a[href]'),out=[],seen={};"
            + "for(var i=0;i<a.length&&out.length<60;i++){var h=a[i].href,"
            + "t=(a[i].innerText||a[i].textContent||'').trim().replace(/\\s+/g,' ');"
            + "if(!h||seen[h]||/^(mailto|tel|javascript):/i.test(h))continue;seen[h]=1;"
            + "out.push((t?t.slice(0,40):'(بلا نص)')+' -> '+h);}"
            + "return 'عدد الروابط: '+out.length+'\\n'+out.join('\\n');";

    private static final String JS_EXTERNAL =
            "var host=location.hostname,a=d.querySelectorAll('a[href]'),out=[],seen={};"
            + "for(var i=0;i<a.length&&out.length<60;i++){var h=a[i].href;if(!h||seen[h])continue;"
            + "try{var u=new URL(h,location.href);if(u.hostname&&u.hostname!==host){seen[h]=1;"
            + "out.push(u.hostname+' -> '+h);}}catch(e){}}"
            + "return 'روابط خارجية: '+out.length+'\\n'+out.join('\\n');";

    private static final String JS_IMAGES =
            "var im=d.images,out=[];"
            + "for(var i=0;i<im.length&&out.length<60;i++){var s=im[i].currentSrc||im[i].src;"
            + "if(s)out.push(((im[i].alt||'صورة').slice(0,30))+' -> '+s);}"
            + "return 'عدد الصور: '+im.length+'\\n'+out.join('\\n');";

    private static final String JS_EMAILS =
            "var found={},out=[],a=d.querySelectorAll('a[href^=\"mailto:\"]');"
            + "for(var i=0;i<a.length;i++){var m=a[i].href.replace(/^mailto:/i,'').split('?')[0];"
            + "if(m&&!found[m]){found[m]=1;out.push(m);}}"
            + "var t=(d.body?d.body.innerText:''),re=/[A-Z0-9._+\\x25-]+@[A-Z0-9.-]+\\.[A-Z]{2,}/gi,m2;"
            + "while((m2=re.exec(t))&&out.length<60){if(!found[m2[0]]){found[m2[0]]=1;out.push(m2[0]);}}"
            + "return 'عناوين البريد: '+out.length+'\\n'+out.join('\\n');";

    private static final String JS_PHONES =
            "var found={},out=[],a=d.querySelectorAll('a[href^=\"tel:\"]');"
            + "for(var i=0;i<a.length;i++){var t=a[i].href.replace(/^tel:/i,'');"
            + "if(t&&!found[t]){found[t]=1;out.push(t);}}"
            + "var b=(d.body?d.body.innerText:''),re=/(?:\\+?\\d[\\d\\s.-]{7,16}\\d)/g,m;"
            + "while((m=re.exec(b))&&out.length<40){var s=m[0].trim();"
            + "if(s.length>7&&!found[s]){found[s]=1;out.push(s);}}"
            + "return 'أرقام الهواتف: '+out.length+'\\n'+out.join('\\n');";

    private static final String JS_MEDIA =
            "var v=d.querySelectorAll('video,source,audio'),out=[];"
            + "for(var i=0;i<v.length&&out.length<40;i++){var s=v[i].currentSrc||v[i].src||v[i].href;"
            + "if(s)out.push(s);}"
            + "return 'ملفات وسائط: '+out.length+'\\n'+out.join('\\n');";

    private static final String JS_KEYWORDS =
            "var t=(d.body?d.body.innerText:'').toLowerCase();"
            + "var stop={the:1,and:1,for:1,are:1,but:1,not:1,you:1,all:1,can:1,her:1,was:1,"
            + "one:1,our:1,out:1,has:1,had:1,his:1,how:1,its:1,new:1,now:1,this:1,that:1,"
            + "with:1,from:1,they:1,been:1,more:1,when:1,will:1,would:1,there:1,their:1,"
            + "من:1,في:1,على:1,الى:1,عن:1,هذا:1,هذه:1,التي:1,الذي:1,مع:1,هو:1,هي:1,"
            + "ما:1,لا:1,ان:1,او:1,كل:1,كان:1,قد:1,بين:1,بعد:1,قبل:1,عند:1,حتى:1,"
            + "كما:1,غير:1,يمكن:1,هناك:1,التي:1};"
            + "var w=t.match(/[a-z\\u0600-\\u06FF]{3,}/g)||[],count={},list=[];"
            + "for(var i=0;i<w.length;i++){var k=w[i];if(stop[k])continue;count[k]=(count[k]||0)+1;}"
            + "for(var key in count)list.push([key,count[key]]);"
            + "list.sort(function(a,b){return b[1]-a[1];});"
            + "var res=[];for(var j=0;j<Math.min(20,list.length);j++)"
            + "res.push(list[j][0]+'  ('+list[j][1]+')');"
            + "return 'أكثر الكلمات تكرارًا ('+res.length+'):\\n'+res.join('\\n');";

    private static final String JS_TEXT =
            "var t=(d.body?d.body.innerText:'').replace(/\\s+/g,' ').trim();"
            + "return 'أول 800 حرف من الصفحة:\\n'+t.slice(0,800);";

    private static final String JS_META =
            "var m=d.querySelectorAll('meta[name],meta[property]'),out=[];"
            + "for(var i=0;i<m.length&&out.length<40;i++){var k=m[i].getAttribute('name')||m[i].getAttribute('property');"
            + "var v=m[i].getAttribute('content');if(k&&v)out.push(k+': '+(v.length>180?v.slice(0,180)+'...':v));}"
            + "var c=d.querySelector('link[rel=\"canonical\"]');if(c)out.push('canonical: '+c.href);"
            + "return 'وسوم الصفحة:\\n'+out.join('\\n');";

    private static final String JS_TABLES =
            "var ts=d.querySelectorAll('table'),out=[];"
            + "for(var i=0;i<ts.length&&out.length<6;i++){var t=ts[i];"
            + "var rows=t.querySelectorAll('tr'),cols=0;"
            + "for(var q=0;q<rows.length;q++){var n=rows[q].querySelectorAll('td,th').length;if(n>cols)cols=n;}"
            + "out.push('جدول '+(i+1)+': '+t.rows.length+' صف x '+cols+' عمود');"
            + "for(var j=1;j<Math.min(4,rows.length);j++){var cs=rows[j].querySelectorAll('td,th'),c=[];"
            + "for(var k=0;k<cs.length&&k<6;k++)c.push((cs[k].innerText||'').trim().slice(0,24));"
            + "out.push('  | '+c.join(' | '));}}"
            + "return 'عدد الجداول: '+ts.length+'\\n'+out.join('\\n');";

    private static final String JS_FORMS =
            "var fs=d.querySelectorAll('form'),out=[];"
            + "for(var i=0;i<fs.length&&out.length<20;i++){var f=fs[i],n=[],ins=f.querySelectorAll('input,select,textarea');"
            + "for(var j=0;j<ins.length&&j<8;j++)n.push(ins[j].name||ins[j].type||'?');"
            + "out.push('نموذج '+(i+1)+' -> '+(f.action||'(بدون إجراء)')+' ['+(f.method||'get').toUpperCase()+']'"
            + "+'\\n  الحقول: '+(n.join(', ')||'لا يوجد'));}"
            + "return 'عدد النماذج: '+fs.length+'\\n'+out.join('\\n');";

    private static final String JS_PERF =
            "var p=window.performance,nav=null,res=[];"
            + "if(p&&p.getEntriesByType){nav=p.getEntriesByType('navigation')[0];}"
            + "var r=(p&&p.getEntriesByType)?p.getEntriesByType('resource'):[],sum=0;"
            + "for(var i=0;i<r.length;i++)sum+=(r[i].duration||0);"
            + "res.push('طلبات الشبكة: '+r.length);"
            + "res.push('مجموع زمن تحميل الموارد: '+(sum/1000).toFixed(2)+' ثانية');"
            + "res.push('جاهزية DOM: '+(nav&&nav.domContentLoadedEventEnd?Math.round(nav.domContentLoadedEventEnd-nav.startTime):'?')+' ميلي ثانية');"
            + "res.push('حجم DOM: '+(document.documentElement.outerHTML.length/1024).toFixed(1)+' كيلوبايت');"
            + "res.push('عدد عناصر DOM: '+document.getElementsByTagName('*').length);"
            + "return res.join('\\n');";

    private static Terminal open;

    private final Host host;
    private final TextView output;
    private final ScrollView outputScroll;
    private EditText input;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final HashSet<String> pending = new HashSet<String>();

    private Terminal(Host host, TextView output, ScrollView outputScroll, EditText input) {
        this.host = host;
        this.output = output;
        this.outputScroll = outputScroll;
        this.input = input;
    }

    /** The console is built in two steps: the list first, the input box after. */
    private void setInput(EditText field) {
        this.input = field;
    }

    /** Number of commands in the catalogue, shown as a badge in the drawer. */
    static int commandCount() {
        return catalog().size();
    }

    /** Opens the console window. */
    static void show(final Host host) {
        final Activity activity = host.activity();
        if (activity == null) return;

        final List<Command> commands = catalog();

        final TextView output = new TextView(activity);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextSize(11.5f);
        output.setTextColor(Palette.textPrimary);
        output.setBackgroundResource(R.drawable.source_text_bg);
        output.setPadding(UiKit.dp(activity, 10), UiKit.dp(activity, 10),
                UiKit.dp(activity, 10), UiKit.dp(activity, 10));
        output.setTextIsSelectable(true);
        // A console reads left to right even in the Arabic layout, so the
        // prompt and the mixed lines keep a stable order.
        output.setTextDirection(View.TEXT_DIRECTION_LTR);
        output.setGravity(Gravity.LEFT | Gravity.TOP);

        final ScrollView outputScroll = new ScrollView(activity);
        outputScroll.addView(output, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(outputScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(activity, 190)));

        TextView label = new TextView(activity);
        label.setText("الأوامر المتاحة — اضغط على أي أمر");
        label.setTextColor(Palette.accent);
        label.setTextSize(12);
        label.setPadding(UiKit.dp(activity, 4), UiKit.dp(activity, 10),
                UiKit.dp(activity, 4), UiKit.dp(activity, 4));
        body.addView(label);

        final Terminal terminal = new Terminal(host, output, outputScroll, null);

        for (final Command command : commands) {
            View row = terminal.commandRow(command);
            body.addView(row);
        }

        final ScrollView bodyScroll = new ScrollView(activity);
        bodyScroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextColor(Palette.textPrimary);
        input.setHintTextColor(Palette.textMuted);
        input.setHint("اكتب أمرًا… مثل: روابط");
        input.setTextSize(13);
        input.setPadding(UiKit.dp(activity, 10), 0, UiKit.dp(activity, 10), 0);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);

        final LinearLayout inputRow = new LinearLayout(activity);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(0, UiKit.dp(activity, 8), 0, 0);
        inputRow.addView(input, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView run = terminal.actionButton("تشغيل");
        TextView clear = terminal.actionButton("مسح");
        int gap = UiKit.dp(activity, 8);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonParams.setMargins(gap, 0, 0, 0);
        inputRow.addView(run, buttonParams);
        inputRow.addView(clear, buttonParams);

        // The popup has one fixed height for every window in the app, so the
        // command list takes what is left and the input row stays at the bottom.
        final LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 6),
                UiKit.dp(activity, 14), UiKit.dp(activity, 6));
        root.addView(bodyScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(inputRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        terminal.setInput(input);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("ترمينال — أوامر المواقع والمتصفح")
                .setView(root)
                .setNegativeButton("إغلاق", null)
                .create();

        View.OnClickListener runListener = new View.OnClickListener() {
            @Override public void onClick(View v) { terminal.runTyped(); }
        };
        run.setOnClickListener(runListener);
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                    terminal.runTyped();
                    return true;
                }
                return false;
            }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                terminal.output.setText("");
                terminal.pending.clear();
            }
        });

        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface d) {
                if (open == terminal) open = null;
            }
        });

        open = terminal;
        dialog.show();
        host.sizePopup(dialog);
        terminal.appendLine("ترمينال", terminal.welcome());
    }

    private String welcome() {
        String url = host.currentUrl();
        String title = host.currentTitle();
        StringBuilder sb = new StringBuilder();
        sb.append("MyBrowser 1.9.1 — ");
        sb.append(catalog().size());
        sb.append(" أمرًا جاهزًا. اكتب اسم الأمر أو اضغط عليه.\n");
        sb.append("الموقع الحالي: ").append(TextUtils.isEmpty(title) ? "—" : title).append("\n");
        sb.append("الرابط: ").append(TextUtils.isEmpty(url) ? "—" : url);
        return sb.toString();
    }

    // -----------------------------------------------------------------------
    // Command catalogue
    // -----------------------------------------------------------------------

    private static List<Command> catalog() {
        List<Command> list = new ArrayList<Command>();
        list.add(new Command("معلومات", "معلومات الصفحة",
                "العنوان والرابط وحجم الصفحة وعدد عناصرها", PAGE, 0, JS_INFO));
        list.add(new Command("روابط", "روابط الصفحة",
                "كل روابط الصفحة مع نص كل رابط", PAGE, 0, JS_LINKS));
        list.add(new Command("خارجي", "روابط خارجية",
                "الروابط المؤدية إلى نطاقات أخرى", PAGE, 0, JS_EXTERNAL));
        list.add(new Command("صور", "صور الصفحة",
                "روابط الصور مع النص البديل", PAGE, 0, JS_IMAGES));
        list.add(new Command("بريد", "عناوين البريد",
                "كل عناوين البريد الموجودة في الصفحة", PAGE, 0, JS_EMAILS));
        list.add(new Command("هاتف", "أرقام الهواتف",
                "أرقام الهواتف الموجودة في الصفحة", PAGE, 0, JS_PHONES));
        list.add(new Command("فيديو", "ملفات الوسائط",
                "روابط الفيديو والصوتيات", PAGE, 0, JS_MEDIA));
        list.add(new Command("كلمات", "أكثر الكلمات",
                "الكلمات الأكثر تكرارًا مع عددها", PAGE, 0, JS_KEYWORDS));
        list.add(new Command("مقتطف", "مقتطف من النص",
                "أول 800 حرف من نص الصفحة", PAGE, 0, JS_TEXT));
        list.add(new Command("وسوم", "وسوم الصفحة",
                "وسوم meta والرابط المعياري", PAGE, 0, JS_META));
        list.add(new Command("جداول", "جداول الصفحة",
                "عدد الجداول وأول صفوفها", PAGE, 0, JS_TABLES));
        list.add(new Command("نماذج", "نماذج الصفحة",
                "حقول النماذج ووجهات إرسالها", PAGE, 0, JS_FORMS));
        list.add(new Command("أداء", "أداء التحميل",
                "عدد الطلبات وزمن التحميل وحجم DOM", PAGE, 0, JS_PERF));

        list.add(new Command("فحص", "فحص الموقع",
                "حالة الاستجابة ونوع المحتوى وحجمه وزمن الرد", NETWORK, 0, null));
        list.add(new Command("شهادة", "شهادة SSL",
                "صاحب الشهادة وجهة الإصدار وتاريخ الصلاحية", NETWORK, 0, null));
        list.add(new Command("dns", "حلب DNS",
                "عناوين IP التي يقابلها نطاق الموقع", NETWORK, 0, null));
        list.add(new Command("منفذ", "فحص المنفذ",
                "هل يستجيب الموقع على المنفذين 443 و80", NETWORK, 0, null));

        list.add(new Command("سجل", "آخر المواقع",
                "آخر عشرة مواقع زرتها من داخل التطبيق", LOCAL, 0, null));
        list.add(new Command("مساعدة", "كل الأوامر",
                "عرض قائمة الأوامر كاملة مع شرح مختصر", HELP, 0, null));

        list.add(new Command("نسخ", "نسخ الرابط",
                "نسخ رابط الصفحة إلى الحافظة", ACTION, Actions.COPY, null));
        list.add(new Command("مشاركة", "مشاركة الصفحة",
                "مشاركة رابط الصفحة مع تطبيق آخر", ACTION, Actions.SHARE, null));
        list.add(new Command("ترجمة", "ترجمة الصفحة",
                "ترجمة الصفحة الحالية", ACTION, Actions.TRANSLATE, null));
        list.add(new Command("بحث", "بحث داخل الصفحة",
                "البحث في نص الصفحة المفتوحة", ACTION, Actions.FIND_IN_PAGE, null));
        list.add(new Command("مصدر", "مصدر الصفحة",
                "عرض HTML الصفحة الحي", ACTION, Actions.PAGE_SOURCE, null));
        list.add(new Command("قراءة", "وضع القراءة",
                "تشغيل أو إيقاف وضع القراءة", ACTION, Actions.READER_MODE, null));
        list.add(new Command("تحديث", "تحديث",
                "إعادة تحميل الصفحة", ACTION, Actions.RELOAD, null));
        list.add(new Command("كاش", "تحديث نظيف",
                "إعادة تحميل بلا كاش", ACTION, Actions.RELOAD_CLEAN, null));
        list.add(new Command("ليلي", "الوضع الليلي",
                "تبديل الوضع الليلي", ACTION, Actions.NIGHT, null));
        list.add(new Command("سطح", "عرض سطح المكتب",
                "تبديل User-Agent بين الجوال وسطح المكتب", ACTION, Actions.DESKTOP, null));
        list.add(new Command("ملء", "ملء الشاشة",
                "دخول أو الخروج من ملء الشاشة", ACTION, Actions.FULLSCREEN, null));
        list.add(new Command("تكبير", "تكبير النص",
                "تكبير أو تصغير نص الصفحة", ACTION, Actions.TEXT_ZOOM, null));
        list.add(new Command("طباعة", "طباعة / PDF",
                "حفظ الصفحة PDF أو طباعتها", ACTION, Actions.SAVE_PDF, null));
        list.add(new Command("لقطة", "لقطة شاشة",
                "حفظ لقطة من الصفحة", ACTION, Actions.SCREENSHOT, null));
        list.add(new Command("حجب", "مانع الإعلانات",
                "إعدادات مانع الإعلانات وعدد المحجوب", ACTION, Actions.AD_BLOCK, null));
        list.add(new Command("تنزيلات", "التنزيلات",
                "مدير التنزيلات", ACTION, Actions.DOWNLOADS, null));
        list.add(new Command("تبويب", "تبويب جديد",
                "فتح تبويب جديد", ACTION, Actions.NEW_TAB, null));
        list.add(new Command("رئيسية", "الصفحة الرئيسية",
                "العودة إلى الصفحة الرئيسية", ACTION, Actions.HOME, null));
        list.add(new Command("علامة", "إضافة للمفضلة",
                "حفظ الصفحة في المفضلة", ACTION, Actions.ADD_BOOKMARK, null));
        list.add(new Command("محفوظ", "محفوظ للقراءة",
                "حفظ الصفحة للقراءة لاحقًا", ACTION, Actions.READ_LATER, null));
        return list;
    }

    private static String alias(String typed) {
        String value = typed.trim().toLowerCase(Locale.US);
        if (value.equals("info")) return "معلومات";
        if (value.equals("links")) return "روابط";
        if (value.equals("external")) return "خارجي";
        if (value.equals("images")) return "صور";
        if (value.equals("emails") || value.equals("mail")) return "بريد";
        if (value.equals("phones")) return "هاتف";
        if (value.equals("keywords")) return "كلمات";
        if (value.equals("text")) return "مقتطف";
        if (value.equals("meta")) return "وسوم";
        if (value.equals("tables")) return "جداول";
        if (value.equals("forms")) return "نماذج";
        if (value.equals("perf") || value.equals("speed")) return "أداء";
        if (value.equals("status") || value.equals("head")) return "فحص";
        if (value.equals("cert") || value.equals("ssl")) return "شهادة";
        if (value.equals("ping") || value.equals("port")) return "منفذ";
        if (value.equals("history")) return "سجل";
        if (value.equals("copy")) return "نسخ";
        if (value.equals("share")) return "مشاركة";
        if (value.equals("translate")) return "ترجمة";
        if (value.equals("find")) return "بحث";
        if (value.equals("source")) return "مصدر";
        if (value.equals("reader")) return "قراءة";
        if (value.equals("reload")) return "تحديث";
        if (value.equals("night")) return "ليلي";
        if (value.equals("desktop")) return "سطح";
        if (value.equals("fullscreen")) return "ملء";
        if (value.equals("zoom")) return "تكبير";
        if (value.equals("pdf")) return "طباعة";
        if (value.equals("screenshot")) return "لقطة";
        if (value.equals("adblock")) return "حجب";
        if (value.equals("downloads")) return "تنزيلات";
        if (value.equals("tab")) return "تبويب";
        if (value.equals("home")) return "رئيسية";
        if (value.equals("bookmark")) return "علامة";
        if (value.equals("help")) return "مساعدة";
        return value;
    }

    // -----------------------------------------------------------------------
    // Running commands
    // -----------------------------------------------------------------------

    private void runTyped() {
        if (input == null) return;
        String typed = input.getText().toString().trim();
        input.setText("");
        if (typed.length() == 0) return;
        Command command = find(typed);
        if (command == null) {
            appendLine(typed, "أمر غير معروف. اكتب «مساعدة» لعرض الأوامر.");
            return;
        }
        run(command);
    }

    private Command find(String typed) {
        String needle = alias(typed);
        for (Command command : catalog()) {
            if (command.key.equals(needle) || command.name.equals(typed.trim())) return command;
        }
        for (Command command : catalog()) {
            if (command.name.toLowerCase(Locale.US).equals(needle)) return command;
        }
        return null;
    }

    private void run(Command command) {
        switch (command.kind) {
            case PAGE:
                runPageScript(command);
                break;
            case NETWORK:
                runNetwork(command);
                break;
            case ACTION:
                appendLine(command.name, "تم التنفيذ ✔");
                host.runDrawerAction(command.action);
                break;
            case LOCAL:
                appendLine(command.name, localReport());
                break;
            case HELP:
                appendLine(command.name, helpReport());
                break;
            default:
                break;
        }
    }

    private void runPageScript(final Command command) {
        final String script = "(function(){try{var r=(function(){var d=document;" + command.script
                + "})();if(typeof MyBrowserTerminal!=='undefined'){MyBrowserTerminal.result('"
                + command.name + "',String(r));}}catch(e){if(typeof MyBrowserTerminal!=='undefined'){"
                + "MyBrowserTerminal.result('" + command.name + "','خطأ: '+(e&&e.message?e.message:e));}}})()";
        pending.add(command.name);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (pending.remove(command.name)) {
                    appendRaw("لم تصل نتيجة — قد يمنع الموقع تنفيذ السكربتات.");
                }
            }
        }, 5000);
        host.runPageScript(script);
    }

    private void runNetwork(final Command command) {
        final String url = host.currentUrl();
        if (TextUtils.isEmpty(url) || !url.startsWith("http")) {
            appendLine(command.name, "افتح صفحة ويب أولًا ثم أعد الأمر.");
            return;
        }
        appendLine(command.name, "جارٍ الفحص…");
        final Activity activity = host.activity();
        new Thread(new Runnable() {
            @Override public void run() {
                String result;
                try {
                    if ("فحص".equals(command.key)) result = probe(url);
                    else if ("شهادة".equals(command.key)) result = certificate(url);
                    else if ("dns".equals(command.key)) result = dns(url);
                    else result = ports(url);
                } catch (Exception error) {
                    result = "خطأ: " + (error.getMessage() == null ? error.toString() : error.getMessage());
                }
                final String text = result;
                activity.runOnUiThread(new Runnable() {
                    @Override public void run() { appendRaw(text); }
                });
            }
        }).start();
    }

    private String helpReport() {
        StringBuilder sb = new StringBuilder();
        List<Command> commands = catalog();
        for (int i = 0; i < commands.size(); i++) {
            Command command = commands.get(i);
            sb.append(command.key).append(" — ").append(command.name).append(": ")
                    .append(command.desc).append("\n");
        }
        return sb.toString();
    }

    private String localReport() {
        ArrayList<String> entries = host.recentHistory(10);
        if (entries == null || entries.isEmpty()) return "السجل فارغ.";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            sb.append(i + 1).append(". ").append(entries.get(i)).append("\n");
        }
        return sb.toString();
    }

    // --- network probes ------------------------------------------------------

    private static String probe(String url) {
        HttpURLConnection connection = null;
        try {
            long started = System.currentTimeMillis();
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestMethod("HEAD");
            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_BAD_METHOD || code == -1) {
                connection.disconnect();
                connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestMethod("GET");
                code = connection.getResponseCode();
            }
            long elapsed = System.currentTimeMillis() - started;
            StringBuilder sb = new StringBuilder();
            sb.append("الحالة: ").append(code).append(" ").append(status(code)).append("\n");
            sb.append("نوع المحتوى: ").append(nullTo(connection.getContentType())).append("\n");
            long length = connection.getContentLength();
            sb.append("حجم المحتوى: ").append(length < 0 ? "غير معروف" : (length / 1024) + " كيلوبايت")
                    .append("\n");
            sb.append("زمن الرد: ").append(elapsed).append(" ميلي ثانية\n");
            sb.append("الخادم: ").append(nullTo(connection.getHeaderField("Server"))).append("\n");
            sb.append("الضغط: ").append(nullTo(connection.getContentEncoding())).append("\n");
            sb.append("العنوان النهائي: ").append(nullTo(connection.getURL().toString()));
            return sb.toString();
        } catch (Exception error) {
            return "تعذّر الفحص: " + (error.getMessage() == null ? error.toString() : error.getMessage());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String certificate(String url) {
        if (!url.toLowerCase(Locale.US).startsWith("https://")) {
            return "الشهادة متاحة على https فقط، وهذا الموقع غير مشفّر.";
        }
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestMethod("HEAD");
            connection.connect();
            java.security.cert.Certificate[] certificates = connection.getServerCertificates();
            if (certificates == null || certificates.length == 0) return "لم تُرجع الخادم أي شهادة.";
            X509Certificate certificate = (X509Certificate) certificates[0];
            StringBuilder sb = new StringBuilder();
            sb.append("المالك: ").append(nullTo(certificate.getSubjectDN().getName())).append("\n");
            sb.append("جهة الإصدار: ").append(nullTo(certificate.getIssuerDN().getName())).append("\n");
            sb.append("الصلاحية من: ").append(nullTo(certificate.getNotBefore().toString())).append("\n");
            sb.append("الصلاحية إلى: ").append(nullTo(certificate.getNotAfter().toString())).append("\n");
            sb.append("خوارزمية التوقيع: ").append(nullTo(certificate.getSigAlgName())).append("\n");
            sb.append("الرقم التسلسلي: ").append(certificate.getSerialNumber());
            return sb.toString();
        } catch (Exception error) {
            return "تعذّر قراءة الشهادة: " + (error.getMessage() == null ? error.toString() : error.getMessage());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String dns(String url) {
        try {
            String host = new URL(url).getHost();
            InetAddress[] addresses = InetAddress.getAllByName(host);
            StringBuilder sb = new StringBuilder();
            sb.append("النطاق: ").append(host).append("\n");
            sb.append("عدد العناوين: ").append(addresses.length).append("\n");
            for (int i = 0; i < addresses.length && i < 12; i++) {
                sb.append("• ").append(addresses[i].getHostAddress())
                        .append(addresses[i].isLoopbackAddress() ? " (حلقة محلية)" : "").append("\n");
            }
            return sb.toString();
        } catch (Exception error) {
            return "تعذّر حل النطاق: " + (error.getMessage() == null ? error.toString() : error.getMessage());
        }
    }

    private static String ports(String url) {
        StringBuilder sb = new StringBuilder();
        try {
            String host = new URL(url).getHost();
            sb.append("النطاق: ").append(host).append("\n");
            sb.append(checkPort(host, 443)).append("\n");
            sb.append(checkPort(host, 80));
        } catch (Exception error) {
            return "تعذّر فحص المنافذ: " + (error.getMessage() == null ? error.toString() : error.getMessage());
        }
        return sb.toString();
    }

    private static String checkPort(String host, int port) {
        Socket socket = new Socket();
        long started = System.currentTimeMillis();
        try {
            socket.connect(new InetSocketAddress(host, port), 5000);
            long elapsed = System.currentTimeMillis() - started;
            return "المنفذ " + port + ": مفتوح (" + elapsed + " ميلي ثانية)";
        } catch (Exception error) {
            return "المنفذ " + port + ": مغلق أو محجوب";
        } finally {
            try { socket.close(); } catch (Exception ignored) { }
        }
    }

    private static String status(int code) {
        if (code >= 200 && code < 300) return "OK";
        if (code >= 300 && code < 400) return "إعادة توجيه";
        if (code == 403) return "ممنوع";
        if (code == 404) return "غير موجود";
        if (code >= 500) return "خطأ في الخادم";
        return "";
    }

    private static String nullTo(String value) {
        return value == null || value.length() == 0 ? "—" : value;
    }

    // -----------------------------------------------------------------------
    // Output
    // -----------------------------------------------------------------------

    /** Called by the page bridge when a page command produced its result. */
    static void deliver(String command, String payload) {
        Terminal terminal = open;
        if (terminal == null) return;
        if (!terminal.pending.remove(command)) return;
        terminal.appendLine(command, payload);
    }

    private void appendLine(String prompt, String body) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append("$ ").append(prompt).append("\n");
        sb.setSpan(new ForegroundColorSpan(Palette.accent), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (body != null && body.length() > 0) sb.append(body);
        sb.append("\n");
        append(sb);
    }

    private void appendRaw(String body) {
        if (body == null || body.length() == 0) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(body);
        if (body.charAt(body.length() - 1) != '\n') sb.append("\n");
        append(sb);
    }

    private void append(CharSequence text) {
        if (output == null) return;
        output.append(text);
        if (output.length() > MAX_OUTPUT) {
            output.setText(output.getText().subSequence(output.length() - MAX_OUTPUT / 2, output.length()));
        }
        if (outputScroll != null) {
            outputScroll.post(new Runnable() {
                @Override public void run() { outputScroll.fullScroll(View.FOCUS_DOWN); }
            });
        }
    }

    // -----------------------------------------------------------------------
    // Small views
    // -----------------------------------------------------------------------

    private View commandRow(final Command command) {
        Activity activity = host.activity();
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UiKit.dp(activity, 8), UiKit.dp(activity, 8),
                UiKit.dp(activity, 8), UiKit.dp(activity, 8));
        row.setBackgroundResource(R.drawable.drawer_item_selector);

        TextView name = new TextView(activity);
        name.setText(command.name);
        name.setTextColor(Palette.accent);
        name.setTextSize(13);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setSingleLine(true);

        TextView desc = new TextView(activity);
        desc.setText(command.desc);
        desc.setTextColor(Palette.textMuted);
        desc.setTextSize(11.5f);
        desc.setSingleLine(true);
        desc.setEllipsize(TextUtils.TruncateAt.END);

        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nameParams.setMargins(UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8), 0);
        row.addView(name, nameParams);
        row.addView(desc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { run(command); }
        });
        return row;
    }

    private TextView actionButton(String label) {
        Activity activity = host.activity();
        TextView action = new TextView(activity);
        action.setText(label);
        action.setGravity(Gravity.CENTER);
        action.setTextColor(Palette.accent);
        action.setTextSize(13);
        int hPad = UiKit.dp(activity, 16);
        int vPad = UiKit.dp(activity, 8);
        action.setPadding(hPad, vPad, hPad, vPad);
        action.setBackground(UiKit.rounded(Palette.surfaceHigh, 18, activity, Palette.divider));
        return action;
    }
}
