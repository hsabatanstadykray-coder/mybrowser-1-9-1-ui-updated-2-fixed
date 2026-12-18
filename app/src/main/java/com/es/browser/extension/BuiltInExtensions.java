package com.es.browser.extension;

import com.es.browser.ReaderStyle;

import java.util.ArrayList;
import java.util.List;

/** The extensions that ship with the browser. */
public final class BuiltInExtensions {

    private BuiltInExtensions() {}

    public static List<Extension> create() {
        List<Extension> list = new ArrayList<Extension>();

        list.add(new Extension("reader", "وضع قراءة مريح",
                "عمود نص هادئ مع خط مريح يخفي عناصر الإزعاج",
                ReaderStyle.CSS,
                true, true, Extension.ANY_SITE, false));

        list.add(new Extension("dark", "وضع داكن للصفحات",
                "ألوان داكنة مريحة للقراءة الليلية",
                "html,body{background:#111820!important;color:#E6EEF5!important;}"
                + "body *{background-color:transparent!important;color:#E6EEF5!important;"
                + "border-color:#37455A!important;}"
                + "a,a *{color:#7FD8CE!important;}"
                + "input,textarea,select,button{background:#1D2735!important;color:#E6EEF5!important;"
                + "border:1px solid #4A5A70!important;}"
                + "pre,code{background:#1A2431!important;color:#CFE0F0!important;}"
                + "img,video{opacity:.92!important;}",
                true, true, Extension.ANY_SITE, false));

        list.add(new Extension("large-text", "نص أكبر",
                "تكبير خط الصفحة دون كسر التخطيط",
                "body{font-size:19px!important;line-height:1.8!important;}"
                + "p,li,span,div{line-height:1.8!important;}",
                true, true, Extension.ANY_SITE, false));

        list.add(new Extension("hide-ads", "إخفاء مساحات الإعلانات",
                "يزيل الفراغات التي تتركها الإعلانات في الصفحة",
                "[class*=ad-],[class*=_ad],[id*=ad-],[id*=_ad],[class*=advert],[id*=advert],"
                + "[class*=banner],[id*=banner],[class*=sponsor],[id*=sponsor],"
                + "[class*=popup],[id*=popup],[class*=modal],[id*=modal],"
                + "[class*=taboola],[id*=taboola],[class*=outbrain],[id*=outbrain],"
                + "[aria-label*=Advertisement i],[class*=newsletter],[id*=newsletter]"
                + "{display:none!important;max-height:0!important;min-height:0!important;}",
                true, true, Extension.ANY_SITE, false));

        list.add(new Extension("link-hints", "إظهار وجهات الروابط",
                "يضع شارة صغيرة أمام كل رابط خارجي لتعرف وجهته قبل الضغط",
                "(function(){if(window.__mbLH)return;window.__mbLH=1;"
                + "var links=document.querySelectorAll('a[href]');"
                + "for(var i=0;i<links.length;i++){(function(a){"
                + "if(a.dataset.mbHinted)return;a.dataset.mbHinted='1';"
                + "var href=a.href||'';"
                + "if(!/^https?:/i.test(href))return;"
                + "try{var u=new URL(href,location.href);"
                + "if(u.hostname===location.hostname)return;"
                + "var badge=document.createElement('span');"
                + "badge.textContent='↗ '+u.hostname.replace(/^www\\./,'');"
                + "badge.style.cssText='font-size:11px;font-family:sans-serif;opacity:.55;"
                + "margin-inline-start:6px;border:1px solid currentColor;border-radius:6px;"
                + "padding:0 4px;white-space:nowrap;pointer-events:none;';"
                + "a.insertBefore(badge,a.firstChild);}catch(e){}})"
                + "(links[i]);}})();",
                false, true, Extension.ANY_SITE, false));

        list.add(new Extension("copy-text", "إتاحة نسخ النص",
                "يرفع منع النسخ في المواقع التي تحجب التحديد",
                "(function(){if(window.__mbCT)return;window.__mbCT=1;"
                + "var style=document.createElement('style');"
                + "style.textContent='*{user-select:text!important;-webkit-user-select:text!important;}"
                + "::selection{background:#2BD4C0!important;color:#08201E!important;}';"
                + "(document.head||document.documentElement).appendChild(style);})();",
                false, true, Extension.ANY_SITE, false));

        list.add(new Extension("quick-share", "زر مشاركة سريع",
                "زر عائم لمشاركة الصفحة الحالية بضغطة واحدة",
                "(function(){if(window.__mbQS)return;window.__mbQS=1;"
                + "var b=document.createElement('div');"
                + "b.textContent='↗ مشاركة';"
                + "b.style.cssText='position:fixed;bottom:18px;inset-inline-end:18px;z-index:2147483647;"
                + "background:#0E1C30;color:#8FE7DC;border:1px solid #2BD4C0;border-radius:24px;"
                + "padding:10px 16px;font:600 13px sans-serif;cursor:pointer;box-shadow:0 6px 18px rgba(0,0,0,.35);';"
                + "b.addEventListener('click',function(){try{"
                + "MyBrowserExtensions.share(document.title||'',location.href);}catch(e){}});"
                + "(document.body||document.documentElement).appendChild(b);})();",
                false, true, Extension.ANY_SITE, false));

        list.add(new Extension("quick-translate", "زر ترجمة سريع",
                "زر عائم يترجم الصفحة إلى العربية بضغطة واحدة",
                "(function(){if(window.__mbQT)return;window.__mbQT=1;"
                + "var b=document.createElement('div');"
                + "b.textContent='文 ترجمة';"
                + "b.style.cssText='position:fixed;bottom:18px;inset-inline-end:18px;z-index:2147483647;"
                + "background:#0E1C30;color:#8FE7DC;border:1px solid #2BD4C0;border-radius:24px;"
                + "padding:10px 16px;font:600 13px sans-serif;cursor:pointer;box-shadow:0 6px 18px rgba(0,0,0,.35);';"
                + "b.addEventListener('click',function(){try{"
                + "MyBrowserExtensions.translate();}catch(e){}});"
                + "(document.body||document.documentElement).appendChild(b);})();",
                false, true, Extension.ANY_SITE, false));

        return list;
    }
}
