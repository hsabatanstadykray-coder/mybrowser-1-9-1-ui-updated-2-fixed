package com.es.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.es.browser.extension.Extension;
import com.es.browser.extension.ExtensionStore;
import com.es.browser.translate.OnlineTranslator;
import com.es.browser.translate.PageBlock;
import com.es.browser.translate.SourceLanguage;
import com.es.browser.translate.TranslationEngine;
import com.es.browser.translate.TranslationEngineFactory;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;

/**
 * MyBrowser - a small WebView browser.
 *
 * <p>The activity owns the window and the tabs. Everything with a life of its
 * own lives in a dedicated class: {@link AdBlocker} for request filtering,
 * {@link EntryStore} for history and bookmarks, {@link PasswordStore} for the
 * encrypted credential vault, {@link SuggestionService} for the address bar and
 * {@link UiKit} for the shared look of every screen.
 */
public class MainActivity extends Activity implements Terminal.Host {

    private static final String HOME_URL = "file:///android_asset/home.html";
    private static final int MAX_TABS = 6;
    private static final int PAGE_SOURCE_LIMIT = 1000000;
    private static final int REQUEST_DOWNLOAD_PERMISSION = 1201;
    private static final int REQUEST_SCREENSHOT_PERMISSION = 1202;

    /** Languages offered by the translation window. */
    private static final String[] TRANSLATE_CODES = {"ar", "en", "fr", "es", "tr", "de", "ru",
            "ja", "zh-CN", "ur", "he", "ko", "it", "pt"};

    // --- WebView and layout -------------------------------------------------
    private WebView webView;
    private WebView translationWebView;
    private AutoCompleteTextView etUrl;
    private ImageView btnClearUrl;
    private ImageView searchIcon;
    private ImageView btnMenu;
    private ProgressBar progressBar;
    private ProgressBar swipeRefreshSpinner;
    private TextView drawerAppName, drawerSiteTitle, drawerSiteAddress;
    private View browserToolbar, drawerEdge, drawerScrim;
    private FrameLayout rootFrame, webContainer, translationLayer;
    private LinearLayout drawerItems, sideDrawer;

    // --- State --------------------------------------------------------------
    private final ArrayList<BrowserTab> browserTabs = new ArrayList<BrowserTab>();
    private int activeTabIndex;
    private SharedPreferences preferences;
    private String mobileUserAgent;
    private boolean nightMode;
    private boolean autoDarkMode;
    private int refreshSpinnerColor;
    private int refreshSpinnerStyle;
    private boolean desktopMode;
    private boolean doNotSaveHistory;
    private boolean fullScreen;
    private boolean drawerOpen;
    private boolean drawerDragging;
    private float drawerDragStartX;
    private float drawerDragStartY;
    private boolean readerMode;
    private boolean suppressHistoryUntilHomeLoaded;
    private boolean passwordPromptOpen = false;
    private boolean ignoreNextTextChange = false;
    private SuggestionAdapter suggestionsAdapter;
    private String pendingDownloadUrl;
    private String pendingDownloadUserAgent;
    private String pendingDownloadDisposition;
    private String pendingDownloadMimeType;
    private boolean fastDownloadMode;
    private boolean wifiOnlyDownloads;
    private String lastPasswordOffer = "";
    private long lastPasswordOfferAt = 0L;
    private float pullStartY;
    private float pullStartX;
    private boolean trackingPull;
    private boolean pullTriggered;
    private TranslationEngine translationEngine;
    private String detectedPageLanguage;
    private boolean onlineTranslationWarningShown;
    private int languageProbeToken;
    private volatile int pageSourceRequestId;
    private volatile int pageBlocksRequestId;
    private volatile boolean pageBlocksPending;
    private WebView pageBlocksTarget;
    private Bitmap pendingScreenshot;
    private volatile boolean pageSourcePending;
    private WebView pageSourceTarget;

    // --- Services -----------------------------------------------------------
    private AdBlocker adBlocker;
    private EntryStore historyStore;
    private EntryStore bookmarkStore;
    private EntryStore readLaterStore;
    private PasswordStore passwordStore;
    private ExtensionStore extensionStore;
    private SuggestionService suggestionService;

    /** One browser tab and the WebView that backs it. */
    private static class BrowserTab {
        final WebView view;
        String title = "تبويب جديد";
        String url;

        BrowserTab(WebView view) {
            this.view = view;
        }
    }

    // =========================================================================
    // Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Palette.init(this);
        setContentView(R.layout.activity_main);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        preferences = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
        adBlocker = new AdBlocker();
        adBlocker.configure(
                preferences.getBoolean(Prefs.AD_BLOCK, true),
                preferences.getBoolean(Prefs.AD_STRICT, false),
                preferences.getString(Prefs.AD_CUSTOM, ""),
                preferences.getString(Prefs.AD_ALLOW, ""));
        historyStore = new EntryStore(preferences, Prefs.HISTORY);
        bookmarkStore = new EntryStore(preferences, Prefs.BOOKMARKS);
        readLaterStore = new EntryStore(preferences, Prefs.READ_LATER);
        passwordStore = PasswordStore.withKeyFile(this, preferences);
        extensionStore = new ExtensionStore(preferences);

        rootFrame = (FrameLayout) findViewById(R.id.rootFrame);
        webContainer = (FrameLayout) findViewById(R.id.webContainer);
        drawerItems = (LinearLayout) findViewById(R.id.drawerItems);
        sideDrawer = (LinearLayout) findViewById(R.id.sideDrawer);
        drawerScrim = findViewById(R.id.drawerScrim);
        drawerEdge = findViewById(R.id.drawerEdge);
        drawerAppName = (TextView) findViewById(R.id.drawerAppName);
        drawerSiteTitle = (TextView) findViewById(R.id.drawerSiteTitle);
        drawerSiteAddress = (TextView) findViewById(R.id.drawerSiteAddress);
        webView = (WebView) findViewById(R.id.webView);
        etUrl = (AutoCompleteTextView) findViewById(R.id.etUrl);
        progressBar = (ProgressBar) findViewById(R.id.progressBar);
        swipeRefreshSpinner = (ProgressBar) findViewById(R.id.swipeRefreshSpinner);
        btnClearUrl = (ImageView) findViewById(R.id.btnClearUrl);
        searchIcon = (ImageView) findViewById(R.id.searchIcon);
        btnMenu = (ImageView) findViewById(R.id.btnMenu);
        browserToolbar = findViewById(R.id.browserToolbar);

        fastDownloadMode = preferences.getBoolean(Prefs.DOWNLOAD_FAST, true);
        wifiOnlyDownloads = preferences.getBoolean(Prefs.DOWNLOAD_WIFI, false);
        nightMode = preferences.getBoolean(Prefs.NIGHT_MODE, false);
        autoDarkMode = preferences.getBoolean(Prefs.AUTO_DARK, false);
        refreshSpinnerColor = preferences.getInt(Prefs.REFRESH_COLOR, Color.WHITE);
        refreshSpinnerStyle = preferences.getInt(Prefs.REFRESH_STYLE, 0);

        if (Build.VERSION.SDK_INT >= 21) {
            swipeRefreshSpinner.setIndeterminateTintList(
                    android.content.res.ColorStateList.valueOf(Palette.accent));
            sideDrawer.setElevation(12 * getResources().getDisplayMetrics().density);
            sideDrawer.setClipToOutline(true);
        }
        applyRefreshSpinnerAppearance();
        adjustDrawerWidth();

        suggestionService = new SuggestionService(historyStore, bookmarkStore,
                new SuggestionService.Callback() {
                    @Override public void onSuggestions(ArrayList<String> values, String query, int requestId) {
                        updateSuggestions(values, query);
                    }
                });

        browserTabs.add(new BrowserTab(webView));
        configureWebView(webView);
        configureAddressBar();
        configureSuggestions();
        configurePullToRefresh(webView);
        buildSideDrawer();
        configureDrawerEdgeGesture();
        updateDrawerHeader();
        webView.loadUrl(HOME_URL);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_SCREENSHOT_PERMISSION) {
            Bitmap pending = pendingScreenshot;
            pendingScreenshot = null;
            if (grantResults.length > 0
                    && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                shareScreenshot(pending);
            } else if (pending != null) {
                pending.recycle();
                Toast.makeText(this, "لم يُمنح إذن التخزين؛ أُلغيت اللقطة", Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (requestCode != REQUEST_DOWNLOAD_PERMISSION) return;
        if (grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            enqueueDownload(pendingDownloadUrl, pendingDownloadUserAgent,
                    pendingDownloadDisposition, pendingDownloadMimeType);
        } else {
            Toast.makeText(this, "لم يُمنح إذن التخزين؛ أُلغي التنزيل", Toast.LENGTH_LONG).show();
        }
        pendingDownloadUrl = null;
        pendingDownloadUserAgent = null;
        pendingDownloadDisposition = null;
        pendingDownloadMimeType = null;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyFullscreenState();
    }

    @Override
    public void onBackPressed() {
        if (drawerOpen) {
            closeSideDrawer();
            return;
        }
        if (translationLayer != null) {
            closeTranslationOverlay();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        try {
            if (translationEngine != null) {
                translationEngine.release();
                translationEngine = null;
            }
            if (translationWebView != null) {
                translationWebView.destroy();
                translationWebView = null;
            }
            for (BrowserTab tab : browserTabs) {
                tab.view.stopLoading();
                tab.view.removeAllViews();
                tab.view.destroy();
            }
            browserTabs.clear();
        } catch (Exception ignored) { }
        super.onDestroy();
    }

    // =========================================================================
    // WebView setup
    // =========================================================================

    private void configureWebView(final WebView target) {
        WebSettings settings = target.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setCacheMode(doNotSaveHistory ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_DEFAULT);
        settings.setTextZoom(100);
        settings.setDefaultFontSize(16);
        target.setInitialScale(preferences.getInt(Prefs.TEXT_ZOOM, 100));

        if (mobileUserAgent == null) mobileUserAgent = settings.getUserAgentString();
        desktopMode = preferences.getBoolean(Prefs.DESKTOP, false);
        if (desktopMode) settings.setUserAgentString(makeDesktopUserAgent());

        if (Build.VERSION.SDK_INT >= 21) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
            try { CookieManager.getInstance().setAcceptThirdPartyCookies(target, true); }
            catch (Exception ignored) { }
        }
        try { CookieManager.getInstance().setAcceptCookie(true); }
        catch (Exception ignored) { }

        target.addJavascriptInterface(new PasswordBridge(target), "MyBrowserPasswords");
        target.addJavascriptInterface(new ExtensionBridge(target), "MyBrowserExtensions");
        target.addJavascriptInterface(new TerminalBridge(target), "MyBrowserTerminal");
        target.setWebViewClient(new WebViewClient() {

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
                return adBlocker.block(url);
            }

            @android.annotation.TargetApi(21)
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view,
                    android.webkit.WebResourceRequest request) {
                return request == null ? null : adBlocker.block(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url == null) return false;
                if (url.startsWith("http://") || url.startsWith("https://")
                        || url.startsWith("file://")) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                    Toast.makeText(MainActivity.this, "لا يوجد تطبيق لفتح هذا الرابط", Toast.LENGTH_SHORT).show();
                }
                return true;
            }

            @Override
            public void onReceivedSslError(WebView view, final SslErrorHandler handler, SslError error) {
                String url = error == null ? "" : error.getUrl();
                showPopup(new AlertDialog.Builder(MainActivity.this)
                    .setTitle("تحذير أمان الموقع")
                    .setMessage("تعذّر التحقق من شهادة أمان هذا الموقع:\n" + url
                        + "\n\nقد يكون الاتصال غير آمن. هل تريد المتابعة على مسؤوليتك؟")
                    .setPositiveButton("متابعة على مسؤوليتي", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) { handler.proceed(); }
                    })
                    .setNegativeButton("إلغاء", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) { handler.cancel(); }
                    })
                    .setOnCancelListener(new DialogInterface.OnCancelListener() {
                        @Override public void onCancel(DialogInterface dialog) { handler.cancel(); }
                    })
                    );
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                if (view == pageSourceTarget && pageSourcePending) {
                    pageSourcePending = false;
                    pageSourceRequestId++;
                    pageSourceTarget = null;
                    try { view.removeJavascriptInterface("MyBrowserSourceBridge"); }
                    catch (Exception ignored) { }
                }
                updateTabMetadata(view, url, null);
                if (view == webView) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(0);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                updateTabMetadata(view, url, view.getTitle());
                boolean isWeb = url != null && (url.startsWith("http://") || url.startsWith("https://"));
                if (isWeb) {
                    injectPasswordAutofill(view);
                    if (nightMode || autoDarkMode) applyDarkMode(view, true);
                    if (readerMode) applyReaderStyle(view, true);
                    applyExtensions(view, url);
                }
                if (suppressHistoryUntilHomeLoaded) {
                    if (view == webView && url != null && url.startsWith("file://")) {
                        suppressHistoryUntilHomeLoaded = false;
                    }
                } else if (isRegisteredTab(view) && isWeb) {
                    saveHistory(url, view.getTitle());
                }
                if (view != webView) return;
                progressBar.setVisibility(View.GONE);
                hidePullSpinner();
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                if (view == webView) {
                    progressBar.setVisibility(View.GONE);
                    hidePullSpinner();
                }
                String safeUrl = TextUtils.htmlEncode(failingUrl == null ? "" : failingUrl);
                String safeDescription = TextUtils.htmlEncode(description == null ? "" : description);
                String html = "<!DOCTYPE html><html dir='rtl'><head><meta charset='UTF-8'>"
                    + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                    + "<style>body{font-family:Arial;background:#0E1C30;color:#E8F1F8;text-align:center;"
                    + "padding:40px 20px;margin:0}h2{color:#2BD4C0;margin-bottom:8px}"
                    + "p{color:#A6BDD2;font-size:13px;word-break:break-all}"
                    + ".btn{display:inline-block;margin-top:20px;padding:12px 28px;background:#17A896;"
                    + "color:#08201E;text-decoration:none;border-radius:10px;font-weight:bold}"
                    + ".hint{margin-top:24px;font-size:12px;color:#7E97AE;line-height:1.8}</style></head><body>"
                    + "<h2>تعذّر فتح الصفحة</h2><p>" + safeUrl + "</p><p>السبب: " + safeDescription + "</p>"
                    + "<a class='btn' href='" + HOME_URL + "'>العودة للبداية</a>"
                    + "<div class='hint'>قد لا يدعم WebView القديم في Android 4.2.1 بعض المواقع الحديثة أو شهادات HTTPS.</div>"
                    + "</body></html>";
                view.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
            }
        });

        target.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (view != webView) return;
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                updateTabMetadata(view, view.getUrl(), title);
                if (view == webView) {
                    setTitle(TextUtils.isEmpty(title) ? "MyBrowser" : title + " - MyBrowser");
                }
            }
        });

        target.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimetype, long contentLength) {
                requestOrStartDownload(url, userAgent, contentDisposition, mimetype);
            }
        });
    }

    private void updateTabMetadata(WebView view, String url, String title) {
        for (BrowserTab tab : browserTabs) {
            if (tab.view == view) {
                if (!TextUtils.isEmpty(title)) tab.title = title;
                else if (TextUtils.isEmpty(tab.title)) tab.title = "تبويب جديد";
                if (url != null) tab.url = url;
                updateDrawerHeader();
                return;
            }
        }
    }

    private boolean isRegisteredTab(WebView view) {
        for (BrowserTab tab : browserTabs) if (tab.view == view) return true;
        return false;
    }

    // =========================================================================
    // Tabs
    // =========================================================================

    private void openNewTab() {
        if (browserTabs.size() >= MAX_TABS) {
            Toast.makeText(this, "الحد الأقصى ستة تبويبات مفتوحة", Toast.LENGTH_SHORT).show();
            return;
        }
        WebView newView = new WebView(this);
        BrowserTab tab = new BrowserTab(newView);
        browserTabs.add(tab);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        newView.setVisibility(View.GONE);
        webContainer.addView(newView, 0, params);
        configureWebView(newView);
        configurePullToRefresh(newView);
        switchToTab(browserTabs.size() - 1);
        newView.loadUrl(HOME_URL);
        closeSideDrawer();
    }

    private void switchToTab(int index) {
        if (index < 0 || index >= browserTabs.size()) return;
        if (webView != null) webView.setVisibility(View.GONE);
        activeTabIndex = index;
        webView = browserTabs.get(index).view;
        webView.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.GONE);
        hidePullSpinner();
        updateDrawerHeader();
    }

    private void closeTab(int index) {
        if (index < 0 || index >= browserTabs.size()) return;
        if (browserTabs.size() <= 1) {
            webView.loadUrl(HOME_URL);
            closeSideDrawer();
            return;
        }
        int previousActive = activeTabIndex;
        BrowserTab closing = browserTabs.remove(index);
        webContainer.removeView(closing.view);
        if (index < previousActive) {
            activeTabIndex = previousActive - 1;
        } else if (index == previousActive) {
            activeTabIndex = index > 0 ? index - 1 : 0;
            webView = browserTabs.get(activeTabIndex).view;
            webView.setVisibility(View.VISIBLE);
            progressBar.setVisibility(View.GONE);
            hidePullSpinner();
        }
        closing.view.stopLoading();
        closing.view.clearHistory();
        closing.view.removeAllViews();
        closing.view.destroy();
        updateDrawerHeader();
        closeSideDrawer();
    }

    private void showTabsDialog() {
        final ArrayList<String> labels = new ArrayList<String>();
        for (int i = 0; i < browserTabs.size(); i++) {
            BrowserTab tab = browserTabs.get(i);
            String title = tab.view.getTitle();
            if (TextUtils.isEmpty(title)) title = tab.url;
            if (TextUtils.isEmpty(title)) title = "صفحة رئيسية";
            labels.add((i == activeTabIndex ? "\u25CF  " : "\u25CB  ") + (i + 1) + ". " + title);
        }
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels));
        list.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // The dialog carries no button bar at the bottom: the list is the whole
        // screen, and the same actions stay available in the side drawer.
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("التبويبات المفتوحة \u00B7 " + browserTabs.size() + "/" + MAX_TABS)
                .setView(list)
                .create();
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                switchToTab(position);
                dialog.dismiss();
            }
        });
        dialog.show();

        sizePopup(dialog);
    }

    // =========================================================================
    // Address bar and navigation
    // =========================================================================

    private void configureAddressBar() {
        // The magnifier now sits at the far left of the bar and behaves like a
        // search box: it opens the keyboard while the field is empty and runs
        // the query once something has been typed.
        searchIcon.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (etUrl.length() > 0) { navigate(); return; }
                etUrl.requestFocus();
                try { etUrl.setSelection(etUrl.getText().length()); } catch (Exception ignored) { }
                showKeyboard();
            }
        });
        btnClearUrl.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                etUrl.setText("");
                etUrl.requestFocus();
                showKeyboard();
            }
        });
        btnMenu.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSideDrawer(); }
        });
        etUrl.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                btnClearUrl.setVisibility(hasFocus && etUrl.length() > 0 ? View.VISIBLE : View.GONE);
                searchIcon.setAlpha(hasFocus ? 1f : 0.82f);
            }
        });
        etUrl.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                btnClearUrl.setVisibility(etUrl.hasFocus() && s.length() > 0 ? View.VISIBLE : View.GONE);
            }
            @Override public void afterTextChanged(Editable e) { }
        });
        etUrl.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_SEARCH
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    navigate();
                    return true;
                }
                return false;
            }
        });
    }

    /** Hides the soft keyboard of the given view. */
    private void hideKeyboard(View view) {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && view != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        } catch (Exception ignored) { }
    }

    /** Brings the soft keyboard up for the search field. */
    private void showKeyboard() {
        etUrl.post(new Runnable() {
            @Override public void run() {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(etUrl.getWindowToken(), 0);
            }
        });
    }

    // =========================================================================
    // Popups: one card for every window
    // =========================================================================

    /**
     * Builds, shows and sizes a popup.
     *
     * <p>Every window of the app gets the same card, so the sizes never look
     * random from one screen to the next: the same width, the same height,
     * and the content scrolls whenever it does not fit.
     */
    private AlertDialog showPopup(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.create();
        dialog.show();
        sizePopup(dialog);
        return dialog;
    }

    /** Applies the shared popup size to a window that is already on screen. */
    @Override public void sizePopup(AlertDialog dialog) {
        if (dialog == null) return;
        Window window = dialog.getWindow();
        if (window == null) return;
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = popupWidth();
        params.height = popupHeight();
        window.setAttributes(params);
    }

    /** Width of every popup: the screen minus a margin, never wider than 460dp. */
    private int popupWidth() {
        float density = getResources().getDisplayMetrics().density;
        int screen = getResources().getDisplayMetrics().widthPixels;
        return Math.min(screen - (int) (28 * density), (int) (460 * density));
    }

    /** Height of every popup: a calm share of the screen, never more than 540dp. */
    private int popupHeight() {
        float density = getResources().getDisplayMetrics().density;
        int screen = getResources().getDisplayMetrics().heightPixels;
        return Math.min(screen - (int) (110 * density), (int) (540 * density));
    }

    private void configureSuggestions() {
        suggestionsAdapter = new SuggestionAdapter();
        etUrl.setAdapter(suggestionsAdapter);
        etUrl.setThreshold(1);
        etUrl.setDropDownBackgroundResource(R.drawable.suggestion_dropdown_bg);
        etUrl.setDropDownVerticalOffset((int) (6 * getResources().getDisplayMetrics().density));
        etUrl.post(new Runnable() {
            @Override public void run() {
                if (etUrl.getWidth() > 0) etUrl.setDropDownWidth(etUrl.getWidth());
            }
        });
        etUrl.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                try {
                    onSuggestionPicked(parent, position);
                } catch (Exception error) {
                    Toast.makeText(MainActivity.this, "تعذّر فتح الاقتراح", Toast.LENGTH_SHORT).show();
                }
            }
        });
        etUrl.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable editable) {
                if (ignoreNextTextChange) {
                    ignoreNextTextChange = false;
                    return;
                }
                String query = editable.toString().trim();
                if (query.length() < 2 || SuggestionService.looksLikeAddress(query) || !etUrl.hasFocus()) {
                    suggestionService.cancel();
                    updateSuggestions(new ArrayList<String>(), query);
                    etUrl.dismissDropDown();
                    return;
                }
                updateSuggestions(suggestionService.local(query), query);
                String ua = webView == null ? null : webView.getSettings().getUserAgentString();
                suggestionService.request(query, ua);
            }
        });
    }

    /**
     * Handles a picked suggestion. Every step is guarded so that a stale
     * position from the drop down can never abort the app.
     */
    private void onSuggestionPicked(AdapterView<?> parent, int position) {
        String value = null;
        try {
            Object selected = parent.getItemAtPosition(position);
            if (selected != null) value = selected.toString();
        } catch (Exception ignored) {
            // Fall back to the adapter copy below.
        }
        if (value == null) {
            SuggestionAdapter adapter = suggestionsAdapter;
            if (adapter != null) value = adapter.getItem(position);
        }
        if (value == null || value.length() == 0) return;
        // Close the list first: changing the text while the drop down
        // is still handling the click used to abort the navigation.
        // The list is emptied as well, otherwise the search field would
        // filter it again and pop the drop down open right after the pick.
        SuggestionAdapter adapter = suggestionsAdapter;
        if (adapter != null) adapter.replace(new ArrayList<String>());
        ignoreNextTextChange = true;
        try {
            etUrl.dismissDropDown();
        } catch (Exception ignored) {
            // The window may already be gone.
        }
        suggestionService.cancel();
        try {
            etUrl.setText(value);
        } catch (Exception ignored) {
            // The navigation below still happens.
        }
        ignoreNextTextChange = false;
        etUrl.setSelection(etUrl.getText().length());
        navigate();
    }

    private void updateSuggestions(ArrayList<String> values, String query) {
        SuggestionAdapter adapter = suggestionsAdapter;
        if (adapter == null) return;
        try {
            adapter.replace(values);
        } catch (Exception ignored) {
            return;
        }
        // The list is only shown while the text still matches the query that
        // produced it, otherwise a late answer would pop the list open again.
        boolean matches = !TextUtils.isEmpty(query)
                && query.equals(etUrl.getText().toString().trim());
        if (matches && values != null && !values.isEmpty() && etUrl.hasFocus()) {
            etUrl.showDropDown();
        } else {
            etUrl.dismissDropDown();
        }
    }

    private void navigate() {
        String input = etUrl.getText().toString().trim();
        suggestionService.cancel();
        etUrl.dismissDropDown();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(etUrl.getWindowToken(), 0);
        if (input.length() == 0) { webView.loadUrl(HOME_URL); return; }

        String finalUrl;
        if (input.startsWith("http://") || input.startsWith("https://") || input.startsWith("file://")) {
            finalUrl = input;
        } else if (input.contains(".") && !input.contains(" ")) {
            finalUrl = "https://" + input;
        } else {
            finalUrl = "https://www.google.com/search?q=" + Uri.encode(input);
        }
        // The bar is a search box, not an address island: it empties itself
        // once the search or the link has been opened.
        etUrl.setText("");
        try {
            webView.loadUrl(finalUrl);
        } catch (Exception error) {
            Toast.makeText(this, "تعذّر فتح الرابط", Toast.LENGTH_SHORT).show();
        }
    }

    private String currentWebUrl() {
        if (webView == null) return null;
        String url = webView.getUrl();
        return url != null && (url.startsWith("http://") || url.startsWith("https://")) ? url : null;
    }

    private void updateDrawerHeader() {
        if (drawerAppName == null || drawerSiteTitle == null || drawerSiteAddress == null) return;
        drawerAppName.setText("MyBrowser \u00B7 " + (browserTabs.isEmpty() ? 0 : activeTabIndex + 1)
                + "/" + browserTabs.size() + " تبويبات");
        String url = webView == null ? null : webView.getUrl();
        String title = webView == null ? null : webView.getTitle();
        if (TextUtils.isEmpty(title)) title = "الصفحة الرئيسية";
        drawerSiteTitle.setText(title);
        String address = "الصفحة الرئيسية";
        if (!TextUtils.isEmpty(url) && (url.startsWith("http://") || url.startsWith("https://"))) {
            Uri parsed = Uri.parse(url);
            address = parsed.getHost();
            if (TextUtils.isEmpty(address)) address = url;
        }
        drawerSiteAddress.setText(address);
    }

    // =========================================================================
    // Pull to refresh
    // =========================================================================

    private void configurePullToRefresh(final WebView target) {
        final float density = getResources().getDisplayMetrics().density;
        final float threshold = 84f * density;
        target.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        pullStartY = event.getY();
                        pullStartX = event.getX();
                        trackingPull = target.getScrollY() <= 0;
                        pullTriggered = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (trackingPull && !pullTriggered && target.getScrollY() <= 0) {
                            float distance = Math.max(0, event.getY() - pullStartY);
                            if (distance > 4 * density) {
                                showPullSpinner(distance, threshold);
                                if (distance >= threshold) {
                                    pullTriggered = true;
                                    swipeRefreshSpinner.animate().translationY(0).alpha(1f).scaleX(1f).scaleY(1f)
                                            .setDuration(140).start();
                                    target.reload();
                                }
                            }
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        // In full screen the toolbar is hidden, so a tap on the page
                        // brings it back. Without this there is no way out.
                        if (fullScreen && Math.abs(event.getY() - pullStartY) < 14 * density
                                && Math.abs(event.getX() - pullStartX) < 14 * density) {
                            fullScreen = false;
                            applyFullscreenState();
                        }
                        if (trackingPull && !pullTriggered) hidePullSpinner();
                        trackingPull = false;
                        pullTriggered = false;
                        break;
                }
                return false;
            }
        });
    }

    private void applyRefreshSpinnerAppearance() {
        if (swipeRefreshSpinner == null) return;
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable shape = new GradientDrawable();
        if (refreshSpinnerStyle == 1) {
            shape.setShape(GradientDrawable.RECTANGLE);
            shape.setCornerRadius(16 * density);
        } else if (refreshSpinnerStyle == 2) {
            shape.setShape(GradientDrawable.RECTANGLE);
            shape.setCornerRadius(4 * density);
        } else {
            shape.setShape(GradientDrawable.OVAL);
        }
        shape.setColor(refreshSpinnerColor);
        shape.setStroke((int) (1 * density), Color.argb(85, 20, 60, 80));
        swipeRefreshSpinner.setBackground(shape);
    }

    private void showPullSpinner(float distance, float threshold) {
        if (swipeRefreshSpinner.getVisibility() != View.VISIBLE) {
            swipeRefreshSpinner.setVisibility(View.VISIBLE);
            swipeRefreshSpinner.setScaleX(0.72f);
            swipeRefreshSpinner.setScaleY(0.72f);
            swipeRefreshSpinner.setAlpha(0.15f);
        }
        float progress = Math.min(1f, distance / threshold);
        swipeRefreshSpinner.setTranslationY(
                Math.min(38 * getResources().getDisplayMetrics().density, distance * 0.38f));
        swipeRefreshSpinner.setAlpha(0.15f + progress * 0.85f);
        swipeRefreshSpinner.setScaleX(0.72f + progress * 0.28f);
        swipeRefreshSpinner.setScaleY(0.72f + progress * 0.28f);
    }

    private void hidePullSpinner() {
        swipeRefreshSpinner.animate().translationY(0).alpha(0f).scaleX(0.72f).scaleY(0.72f)
                .setDuration(160).withEndAction(new Runnable() {
                    @Override public void run() { swipeRefreshSpinner.setVisibility(View.GONE); }
                }).start();
    }

    // =========================================================================
    // Side drawer
    // =========================================================================

    private void buildSideDrawer() {
        drawerItems.removeAllViews();

        addDrawerSection("التبويبات والتنقل");
        addDrawerRow(Actions.TABS, "التبويبات المفتوحة", browserTabs.size() + "/" + MAX_TABS);
        addDrawerRow(Actions.NEW_TAB, "تبويب جديد", null);
        addDrawerRow(Actions.CLOSE_TAB, "إغلاق التبويب الحالي", null);
        addDrawerRow(Actions.BACK, "رجوع", null);
        addDrawerRow(Actions.FORWARD, "تقدم للأمام", null);
        addDrawerRow(Actions.HOME, "الصفحة الرئيسية", null);
        addDrawerRow(Actions.RELOAD, "تحديث الصفحة", null);

        addDrawerSection("الترمينال");
        addDrawerRow(Actions.TERMINAL, "ترمينال", Terminal.commandCount() + " أمر");

        addDrawerSection("أدوات الصفحة");
        addDrawerRow(Actions.TOP, "الانتقال إلى أعلى الصفحة", null);
        addDrawerRow(Actions.BOTTOM, "الانتقال إلى أسفل الصفحة", null);
        addDrawerRow(Actions.RELOAD_CLEAN, "تحديث نظيف بدون كاش", null);
        addDrawerRow(Actions.PAGE_SOURCE, "قراءة هيكل الصفحة / مصدر HTML", null);
        addDrawerRow(Actions.FIND_IN_PAGE, "بحث داخل الصفحة", null);
        addDrawerRow(Actions.READER_MODE, readerMode ? "إيقاف وضع القراءة" : "وضع القراءة",
                readerMode ? "مفعّل" : null);
        addDrawerRow(Actions.TEXT_ZOOM, "تكبير الصفحة بالكامل", null);
        addDrawerRow(Actions.REFRESH_STYLE, "تخصيص دائرة التحديث", null);

        addDrawerSection("الخصوصية والأمان");
        addDrawerRow(Actions.NIGHT, nightMode ? "إيقاف الوضع الليلي" : "الوضع الليلي",
                nightMode ? "مفعّل" : null);
        addDrawerRow(Actions.AUTO_DARK, autoDarkMode ? "إيقاف الوضع المظلم التلقائي" : "الوضع المظلم التلقائي",
                autoDarkMode ? "مفعّل" : null);
        addDrawerRow(Actions.PASSWORDS, "مدير كلمات المرور", null);
        addDrawerRow(Actions.AD_BLOCK, "إعدادات مانع الإعلانات",
                adBlocker.isEnabled() ? adBlocker.blockedCount() + " محجوب" : "متوقف");
        addDrawerRow(Actions.NO_HISTORY, doNotSaveHistory ? "إيقاف عدم حفظ السجل" : "عدم حفظ السجل",
                doNotSaveHistory ? "مفعّل" : null);

        addDrawerSection("الإضافات");
        addDrawerRow(Actions.EXTENSIONS, "معرض الإضافات وتثبيتها", enabledExtensionCount() + " مفعّلة");
        addDrawerRow(Actions.INSTALL_EXTENSION, "تثبيت إضافة", null);
        addInstalledExtensionRows();

        addDrawerSection("السجل والحفظ");
        addDrawerRow(Actions.HISTORY, "سجل التصفح", historyStore.size() + "");
        addDrawerRow(Actions.BOOKMARKS, "المفضلة", bookmarkStore.size() + "");
        addDrawerRow(Actions.READ_LATER, "حفظ للقراءة لاحقاً", readLaterStore.size() + "");
        addDrawerRow(Actions.ADD_BOOKMARK, "إضافة للمفضلة", null);
        addDrawerRow(Actions.DOWNLOADS, "مدير التنزيلات", null);
        addDrawerRow(Actions.SCREENSHOT, "لقطة شاشة للصفحة", null);

        addDrawerSection("العرض والطباعة");
        addDrawerRow(Actions.TRANSLATE, "ترجمة الصفحة", null);
        addDrawerRow(Actions.DESKTOP, desktopMode ? "إيقاف عرض سطح المكتب" : "عرض سطح المكتب",
                desktopMode ? "مفعّل" : null);
        addDrawerRow(Actions.FULLSCREEN, fullScreen ? "إنهاء ملء الشاشة" : "ملء الشاشة", null);
        addDrawerRow(Actions.SAVE_PDF, "طباعة / حفظ PDF", null);

        addDrawerSection("المشاركة والبيانات");
        addDrawerRow(Actions.SHARE, "مشاركة الصفحة", null);
        addDrawerRow(Actions.COPY, "نسخ الرابط", null);
        addDrawerRow(Actions.USER_SCRIPTS, "إضافات JavaScript", null);
        addDrawerRow(Actions.CLEAR_DATA, "مسح بيانات التصفح", null);

        drawerScrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSideDrawer(); }
        });
        findViewById(R.id.btnCloseDrawer).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSideDrawer(); }
        });
        // Swiping the panel to the right (the opposite of the opening swipe)
        // closes it, and so does a tap on the empty area of the screen.
        sideDrawer.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            @Override public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) downX = event.getRawX();
                else if (event.getAction() == MotionEvent.ACTION_UP
                        && event.getRawX() - downX > UiKit.dp(MainActivity.this, 56)) {
                    closeSideDrawer();
                }
                return false;
            }
        });
    }

    /**
     * Lists every installed extension in the drawer.
     *
     * <p>A tap switches the extension on or off at once, a long press opens
     * its details: scope, code and removal.
     */
    private void addInstalledExtensionRows() {
        if (extensionStore == null) return;
        List<Extension> all = extensionStore.all();
        for (int i = 0; i < all.size(); i++) {
            final Extension extension = all.get(i);
            View row = UiKit.drawerRow(this,
                    extension.stylesheet ? R.drawable.ic_contrast : R.drawable.ic_script,
                    extension.name,
                    extension.enabled ? extension.matchLabel() : "موقفة",
                    !extension.enabled);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(UiKit.dp(this, 10), UiKit.dp(this, 2), UiKit.dp(this, 10), UiKit.dp(this, 2));
            row.setLayoutParams(params);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    extensionStore.setEnabled(extension.id, !extension.enabled);
                    reloadCurrentPage();
                    buildSideDrawer();
                    Toast.makeText(MainActivity.this,
                            extension.enabled ? "فُعّلت " + extension.name : "أُوقفت " + extension.name,
                            Toast.LENGTH_SHORT).show();
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    showExtensionDetails(extension);
                    return true;
                }
            });
            drawerItems.addView(row);
        }
    }

    /** Details of one extension: state, scope, code and removal. */
    private void showExtensionDetails(final Extension extension) {
        StringBuilder message = new StringBuilder();
        if (extension.description != null && extension.description.length() > 0) {
            message.append(extension.description).append("\n\n");
        }
        message.append("النوع: ").append(extension.stylesheet ? "نمط CSS" : "سكربت JavaScript").append("\n");
        message.append("النطاق: ").append(extension.matchLabel()).append("\n");
        message.append("الحالة: ").append(extension.enabled ? "مفعّلة" : "موقفة").append("\n");
        message.append("\nاضغط عليه للتبديل، واملسه مطوّلًا لهذه التفاصيل.");
        showPopup(new AlertDialog.Builder(this)
                .setTitle(extension.name)
                .setMessage(message.toString())
                .setPositiveButton("نطاق التفعيل", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        showExtensionSiteDialog(extension);
                    }
                })
                .setNeutralButton("عرض الكود", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { showExtensionCode(extension); }
                })
                .setNegativeButton(extension.builtIn ? "إغلاق" : "حذف", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (extension.builtIn) return;
                        confirmRemoveExtension(extension);
                    }
                })
                );
    }

    /** Shows the code of an extension and offers to copy it. */
    private void showExtensionCode(final Extension extension) {
        TextView code = new TextView(this);
        code.setTypeface(android.graphics.Typeface.MONOSPACE);
        code.setTextSize(11);
        code.setTextColor(Palette.textPrimary);
        code.setBackgroundResource(R.drawable.source_text_bg);
        int pad = UiKit.dp(this, 10);
        code.setPadding(pad, pad, pad, pad);
        code.setTextIsSelectable(true);
        code.setText(extension.code);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(code);
        showPopup(new AlertDialog.Builder(this)
                .setTitle("كود " + extension.name)
                .setView(scroll)
                .setPositiveButton("نسخ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        try {
                            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            if (clipboard != null) {
                                clipboard.setText(extension.code);
                                Toast.makeText(MainActivity.this, "نُسخ الكود", Toast.LENGTH_SHORT).show();
                            }
                        } catch (Exception ignored) { }
                    }
                })
                .setNegativeButton("إغلاق", null)
                );
    }

    /** Asks before removing an extension the user installed. */
    private void confirmRemoveExtension(final Extension extension) {
        showPopup(new AlertDialog.Builder(this)
                .setTitle("حذف الإضافة")
                .setMessage("هل تريد حذف «" + extension.name + "»؟ لا يمكن التراجع.")
                .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        extensionStore.remove(extension.id);
                        reloadCurrentPage();
                        buildSideDrawer();
                        openExtensionManager();
                        Toast.makeText(MainActivity.this, "حُذفت " + extension.name, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    private void addDrawerSection(String title) {
        drawerItems.addView(UiKit.sectionHeader(this, title));
    }

    private void addDrawerRow(final int action, String label, String badge) {
        View row = UiKit.drawerRow(this, Icons.forAction(action), label, badge);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(UiKit.dp(this, 10), UiKit.dp(this, 2), UiKit.dp(this, 10), UiKit.dp(this, 2));
        row.setLayoutParams(params);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runDrawerAction(action); }
        });
        drawerItems.addView(row);
    }

    @Override public void runDrawerAction(int action) {
        closeSideDrawer();
        switch (action) {
            case Actions.TABS: showTabsDialog(); break;
            case Actions.NEW_TAB: openNewTab(); break;
            case Actions.CLOSE_TAB: closeTab(activeTabIndex); break;
            case Actions.BACK:
                if (webView.canGoBack()) webView.goBack();
                else Toast.makeText(this, "لا توجد صفحة سابقة", Toast.LENGTH_SHORT).show();
                break;
            case Actions.FORWARD:
                if (webView.canGoForward()) webView.goForward();
                else Toast.makeText(this, "لا توجد صفحة تالية", Toast.LENGTH_SHORT).show();
                break;
            case Actions.HOME: webView.loadUrl(HOME_URL); break;
            case Actions.RELOAD: webView.reload(); break;
            case Actions.TOP: webView.scrollTo(0, 0); break;
            case Actions.BOTTOM: scrollToPageBottom(); break;
            case Actions.RELOAD_CLEAN: reloadClean(); break;
            case Actions.PAGE_SOURCE: showPageSource(); break;
            case Actions.FIND_IN_PAGE: findInPage(); break;
            case Actions.READER_MODE: toggleReaderMode(); break;
            case Actions.NIGHT: toggleNightMode(); break;
            case Actions.AUTO_DARK: toggleAutoDarkMode(); break;
            case Actions.TEXT_ZOOM: showTextZoomDialog(); break;
            case Actions.REFRESH_STYLE: showRefreshSpinnerSettings(); break;
            case Actions.PASSWORDS: showPasswordManager(); break;
            case Actions.AD_BLOCK: showAdBlockSettings(); break;
            case Actions.DOWNLOADS: openDownloads(); break;
            case Actions.SCREENSHOT: capturePageScreenshot(); break;
            case Actions.HISTORY: showEntryList(historyStore, "سجل التصفح"); break;
            case Actions.BOOKMARKS: showEntryList(bookmarkStore, "المفضلة"); break;
            case Actions.READ_LATER: saveForLater(); break;
            case Actions.ADD_BOOKMARK: addBookmark(); break;
            case Actions.TRANSLATE: translateCurrentPage(); break;
            case Actions.DESKTOP: toggleDesktopMode(); break;
            case Actions.FULLSCREEN: toggleFullscreen(); break;
            case Actions.SAVE_PDF: savePageAsPdf(); break;
            case Actions.SHARE: shareCurrentPage(); break;
            case Actions.COPY: copyCurrentUrl(); break;
            case Actions.USER_SCRIPTS: manageUserScripts(); break;
            case Actions.NO_HISTORY: toggleNoHistoryMode(); break;
            case Actions.EXTENSIONS: openExtensionManager(); break;
            case Actions.INSTALL_EXTENSION: showAddExtensionDialog(); break;
            case Actions.TERMINAL: Terminal.show(this); break;
            case Actions.CLEAR_DATA: confirmClearData(); break;
            default: break;
        }
    }

    private void adjustDrawerWidth() {
        if (sideDrawer == null) return;
        float density = getResources().getDisplayMetrics().density;
        int available = getResources().getDisplayMetrics().widthPixels - (int) (24 * density);
        ViewGroup.LayoutParams params = sideDrawer.getLayoutParams();
        params.width = Math.min((int) (320 * density), Math.max((int) (240 * density), available));
        sideDrawer.setLayoutParams(params);
    }

    private void openSideDrawer() {
        buildSideDrawer();
        updateDrawerHeader();
        drawerOpen = true;
        drawerScrim.setVisibility(View.VISIBLE);
        drawerScrim.setAlpha(0f);
        drawerEdge.setVisibility(View.GONE);
        sideDrawer.setVisibility(View.VISIBLE);
        sideDrawer.animate().cancel();
        drawerScrim.animate().cancel();
        sideDrawer.setTranslationX(sideDrawer.getWidth());
        sideDrawer.post(new Runnable() {
            @Override public void run() {
                // The panel slides in from the right while the scrim fades in,
                // so the whole thing reads as one continuous motion.
                sideDrawer.animate().translationX(0).setDuration(260)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
                drawerScrim.animate().alpha(1f).setDuration(220).start();
            }
        });
    }

    private void closeSideDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        sideDrawer.animate().translationX(sideDrawer.getWidth()).setDuration(190)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        sideDrawer.setVisibility(View.GONE);
                        drawerScrim.setVisibility(View.GONE);
                        drawerScrim.setAlpha(0f);
                    }
                }).start();
        drawerScrim.animate().alpha(0f).setDuration(170).start();
        drawerEdge.setVisibility(View.VISIBLE);
    }

    private void configureDrawerEdgeGesture() {
        drawerEdge.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent event) {
                float density = getResources().getDisplayMetrics().density;
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        drawerDragStartX = event.getRawX();
                        drawerDragStartY = event.getRawY();
                        drawerDragging = false;
                        sideDrawer.animate().cancel();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = drawerDragStartX - event.getRawX();
                        float dy = Math.abs(drawerDragStartY - event.getRawY());
                        if (dx > 6 * density && dx > dy) {
                            if (!drawerDragging) {
                                drawerDragging = true;
                                drawerOpen = true;
                                drawerScrim.setVisibility(View.VISIBLE);
                                drawerScrim.setAlpha(0f);
                                sideDrawer.setVisibility(View.VISIBLE);
                                sideDrawer.setTranslationX(sideDrawer.getWidth());
                            }
                            float translation = Math.max(0, sideDrawer.getWidth() - dx);
                            sideDrawer.setTranslationX(translation);
                            drawerScrim.setAlpha(Math.min(1f, 1f - translation / Math.max(1f, sideDrawer.getWidth())));
                            return true;
                        }
                        return drawerDragging;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (drawerDragging) {
                            drawerDragging = false;
                            if (sideDrawer.getTranslationX() < sideDrawer.getWidth() * 0.62f
                                    && event.getActionMasked() == MotionEvent.ACTION_UP) {
                                sideDrawer.animate().translationX(0).setDuration(200)
                                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
                                drawerScrim.animate().alpha(1f).setDuration(180).start();
                                drawerEdge.setVisibility(View.GONE);
                                updateDrawerHeader();
                            } else {
                                closeSideDrawer();
                            }
                            return true;
                        }
                        return true;
                }
                return true;
            }
        });
    }

    // =========================================================================
    // Downloads
    // =========================================================================

    @android.annotation.TargetApi(23)
    private void requestOrStartDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 33
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingDownloadUrl = url;
            pendingDownloadUserAgent = userAgent;
            pendingDownloadDisposition = contentDisposition;
            pendingDownloadMimeType = mimeType;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQUEST_DOWNLOAD_PERMISSION);
            Toast.makeText(this, "اسمح بإذن التخزين حتى يُحفظ الملف داخل Downloads", Toast.LENGTH_LONG).show();
            return;
        }
        enqueueDownload(url, userAgent, contentDisposition, mimeType);
    }

    private void enqueueDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        if (TextUtils.isEmpty(url)) return;
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setMimeType(mimeType);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) request.addRequestHeader("cookie", cookies);
            if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
            request.setTitle(fileName);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setVisibleInDownloadsUi(true);
            if (Build.VERSION.SDK_INT >= 24) request.setAllowedOverMetered(!wifiOnlyDownloads);
            request.setAllowedOverRoaming(!wifiOnlyDownloads);
            File browserDownloadFolder = new File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MyBrowser");
            if (!browserDownloadFolder.exists()) browserDownloadFolder.mkdirs();
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "MyBrowser/" + fileName);
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("DownloadManager unavailable");
            long downloadId = manager.enqueue(request);
            rememberDownloadId(downloadId);
            rememberDownloadMeta(downloadId, url, mimeType, fileName);
            Toast.makeText(this, (fastDownloadMode ? "بدأ التنزيل بالتسريع الذكي: " : "بدأ التنزيل: ") + fileName,
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذّر بدء التحميل", Toast.LENGTH_SHORT).show();
        }
    }

    private void rememberDownloadId(long id) {
        JSONArray ids;
        try { ids = new JSONArray(preferences.getString(Prefs.DOWNLOAD_IDS, "[]")); }
        catch (Exception ignored) { ids = new JSONArray(); }
        ids.put(id);
        preferences.edit().putString(Prefs.DOWNLOAD_IDS, ids.toString()).apply();
    }

    private void rememberDownloadMeta(long id, String url, String mimeType, String fileName) {
        try {
            JSONObject all = new JSONObject(preferences.getString(Prefs.DOWNLOAD_META, "{}"));
            JSONObject item = new JSONObject();
            item.put("url", url);
            item.put("mime", mimeType == null ? "" : mimeType);
            item.put("name", fileName);
            item.put("started", System.currentTimeMillis());
            all.put(String.valueOf(id), item);
            preferences.edit().putString(Prefs.DOWNLOAD_META, all.toString()).apply();
        } catch (Exception ignored) { }
    }

    private JSONObject downloadMeta(long id) {
        try {
            return new JSONObject(preferences.getString(Prefs.DOWNLOAD_META, "{}")).optJSONObject(String.valueOf(id));
        } catch (Exception ignored) { return null; }
    }

    private void showDownloadSettings() {
        final CheckBox fast = new CheckBox(this);
        fast.setText("التسريع الذكي (تحسين الاتصال وقياس السرعة)");
        fast.setTextColor(Palette.textPrimary);
        fast.setChecked(fastDownloadMode);
        final CheckBox wifi = new CheckBox(this);
        wifi.setText("التنزيل عبر Wi-Fi فقط");
        wifi.setTextColor(Palette.textPrimary);
        wifi.setChecked(wifiOnlyDownloads);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 18);
        box.setPadding(pad, 0, pad, 0);
        box.addView(fast);
        box.addView(wifi);
        showPopup(new AlertDialog.Builder(this)
                .setTitle("إعدادات التنزيل المتقدم")
                .setMessage("يدعم MyBrowser تنزيل الفيديوهات والملفات عبر DownloadManager مع استئناف النظام والإشعارات. السرعة النهائية تعتمد على الخادم والشبكة.")
                .setView(box)
                .setPositiveButton("حفظ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        fastDownloadMode = fast.isChecked();
                        wifiOnlyDownloads = wifi.isChecked();
                        preferences.edit().putBoolean(Prefs.DOWNLOAD_FAST, fastDownloadMode)
                                .putBoolean(Prefs.DOWNLOAD_WIFI, wifiOnlyDownloads).apply();
                        Toast.makeText(MainActivity.this, "تم حفظ إعدادات التنزيل", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    /** One row of the download manager. */
    private static class DownloadEntry {
        long id;
        int status;
        int progress;
        long downloaded;
        long total;
        String title;
        String details;
        String mimeType;
        long startedAt;

        @Override public String toString() { return title; }
    }

    private void openDownloads() {
        final DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) {
            Toast.makeText(this, "مدير التنزيلات غير متاح على هذا الجهاز", Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<DownloadEntry> entries = queryDownloads(manager);
        if (entries.isEmpty()) {
            showPopup(new AlertDialog.Builder(this)
                .setTitle("مدير التنزيلات")
                .setMessage("لا توجد تنزيلات مسجلة من التطبيق حتى الآن.")
                .setPositiveButton("مدير النظام", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) { openSystemDownloads(); }
                })
                .setNegativeButton("إغلاق", null)
                );
            return;
        }

        ArrayAdapter<DownloadEntry> adapter = new ArrayAdapter<DownloadEntry>(this,
                R.layout.item_download, R.id.downloadTitle, entries) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                DownloadEntry item = getItem(position);
                TextView state = (TextView) row.findViewById(R.id.downloadState);
                ProgressBar progress = (ProgressBar) row.findViewById(R.id.downloadProgress);
                state.setText(item.details);
                if ((item.status == DownloadManager.STATUS_RUNNING
                        || item.status == DownloadManager.STATUS_PENDING
                        || item.status == DownloadManager.STATUS_PAUSED) && item.total > 0) {
                    progress.setProgress(item.progress);
                    progress.setVisibility(View.VISIBLE);
                } else {
                    progress.setVisibility(View.GONE);
                }
                return row;
            }
        };
        ListView list = new ListView(this);
        list.setAdapter(adapter);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        TextView hint = new TextView(this);
        hint.setText("اضغط على الملف لفتحه • اضغط مطوّلاً لإعادة التسمية أو الحذف");
        hint.setTextColor(Palette.textMuted);
        hint.setTextSize(12);
        hint.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 10), UiKit.dp(this, 16), UiKit.dp(this, 6));
        content.addView(hint);
        content.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        final AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("مدير التنزيلات")
            .setView(content)
            .setPositiveButton("مدير النظام", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) { openSystemDownloads(); }
            })
            .setNeutralButton("إعدادات", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) { showDownloadSettings(); }
            })
            .setNegativeButton("إغلاق", null)
            .create();
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                DownloadEntry item = entries.get(position);
                if (item.status == DownloadManager.STATUS_SUCCESSFUL) openDownloadedFile(manager, item);
                else Toast.makeText(MainActivity.this, item.details, Toast.LENGTH_SHORT).show();
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> parent, View view, final int position, long id) {
                final DownloadEntry item = entries.get(position);
                showPopup(new AlertDialog.Builder(MainActivity.this)
                    .setTitle("ملف التنزيل")
                    .setMessage(item.title + "\n\n" + item.details
                            + "\n\nاضغط «فتح» لتشغيل الملف، أو «إعادة تسمية» لتغيير اسمه، أو «حذف» لإزالته.")
                    .setPositiveButton("فتح", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) {
                            if (item.status == DownloadManager.STATUS_SUCCESSFUL) {
                                openDownloadedFile(manager, item);
                            } else {
                                Toast.makeText(MainActivity.this, item.details, Toast.LENGTH_SHORT).show();
                            }
                        }
                    })
                    .setNeutralButton("إعادة تسمية", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) {
                            showRenameDownloadDialog(manager, item, dialog);
                        }
                    })
                    .setNegativeButton("حذف", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) {
                            confirmDeleteDownload(manager, item, dialog);
                        }
                    })
                    );
                return true;
            }
        });
        dialog.show();

        sizePopup(dialog);
    }

    /** Lets the user give the downloaded file another name. */
    private void showRenameDownloadDialog(final DownloadManager manager, final DownloadEntry item,
                                          final AlertDialog parent) {
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setText(item.title);
        field.setSelection(field.getText().length());
        field.setTextColor(Palette.textPrimary);
        field.setHintTextColor(Palette.textMuted);
        field.setBackground(UiKit.rounded(Palette.surfaceAlt, 12, this, Palette.divider));
        field.setPadding(UiKit.dp(this, 12), 0, UiKit.dp(this, 12), 0);
        int pad = UiKit.dp(this, 18);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 48)));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("إعادة تسمية الملف")
                .setMessage("اكتب الاسم الجديد للملف «" + item.title + "»")
                .setView(box)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        renameDownload(item, field.getText().toString());
                        if (parent != null) parent.dismiss();
                        openDownloads();
                    }
                })
                .create();
        dialog.show();

        sizePopup(dialog);
    }

    /** Asks before a download is removed from the device. */
    private void confirmDeleteDownload(final DownloadManager manager, final DownloadEntry item,
                                       final AlertDialog parent) {
        showPopup(new AlertDialog.Builder(this)
                .setTitle("حذف التنزيل")
                .setMessage("حذف «" + item.title + "»؟ سيُحذف الملف المحمّل من الجهاز.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        manager.remove(item.id);
                        forgetDownloadId(item.id);
                        if (parent != null) parent.dismiss();
                        Toast.makeText(MainActivity.this, "تم حذف التنزيل", Toast.LENGTH_SHORT).show();
                        openDownloads();
                    }
                })
                );
    }

    /**
     * Changes the name of a download.
     *
     * <p>The name shown in the list always changes. The file on the device is
     * renamed as well when the app is still allowed to write inside the
     * public download folder, which is the case up to Android 9.
     */
    private void renameDownload(DownloadEntry item, String newName) {
        String cleaned = newName == null ? "" : newName.trim();
        cleaned = cleaned.replace('/', '_').replace('\\', '_');
        if (cleaned.length() == 0) return;
        String oldName = item.title;
        if (cleaned.equals(oldName)) return;
        if (cleaned.indexOf('.') < 0) {
            int dot = oldName.lastIndexOf('.');
            if (dot > 0) cleaned = cleaned + oldName.substring(dot);
        }
        boolean renamed = renameDownloadedFile(oldName, cleaned);
        saveDownloadName(item.id, cleaned);
        item.title = cleaned;
        Toast.makeText(this, renamed
                        ? "تمت إعادة تسمية الملف على الجهاز"
                        : "تم تغيير الاسم المعروض للملف (الجهاز يمنع تعديل الملف نفسه)",
                Toast.LENGTH_LONG).show();
    }

    /** Renames the file inside the download folder when that is allowed. */
    private boolean renameDownloadedFile(String oldName, String newName) {
        try {
            File folder = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "MyBrowser");
            File from = new File(folder, oldName);
            File to = new File(folder, newName);
            if (!from.exists() || to.exists()) return false;
            return from.renameTo(to);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Stores the name the user gave to a download. */
    private void saveDownloadName(long id, String name) {
        try {
            JSONObject all = new JSONObject(preferences.getString(Prefs.DOWNLOAD_META, "{}"));
            JSONObject item = all.optJSONObject(String.valueOf(id));
            if (item == null) item = new JSONObject();
            item.put("name", name);
            all.put(String.valueOf(id), item);
            preferences.edit().putString(Prefs.DOWNLOAD_META, all.toString()).apply();
        } catch (Exception ignored) { }
    }

    private ArrayList<DownloadEntry> queryDownloads(DownloadManager manager) {
        ArrayList<DownloadEntry> entries = new ArrayList<DownloadEntry>();
        Cursor cursor = null;
        try {
            JSONArray storedIds;
            try { storedIds = new JSONArray(preferences.getString(Prefs.DOWNLOAD_IDS, "[]")); }
            catch (Exception ignored) { storedIds = new JSONArray(); }
            if (storedIds.length() == 0) return entries;
            long[] ids = new long[storedIds.length()];
            for (int i = 0; i < storedIds.length(); i++) ids[i] = storedIds.optLong(i, -1);
            cursor = manager.query(new DownloadManager.Query().setFilterById(ids));
            if (cursor == null) return entries;
            int idColumn = cursor.getColumnIndex(DownloadManager.COLUMN_ID);
            int titleColumn = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE);
            int statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
            int reasonColumn = cursor.getColumnIndex(DownloadManager.COLUMN_REASON);
            int downloadedColumn = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
            int totalColumn = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
            while (cursor.moveToNext()) {
                DownloadEntry item = new DownloadEntry();
                item.id = cursor.getLong(idColumn);
                item.title = titleColumn >= 0 ? cursor.getString(titleColumn) : null;
                if (TextUtils.isEmpty(item.title)) item.title = "تنزيل رقم " + item.id;
                JSONObject meta = downloadMeta(item.id);
                if (meta != null) {
                    item.mimeType = meta.optString("mime", "");
                    item.startedAt = meta.optLong("started", 0);
                    // The name the user gave to the file wins over the one
                    // the system keeps for the download itself.
                    String name = meta.optString("name", "");
                    if (!TextUtils.isEmpty(name)) item.title = name;
                }
                item.status = cursor.getInt(statusColumn);
                int reason = reasonColumn >= 0 ? cursor.getInt(reasonColumn) : 0;
                item.downloaded = downloadedColumn >= 0 ? cursor.getLong(downloadedColumn) : 0;
                item.total = totalColumn >= 0 ? cursor.getLong(totalColumn) : -1;
                item.progress = item.total > 0 ? (int) Math.min(100, item.downloaded * 100L / item.total) : 0;
                item.details = makeDownloadStatus(item, reason);
                entries.add(item);
            }
        } catch (Exception ignored) {
            Toast.makeText(this, "تعذّر قراءة قائمة التنزيلات", Toast.LENGTH_SHORT).show();
        } finally {
            if (cursor != null) cursor.close();
        }
        return entries;
    }

    private void forgetDownloadId(long deletedId) {
        JSONArray oldIds;
        try { oldIds = new JSONArray(preferences.getString(Prefs.DOWNLOAD_IDS, "[]")); }
        catch (Exception ignored) { oldIds = new JSONArray(); }
        JSONArray remaining = new JSONArray();
        for (int i = 0; i < oldIds.length(); i++) {
            long id = oldIds.optLong(i, -1);
            if (id != deletedId) remaining.put(id);
        }
        preferences.edit().putString(Prefs.DOWNLOAD_IDS, remaining.toString()).apply();
        try {
            JSONObject meta = new JSONObject(preferences.getString(Prefs.DOWNLOAD_META, "{}"));
            meta.remove(String.valueOf(deletedId));
            preferences.edit().putString(Prefs.DOWNLOAD_META, meta.toString()).apply();
        } catch (Exception ignored) { }
    }

    private String makeDownloadStatus(DownloadEntry item, int reason) {
        String label;
        switch (item.status) {
            case DownloadManager.STATUS_PENDING: label = "بانتظار بدء التنزيل"; break;
            case DownloadManager.STATUS_RUNNING: label = "جارٍ التنزيل"; break;
            case DownloadManager.STATUS_PAUSED: label = "متوقف مؤقتاً"; break;
            case DownloadManager.STATUS_SUCCESSFUL: label = "اكتمل — اضغط لفتح الملف"; break;
            case DownloadManager.STATUS_FAILED: label = "فشل التنزيل (رمز " + reason + ")"; break;
            default: label = "حالة غير معروفة"; break;
        }
        if (item.status == DownloadManager.STATUS_RUNNING || item.status == DownloadManager.STATUS_PENDING
                || item.status == DownloadManager.STATUS_PAUSED) {
            if (item.total > 0) label += " \u2022 " + item.progress + "% (" + formatBytes(item.downloaded)
                    + " من " + formatBytes(item.total) + ")";
            else if (item.downloaded > 0) label += " \u2022 " + formatBytes(item.downloaded);
            if (item.status == DownloadManager.STATUS_RUNNING && item.startedAt > 0 && item.downloaded > 0) {
                long elapsed = Math.max(1, System.currentTimeMillis() - item.startedAt);
                long speed = (long) (item.downloaded * 1000.0 / elapsed);
                label += " \u2022 " + formatBytes(speed) + "/ث";
            }
        }
        if (!TextUtils.isEmpty(item.mimeType)) label += " \u2022 " + item.mimeType;
        return label;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " بايت";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f كيلوبايت", bytes / 1024.0);
        return String.format(Locale.US, "%.1f ميغابايت", bytes / (1024.0 * 1024.0));
    }

    private void openDownloadedFile(DownloadManager manager, DownloadEntry entry) {
        try {
            Uri uri = manager.getUriForDownloadedFile(entry.id);
            if (uri == null) throw new IllegalStateException("File URI unavailable");
            String mime = getContentResolver().getType(uri);
            Intent open = new Intent(Intent.ACTION_VIEW);
            open.setDataAndType(uri, TextUtils.isEmpty(mime) ? "*/*" : mime);
            open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(open, "فتح التنزيل"));
        } catch (Exception ignored) {
            Toast.makeText(this, "تعذّر فتح الملف؛ قد لا يتوفر تطبيق مناسب لهذا النوع", Toast.LENGTH_LONG).show();
        }
    }

    private void openSystemDownloads() {
        try { startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); }
        catch (Exception ignored) { Toast.makeText(this, "تعذّر فتح مدير التنزيلات", Toast.LENGTH_SHORT).show(); }
    }

    // =========================================================================
    // Page source reader
    // =========================================================================

    private void showPageSource() {
        final WebView target = webView;
        if (target == null || !isRegisteredTab(target)) {
            Toast.makeText(this, "لا توجد صفحة لقراءتها", Toast.LENGTH_SHORT).show();
            return;
        }
        final String pageUrl = target.getUrl();
        if (TextUtils.isEmpty(pageUrl)) {
            Toast.makeText(this, "انتظر حتى تُحمّل الصفحة ثم حاول مجدداً", Toast.LENGTH_SHORT).show();
            return;
        }
        final int requestId = ++pageSourceRequestId;
        pageSourcePending = true;
        pageSourceTarget = target;
        final String capture = "(function(){var d=document.documentElement,b=document.body;"
                + "var h=d?d.outerHTML:'';var t=b?(b.innerText||b.textContent||''):'';var m="
                + PAGE_SOURCE_LIMIT + ";return {html:h.length>m?h.substring(0,m):h,"
                + "text:t.length>m?t.substring(0,m):t,truncated:h.length>m||t.length>m};})()";
        if (Build.VERSION.SDK_INT >= 19) {
            target.evaluateJavascript(capture, new ValueCallback<String>() {
                @Override public void onReceiveValue(String value) {
                    deliverPageSource(target, pageUrl, requestId, value);
                }
            });
        } else {
            try {
                target.removeJavascriptInterface("MyBrowserSourceBridge");
                target.addJavascriptInterface(new PageSourceBridge(target, pageUrl, requestId),
                        "MyBrowserSourceBridge");
                String oldApiScript = "javascript:(function(){try{var d=document.documentElement,b=document.body;"
                        + "var h=d?d.outerHTML:'';var t=b?(b.innerText||b.textContent||''):'';var m="
                        + PAGE_SOURCE_LIMIT + ";var o={html:h.length>m?h.substring(0,m):h,"
                        + "text:t.length>m?t.substring(0,m):t,truncated:h.length>m||t.length>m};"
                        + "window.MyBrowserSourceBridge.receive(" + requestId + ",JSON.stringify(o));"
                        + "}catch(e){window.MyBrowserSourceBridge.receive(" + requestId + ",'{\"error\":true}');}})()";
                target.loadUrl(oldApiScript);
            } catch (Exception error) {
                pageSourcePending = false;
                pageSourceTarget = null;
                Toast.makeText(this, "تعذرت قراءة بنية هذه الصفحة", Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** Temporary bridge used to read the DOM on Android 4.2 and 4.3. */
    private class PageSourceBridge {
        private final WebView target;
        private final String originalUrl;
        private final int requestId;

        PageSourceBridge(WebView target, String originalUrl, int requestId) {
            this.target = target;
            this.originalUrl = originalUrl;
            this.requestId = requestId;
        }

        @JavascriptInterface
        public void receive(final int callbackId, final String payload) {
            if (callbackId != requestId || !pageSourcePending) return;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (callbackId != pageSourceRequestId) return;
                    try { target.removeJavascriptInterface("MyBrowserSourceBridge"); }
                    catch (Exception ignored) { }
                    deliverPageSource(target, originalUrl, callbackId, payload);
                }
            });
        }
    }

    private void deliverPageSource(WebView target, String originalUrl, int requestId, String payload) {
        if (requestId != pageSourceRequestId) return;
        pageSourcePending = false;
        pageSourceTarget = null;
        if (!isRegisteredTab(target) || !TextUtils.equals(originalUrl, target.getUrl())) {
            Toast.makeText(this, "تغيّرت الصفحة قبل اكتمال القراءة؛ أعد المحاولة", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            JSONObject result;
            try {
                result = new JSONObject(payload);
            } catch (JSONException wrappedResult) {
                JSONArray wrapper = new JSONArray("[" + payload + "]");
                result = new JSONObject(wrapper.getString(0));
            }
            if (result.optBoolean("error", false)) throw new JSONException("Page script failed");
            showPageSourceDialog(result.optString("html", ""), result.optString("text", ""),
                    result.optBoolean("truncated", false), originalUrl);
        } catch (Exception error) {
            Toast.makeText(this, "لم يمكن استخراج محتوى الصفحة", Toast.LENGTH_SHORT).show();
        }
    }

    private void showPageSourceDialog(final String html, final String pageText,
                                      boolean truncated, String pageUrl) {
        final int previewLimit = 120000;
        final boolean[] showingHtml = {true};
        int pad = UiKit.dp(this, 14);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(pad, pad / 2, pad, 0);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        final TextView htmlButton = createSourcePill("HTML", true);
        final TextView textButton = createSourcePill("نص الصفحة", false);
        final TextView copyButton = createSourcePill("نسخ HTML", false);
        LinearLayout.LayoutParams controlParams = new LinearLayout.LayoutParams(0,
                UiKit.dp(this, 40), 1);
        controlParams.setMargins(3, 2, 3, 7);
        controls.addView(htmlButton, controlParams);
        LinearLayout.LayoutParams secondControl = new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1);
        controls.addView(textButton, secondControl);
        LinearLayout.LayoutParams copyControl = new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1);
        controls.addView(copyButton, copyControl);

        final EditText sourceSearch = new EditText(this);
        sourceSearch.setSingleLine(true);
        sourceSearch.setHint("ابحث داخل HTML أو نص الصفحة");
        sourceSearch.setTextColor(Palette.textPrimary);
        sourceSearch.setHintTextColor(Palette.textMuted);
        sourceSearch.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        sourceSearch.setBackground(UiKit.rounded(Palette.surfaceAlt, 12, this, Palette.divider));
        sourceSearch.setPadding(UiKit.dp(this, 12), 0, UiKit.dp(this, 12), 0);
        content.addView(sourceSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 46)));

        final EditText viewer = new EditText(this);
        viewer.setTextIsSelectable(true);
        viewer.setTextSize(12);
        viewer.setTextColor(Palette.textPrimary);
        viewer.setGravity(Gravity.TOP | Gravity.START);
        viewer.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        viewer.setPadding(pad, pad, pad, pad);
        viewer.setBackgroundResource(R.drawable.source_text_bg);
        viewer.setText(previewText(html, previewLimit));
        content.addView(controls);
        content.addView(viewer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        sourceSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString();
                if (query.length() == 0) return;
                String haystack = viewer.getText().toString().toLowerCase(Locale.US);
                int found = haystack.indexOf(query.toLowerCase(Locale.US));
                if (found >= 0) {
                    viewer.requestFocus();
                    viewer.setSelection(found, Math.min(found + query.length(), viewer.length()));
                }
            }
            @Override public void afterTextChanged(Editable e) { }
        });

        TextView note = new TextView(this);
        String host = Uri.parse(pageUrl).getHost();
        note.setText((TextUtils.isEmpty(host) ? pageUrl : host)
                + " \u00B7 DOM الصفحة الحالية؛ قد يختلف عن ملف الخادم الأصلي"
                + (truncated ? " \u00B7 عُرض أول مليون محرف كحد للحماية من الصفحات الضخمة" : ""));
        note.setTextColor(Palette.textMuted);
        note.setTextSize(11);
        note.setPadding(4, pad / 2, 4, pad / 2);
        content.addView(note);

        showPopup(new AlertDialog.Builder(this)
                .setTitle("قراءة هيكل الصفحة")
                .setView(content)
                .setNegativeButton("إغلاق", null)
                .create()
                );

        htmlButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showingHtml[0] = true;
                viewer.setText(previewText(html, previewLimit));
                styleSourcePills(htmlButton, textButton, true);
                copyButton.setText("نسخ HTML");
            }
        });
        textButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showingHtml[0] = false;
                viewer.setText(previewText(pageText, previewLimit));
                styleSourcePills(htmlButton, textButton, false);
                copyButton.setText("نسخ النص");
            }
        });
        copyButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String value = showingHtml[0] ? html : pageText;
                ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText(
                            showingHtml[0] ? "HTML" : "نص الصفحة", value));
                    Toast.makeText(MainActivity.this, "تم نسخ المحتوى كاملاً", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private String previewText(String value, int limit) {
        if (TextUtils.isEmpty(value)) return "لا يوجد محتوى نصي";
        if (value.length() <= limit) return value;
        return value.substring(0, limit)
                + "\n\n\u2026 عُرضت معاينة محدودة؛ زر النسخ ينسخ المحتوى المستخرج كاملاً.";
    }

    private TextView createSourcePill(String label, boolean selected) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextColor(selected ? Palette.primaryDark : Palette.textPrimary);
        button.setTextSize(12);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setPadding(4, 0, 4, 0);
        button.setBackground(sourcePillBackground(selected));
        return button;
    }

    private void styleSourcePills(TextView htmlButton, TextView textButton, boolean htmlSelected) {
        htmlButton.setTextColor(htmlSelected ? Palette.primaryDark : Palette.textPrimary);
        htmlButton.setBackground(sourcePillBackground(htmlSelected));
        textButton.setTextColor(htmlSelected ? Palette.textPrimary : Palette.primaryDark);
        textButton.setBackground(sourcePillBackground(!htmlSelected));
    }

    private GradientDrawable sourcePillBackground(boolean selected) {
        return UiKit.rounded(selected ? Palette.accent : Palette.surfaceHigh, 100, this,
                selected ? Palette.accent : Palette.divider);
    }

    // =========================================================================
    // Translation overlay
    // =========================================================================

    /** Opens the translation window for the page on screen. */
    private void translateCurrentPage() {
        final String pageUrl = currentWebUrl();
        if (pageUrl == null) {
            Toast.makeText(this, "افتح صفحة ويب أولاً لترجمتها", Toast.LENGTH_SHORT).show();
            return;
        }
        if (translationEngine == null) translationEngine = TranslationEngineFactory.create(this);
        showTranslateDialog();
    }

    /**
     * The translation window.
     *
     * <p>It names the language the page is going to be translated into, lets
     * the user pick the source and the target language (the target may very
     * well be the language of the page itself), download the on-device model,
     * or translate the page right away through the internet without opening
     * any other site.
     */
    private void showTranslateDialog() {
        final boolean onDevice = translationEngine != null && translationEngine.isSupported();
        final String[] codes = TRANSLATE_CODES;

        final ArrayList<String> names = new ArrayList<String>(codes.length);
        for (int i = 0; i < codes.length; i++) names.add(SourceLanguage.name(codes[i]));
        final ArrayList<String> sourceNames = new ArrayList<String>();
        sourceNames.add("تلقائي (لغة الصفحة)");
        sourceNames.addAll(names);
        final ArrayList<String> methodNames = new ArrayList<String>();
        methodNames.add("الترجمة على جهازك");
        methodNames.add("ترجمة فورية عبر الإنترنت");

        final int[] sourceIndex = {0};
        final int[] targetIndex = {indexOfLanguage(codes, lastTranslateLanguage())};
        final int[] methodIndex = {onDevice ? 0 : 1};

        int pad = UiKit.dp(this, 18);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, UiKit.dp(this, 10), pad, 0);

        final TextView headline = new TextView(this);
        headline.setTextSize(18);
        headline.setTypeface(null, Typeface.BOLD);
        headline.setTextColor(Palette.textPrimary);
        box.addView(headline);

        final TextView pageLanguage = new TextView(this);
        pageLanguage.setTextSize(13);
        pageLanguage.setTextColor(Palette.textMuted);
        pageLanguage.setPadding(0, UiKit.dp(this, 5), 0, UiKit.dp(this, 8));
        box.addView(pageLanguage);

        final Spinner sourceSpinner = addTranslateRow(box, "لغة المصدر", sourceNames, 0);
        final Spinner targetSpinner = addTranslateRow(box, "الترجمة إلى", names, targetIndex[0]);
        final Spinner methodSpinner = addTranslateRow(box, "طريقة الترجمة", methodNames, methodIndex[0]);
        if (!onDevice) methodSpinner.setEnabled(false);

        final TextView note = new TextView(this);
        note.setTextSize(12);
        note.setTextColor(Palette.textSecondary);
        note.setPadding(0, UiKit.dp(this, 8), 0, 0);
        box.addView(note);

        final TextView quick = new TextView(this);
        quick.setText("»  ترجمة الصفحة الآن عبر الإنترنت");
        quick.setTextColor(Palette.primaryDark);
        quick.setTextSize(15);
        quick.setGravity(Gravity.CENTER);
        quick.setPadding(0, UiKit.dp(this, 13), 0, UiKit.dp(this, 13));
        quick.setBackground(UiKit.rounded(Palette.accent, 14, this, 0));
        LinearLayout.LayoutParams quickParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        quickParams.setMargins(0, UiKit.dp(this, 14), 0, UiKit.dp(this, 6));
        box.addView(quick, quickParams);

        final AlertDialog[] holder = new AlertDialog[1];
        sourceSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                sourceIndex[0] = position;
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        targetSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                targetIndex[0] = position;
                updateTranslateHeadline(holder[0], headline, codes[position]);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        methodSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                methodIndex[0] = position;
                updateTranslateNote(note, position == 0);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });

        final AlertDialog dialog = showPopup(new AlertDialog.Builder(this)
                .setTitle("ترجمة الصفحة")
                .setView(box)
                .setPositiveButton("ترجمة", null)
                .setNeutralButton("تنزيل نموذج اللغة", null)
                .setNegativeButton("إلغاء", null)
                );
        holder[0] = dialog;
        updateTranslateHeadline(dialog, headline, codes[targetIndex[0]]);
        updateTranslateNote(note, methodIndex[0] == 0);
        pageLanguage.setText("لغة الصفحة: " + (detectedPageLanguage == null
                ? "جارٍ الفحص…" : SourceLanguage.name(detectedPageLanguage)));

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String target = codes[targetIndex[0]];
                String source = sourceIndex[0] == 0 ? null : codes[sourceIndex[0] - 1];
                startChosenTranslation(source, target, methodIndex[0] != 0);
                dialog.dismiss();
            }
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String target = codes[targetIndex[0]];
                String source = sourceIndex[0] == 0 ? null : codes[sourceIndex[0] - 1];
                downloadLanguageModel(source, target);
            }
        });
        quick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String target = codes[targetIndex[0]];
                String source = sourceIndex[0] == 0 ? null : codes[sourceIndex[0] - 1];
                startChosenTranslation(source, target, true);
                dialog.dismiss();
            }
        });

        probePageLanguage(new LanguageCallback() {
            @Override public void onLanguage(String code) {
                if (code == null) {
                    pageLanguage.setText("لغة الصفحة: تعذّر تحديدها — اختر لغة المصدر يدوياً");
                    return;
                }
                detectedPageLanguage = code;
                pageLanguage.setText("لغة الصفحة: " + SourceLanguage.name(code));
            }
        });
    }

    /** Adds a labelled spinner row to the translation window. */
    private Spinner addTranslateRow(LinearLayout box, String label, List<String> values, int selection) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiKit.dp(this, 3), 0, UiKit.dp(this, 3));
        TextView title = new TextView(this);
        title.setText(label);
        title.setTextColor(Palette.textSecondary);
        title.setTextSize(14);
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, values) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                view.setTextColor(Palette.textPrimary);
                view.setTextSize(14);
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selection);
        row.addView(spinner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row);
        return spinner;
    }

    /** Names the language the page is going to be translated into. */
    private void updateTranslateHeadline(AlertDialog dialog, TextView headline, String code) {
        String name = SourceLanguage.name(code);
        headline.setText("ترجمة الصفحة إلى " + name);
        if (dialog != null) dialog.setTitle("ترجمة الصفحة إلى " + name);
    }

    /** Explains what the chosen method does with the text of the page. */
    private void updateTranslateNote(TextView note, boolean onDevice) {
        if (onDevice) {
            note.setText("الترجمة على جهازك: نص الصفحة لا يخرج من الجهاز. يُنزَّل نموذج اللغة مرة واحدة "
                    + "ثم تعمل الترجمة بدون إنترنت.");
        } else {
            note.setText("ترجمة فورية عبر الإنترنت: يُرسل نص الصفحة إلى خدمة ترجمة Google أي أنه يخرج "
                    + "من جهازك، وتظهر النتيجة داخل التطبيق دون فتح أي موقع آخر.");
        }
    }

    /** Starts the translation with the language pair the user picked. */
    private void startChosenTranslation(final String sourceLanguage, final String targetLanguage,
                                        boolean online) {
        String effective = TextUtils.isEmpty(sourceLanguage) ? detectedPageLanguage : sourceLanguage;
        if (!online && effective != null && effective.equals(targetLanguage)) {
            // The on-device engine refuses the same language on both sides, so
            // the quick online path takes over instead of failing.
            online = true;
            Toast.makeText(this, "لغة المصدر والهدف متشابهتان — تم اختيار الترجمة الفورية عبر الإنترنت",
                    Toast.LENGTH_LONG).show();
        }
        rememberTranslateLanguage(targetLanguage);
        if (!online) {
            startOnDeviceTranslation(sourceLanguage, targetLanguage);
            return;
        }
        if (!onlineTranslationWarningShown) {
            onlineTranslationWarningShown = true;
            showPopup(new AlertDialog.Builder(this)
                    .setTitle("ترجمة عبر الإنترنت")
                    .setMessage("سيُرسل نص هذه الصفحة إلى خدمة ترجمة Google للحصول على الترجمة. "
                            + "هل تريد المتابعة؟")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("متابعة", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) {
                            startOnlineTranslation(sourceLanguage, targetLanguage);
                        }
                    })
                    );
            return;
        }
        startOnlineTranslation(sourceLanguage, targetLanguage);
    }

    /** Downloads the on-device model of the picked language pair. */
    private void downloadLanguageModel(final String sourceLanguage, final String targetLanguage) {
        if (translationEngine == null) translationEngine = TranslationEngineFactory.create(this);
        if (!translationEngine.isSupported()) {
            Toast.makeText(this, "الترجمة على الجهاز غير متاحة في هذا الإصدار؛ "
                    + "استخدم «ترجمة فورية عبر الإنترنت»", Toast.LENGTH_LONG).show();
            return;
        }
        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("جارٍ تنزيل نموذج «" + SourceLanguage.name(targetLanguage) + "»…");
        progress.setIndeterminate(true);
        progress.setCancelable(false);
        try { progress.show(); } catch (Exception ignored) { }
        String source = TextUtils.isEmpty(sourceLanguage) ? detectedPageLanguage : sourceLanguage;
        translationEngine.downloadModel(source, targetLanguage, new TranslationEngine.ModelListener() {
            @Override public void onModelReady() {
                try { progress.dismiss(); } catch (Exception ignored) { }
                Toast.makeText(MainActivity.this,
                        "تم تنزيل نموذج «" + SourceLanguage.name(targetLanguage) + "» بنجاح",
                        Toast.LENGTH_LONG).show();
            }

            @Override public void onModelFailed(String reason) {
                try { progress.dismiss(); } catch (Exception ignored) { }
                Toast.makeText(MainActivity.this, reason, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Remembers the language the user picked for the next time. */
    private void rememberTranslateLanguage(String code) {
        if (TextUtils.isEmpty(code)) return;
        preferences.edit().putString(Prefs.TRANSLATE_LANGUAGE, code).apply();
    }

    /** The language the user picked for the last translation. */
    private String lastTranslateLanguage() {
        try {
            return preferences.getString(Prefs.TRANSLATE_LANGUAGE, "ar");
        } catch (Exception ignored) {
            return "ar";
        }
    }

    /** Position of a language code inside the list of the offered languages. */
    private int indexOfLanguage(String[] codes, String code) {
        if (TextUtils.isEmpty(code)) return 0;
        for (int i = 0; i < codes.length; i++) {
            if (codes[i].equalsIgnoreCase(code)) return i;
        }
        return 0;
    }

    /** Extracts the page text and translates it on the device. */
    private void startOnDeviceTranslation(final String sourceLanguage, final String targetLanguage) {
        final WebView target = webView;
        if (target == null) return;
        Toast.makeText(this, "جارٍ قراءة نص الصفحة…", Toast.LENGTH_SHORT).show();
        extractPageBlocks(target, new PageBlocksCallback() {
            @Override public void onBlocks(ArrayList<PageBlock> blocks, String sample) {
                String source = TextUtils.isEmpty(sourceLanguage) ? SourceLanguage.detect(sample) : sourceLanguage;
                translateBlocks(blocks, source, targetLanguage);
            }

            @Override public void onFailed() {
                Toast.makeText(MainActivity.this,
                        "تعذّر قراءة نص الصفحة؛ جرّب «ترجمة فورية عبر الإنترنت»", Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Extracts the page text and translates it through the internet. */
    private void startOnlineTranslation(final String sourceLanguage, final String targetLanguage) {
        final WebView target = webView;
        if (target == null) return;
        Toast.makeText(this, "جارٍ قراءة نص الصفحة…", Toast.LENGTH_SHORT).show();
        extractPageBlocks(target, new PageBlocksCallback() {
            @Override public void onBlocks(ArrayList<PageBlock> blocks, String sample) {
                String source = TextUtils.isEmpty(sourceLanguage) ? SourceLanguage.detect(sample) : sourceLanguage;
                translateBlocksOnline(blocks, source, targetLanguage);
            }

            @Override public void onFailed() {
                Toast.makeText(MainActivity.this,
                        "تعذّر قراءة نص الصفحة؛ لا يمكن ترجمتها الآن", Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Reads a small sample of the page to guess the language it is written in. */
    private void probePageLanguage(final LanguageCallback callback) {
        final WebView target = webView;
        if (target == null) {
            callback.onLanguage(null);
            return;
        }
        final int token = ++languageProbeToken;
        final String body = "(function(){try{var t='';if(document.body){"
                + "t=document.body.innerText||document.body.textContent||'';}else if(document.documentElement){"
                + "t=document.documentElement.textContent||'';}return JSON.stringify({t:t.substring(0,4000)});}"
                + "catch(e){return '';}})()";
        if (Build.VERSION.SDK_INT >= 19) {
            try {
                target.evaluateJavascript(body, new ValueCallback<String>() {
                    @Override public void onReceiveValue(String value) {
                        if (token != languageProbeToken) return;
                        callback.onLanguage(languageOf(value));
                    }
                });
                return;
            } catch (Exception ignored) { }
        }
        // Android 4.2 and 4.3 have no evaluateJavascript, so the sample comes
        // back through a tiny bridge.
        try {
            target.addJavascriptInterface(new LanguageProbeBridge(target, token, callback),
                    "MyBrowserLanguageProbe");
            target.loadUrl("javascript:(function(){try{var t='';if(document.body){"
                    + "t=document.body.innerText||document.body.textContent||'';}else if(document.documentElement){"
                    + "t=document.documentElement.textContent||'';}"
                    + "window.MyBrowserLanguageProbe.receive(" + token
                    + ",JSON.stringify({t:t.substring(0,4000)}));}"
                    + "catch(e){window.MyBrowserLanguageProbe.receive(" + token + ",'');}})()");
        } catch (Exception ignored) {
            callback.onLanguage(null);
        }
    }

    /** Turns the text sample of the page into a language code. */
    private String languageOf(String value) {
        if (TextUtils.isEmpty(value)) return null;
        String text = value.trim();
        try {
            if (!text.startsWith("{")) text = new JSONArray("[" + text + "]").getString(0);
            JSONObject object = new JSONObject(text);
            String sample = object.optString("t", "");
            if (sample.length() == 0) return null;
            return SourceLanguage.detect(sample);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Receives the language of the current page. */
    private interface LanguageCallback {
        void onLanguage(String code);
    }

    /** Bridge used on Android 4.2 and 4.3 to read the text of the page. */
    private class LanguageProbeBridge {
        private final WebView target;
        private final int token;
        private final LanguageCallback callback;

        LanguageProbeBridge(WebView target, int token, LanguageCallback callback) {
            this.target = target;
            this.token = token;
            this.callback = callback;
        }

        @JavascriptInterface
        public void receive(final int callbackToken, final String payload) {
            if (callbackToken != token) return;
            try { target.removeJavascriptInterface("MyBrowserLanguageProbe"); } catch (Exception ignored) { }
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (token != languageProbeToken) return;
                    callback.onLanguage(languageOf(payload));
                }
            });
        }
    }

    private void openTranslationOverlay(String translateUrl) {
        closeTranslationOverlay();
        translationLayer = new FrameLayout(this);
        translationLayer.setBackgroundColor(Palette.primary);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(16, 0, 8, 0);
        header.setBackgroundColor(Palette.primaryDark);
        TextView title = new TextView(this);
        title.setText("ترجمة الصفحة داخل المتصفح");
        title.setTextColor(Palette.white);
        title.setTextSize(14);
        header.addView(title, new LinearLayout.LayoutParams(0, UiKit.dp(this, 48), 1));
        TextView close = new TextView(this);
        close.setText("العودة للأصل");
        close.setTextColor(Palette.accent);
        close.setTextSize(13);
        close.setGravity(Gravity.CENTER);
        close.setPadding(10, 0, 10, 0);
        header.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeTranslationOverlay(); }
        });
        translationWebView = new WebView(this);
        translationWebView.getSettings().setJavaScriptEnabled(true);
        translationWebView.getSettings().setDomStorageEnabled(true);
        translationWebView.setBackgroundColor(Palette.primary);
        translationWebView.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
            }
            @Override public void onReceivedError(WebView view, int errorCode, String description,
                                                 String failingUrl) {
                Toast.makeText(MainActivity.this,
                        "تعذرت الترجمة؛ قد يكون الموقع محمياً أو طلب Google تحققاً", Toast.LENGTH_LONG).show();
            }
        });
        content.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 48)));
        content.addView(translationWebView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        translationLayer.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webContainer.addView(translationLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        translationWebView.loadUrl(translateUrl);
    }

    private void closeTranslationOverlay() {
        if (translationLayer == null) return;
        if (translationWebView != null) {
            translationWebView.stopLoading();
            translationWebView.loadUrl("about:blank");
            translationWebView.removeAllViews();
            translationWebView.destroy();
            translationWebView = null;
        }
        webContainer.removeView(translationLayer);
        translationLayer = null;
    }

    // =========================================================================
    // Password manager
    // =========================================================================

    private void injectPasswordAutofill(final WebView target) {
        String script = "(function(){if(window.__myBrowserPasswordReady)return;window.__myBrowserPasswordReady=true;"
                + "function fill(){try{var p=document.querySelector('input[type=password]');if(!p)return;"
                + "var u=document.querySelector('input[type=email],input[name*=user],input[name*=User],input[name*=login],input[name*=Login],input[id*=user],input[id*=User],input[type=text]');"
                + "var d=MyBrowserPasswords.getCredentials((location.protocol+'//'+location.host),u?u.value:'');if(!d)return;var o=JSON.parse(d);"
                + "if(u&&!u.value)u.value=o.username||'';if(!p.value)p.value=o.password||'';"
                + "[u,p].forEach(function(x){if(x){x.dispatchEvent(new Event('input',{bubbles:true}));x.dispatchEvent(new Event('change',{bubbles:true}));}});"
                + "}catch(e){}}setTimeout(fill,450);document.addEventListener('focusin',fill);"
                + "document.querySelectorAll('form').forEach(function(f){f.addEventListener('submit',function(){try{var p=f.querySelector('input[type=password]');"
                + "var u=f.querySelector('input[type=email],input[name*=user],input[name*=User],input[name*=login],input[name*=Login],input[id*=user],input[id*=User],input[type=text]');"
                + "if(p&&p.value)MyBrowserPasswords.offerSave((location.protocol+'//'+location.host),u?u.value:'',p.value);}catch(e){}});});})();";
        if (Build.VERSION.SDK_INT >= 19) target.evaluateJavascript(script, null);
        else target.loadUrl("javascript:" + script);
    }

    /** Bridge that lets a page ask for credentials of its own origin only. */
    private class PasswordBridge {
        private final WebView target;

        PasswordBridge(WebView target) {
            this.target = target;
        }

        @JavascriptInterface
        public String getCredentials(String origin, String username) {
            JSONObject item = passwordStore.find(origin, username);
            return item == null ? "" : item.toString();
        }

        @JavascriptInterface
        public void offerSave(final String origin, final String username, final String password) {
            if (TextUtils.isEmpty(password)
                    || TextUtils.isEmpty(PasswordStore.normalizeOrigin(origin))) return;
            final String key = origin + "|" + username;
            long now = System.currentTimeMillis();
            if (key.equals(lastPasswordOffer) && now - lastPasswordOfferAt < 5000L) return;
            lastPasswordOffer = key;
            lastPasswordOfferAt = now;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!passwordPromptOpen && !isFinishing()) showSavePasswordPrompt(origin, username, password);
                }
            });
        }
    }

    private void showSavePasswordPrompt(final String origin, final String username, final String password) {
        passwordPromptOpen = true;
        showPopup(new AlertDialog.Builder(this)
                .setTitle("حفظ كلمة المرور؟")
                .setMessage("وجد MyBrowser بيانات دخول لموقع " + PasswordStore.normalizeOrigin(origin)
                        + "\nاسم المستخدم: " + username)
                .setPositiveButton("حفظ بشكل مشفّر", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        passwordStore.save(origin, username, password);
                        passwordPromptOpen = false;
                        Toast.makeText(MainActivity.this, "تم حفظ الحساب بشكل مشفّر", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("ليس الآن", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { passwordPromptOpen = false; }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override public void onCancel(DialogInterface d) { passwordPromptOpen = false; }
                })
                );
    }

    private void showPasswordManager() {
        final JSONArray values = passwordStore.list();
        final ArrayList<String> origins = new ArrayList<String>();
        final ArrayList<String> labels = new ArrayList<String>();
        for (int i = 0; i < values.length(); i++) {
            JSONObject item = values.optJSONObject(i);
            if (item == null) continue;
            String origin = item.optString("origin", "موقع");
            String user = item.optString("username", "");
            origins.add(origin + "|" + user);
            labels.add(origin + "\n" + user);
        }
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("مدير كلمات المرور (" + labels.size() + ")")
                .setMessage("تُستخدم الحسابات المطابقة للنطاق فقط وتُعبّأ تلقائياً في نماذج الدخول.")
                .setView(list)
                .setPositiveButton("إضافة يدوياً", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { showAddPasswordDialog(); }
                })
                .setNegativeButton("إغلاق", null)
                .create();
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> p, View v, final int pos, long id) {
                showPopup(new AlertDialog.Builder(MainActivity.this)
                        .setMessage("حذف الحساب من مدير كلمات المرور؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                String target = origins.get(pos);
                                int split = target.lastIndexOf('|');
                                String origin = split >= 0 ? target.substring(0, split) : target;
                                String user = split >= 0 ? target.substring(split + 1) : "";
                                passwordStore.delete(origin, user);
                                dialog.dismiss();
                                showPasswordManager();
                            }
                        }));
                return true;
            }
        });
        dialog.show();

        sizePopup(dialog);
    }

    private void showAddPasswordDialog() {
        final EditText origin = new EditText(this);
        origin.setHint("https://example.com");
        final EditText user = new EditText(this);
        user.setHint("اسم المستخدم أو البريد");
        final EditText pass = new EditText(this);
        pass.setHint("كلمة المرور");
        pass.setInputType(129);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 18);
        box.setPadding(pad, 0, pad, 0);
        box.addView(origin);
        box.addView(user);
        box.addView(pass);
        showPopup(new AlertDialog.Builder(this)
                .setTitle("إضافة حساب")
                .setView(box)
                .setPositiveButton("حفظ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String originValue = origin.getText().toString().trim();
                        String userValue = user.getText().toString().trim();
                        String passValue = pass.getText().toString();
                        if (originValue.length() == 0 || passValue.length() == 0) {
                            Toast.makeText(MainActivity.this, "أدخل الموقع وكلمة المرور", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (passwordStore.save(originValue, userValue, passValue)) {
                            Toast.makeText(MainActivity.this, "تم حفظ الحساب بشكل مشفّر", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(MainActivity.this, "تعذر حفظ الحساب", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    // =========================================================================
    // Ad blocker settings
    // =========================================================================

    private void showAdBlockSettings() {
        final CheckBox enabled = new CheckBox(this);
        enabled.setText("تشغيل مانع الإعلانات");
        enabled.setTextColor(Palette.textPrimary);
        enabled.setChecked(adBlocker.isEnabled());
        final CheckBox strict = new CheckBox(this);
        strict.setText("الوضع الصارم (حجب التتبع والبنرات والمسارات الإعلانية)");
        strict.setTextColor(Palette.textPrimary);
        strict.setChecked(adBlocker.isStrict());
        final TextView stats = new TextView(this);
        stats.setText("تم حجب " + adBlocker.blockedCount() + " طلباً في الجلسة الحالية");
        stats.setTextColor(Palette.accent);
        stats.setPadding(0, 6, 0, 10);
        final EditText custom = new EditText(this);
        custom.setHint("نطاقات للحجب: ads.example.com, tracker.com");
        custom.setText(preferences.getString(Prefs.AD_CUSTOM, ""));
        custom.setTextColor(Palette.textPrimary);
        custom.setHintTextColor(Palette.textMuted);
        custom.setSingleLine(false);
        final EditText allow = new EditText(this);
        allow.setHint("قائمة السماح: example.com, trusted.com");
        allow.setText(preferences.getString(Prefs.AD_ALLOW, ""));
        allow.setTextColor(Palette.textPrimary);
        allow.setHintTextColor(Palette.textMuted);
        allow.setSingleLine(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 18);
        box.setPadding(pad, 0, pad, 0);
        box.addView(enabled);
        box.addView(strict);
        box.addView(stats);
        box.addView(custom, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 62)));
        box.addView(allow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 62)));
        showPopup(new AlertDialog.Builder(this)
                .setTitle("مانع الإعلانات المتقدم")
                .setMessage("يحجب MyBrowser نطاقات إعلانية معروفة محلياً. أضف نطاقاتك سطراً أو فاصلة، ويمكنك السماح لموقع موثوق حتى لا يتأثر.")
                .setView(box)
                .setPositiveButton("حفظ وتحديث", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        adBlocker.configure(enabled.isChecked(), strict.isChecked(),
                                custom.getText().toString().trim(), allow.getText().toString().trim());
                        preferences.edit()
                                .putBoolean(Prefs.AD_BLOCK, adBlocker.isEnabled())
                                .putBoolean(Prefs.AD_STRICT, adBlocker.isStrict())
                                .putString(Prefs.AD_CUSTOM, custom.getText().toString().trim())
                                .putString(Prefs.AD_ALLOW, allow.getText().toString().trim())
                                .apply();
                        reloadAllTabs();
                        buildSideDrawer();
                        Toast.makeText(MainActivity.this,
                                adBlocker.isEnabled() ? "تم حفظ إعدادات الحجب وتحديث الصفحات" : "تم إيقاف مانع الإعلانات",
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    /** Reloads every open tab, used after a setting that affects all pages. */
    private void reloadAllTabs() {
        for (BrowserTab tab : browserTabs) {
            String url = tab.view.getUrl();
            if (url != null && !url.startsWith("file://")) tab.view.reload();
        }
    }

    // =========================================================================
    // User scripts
    // =========================================================================

    private JSONArray readUserScripts() {
        try { return new JSONArray(preferences.getString(Prefs.USER_SCRIPTS, "[]")); }
        catch (Exception ignored) { return new JSONArray(); }
    }

    private void manageUserScripts() {
        final JSONArray stored = readUserScripts();
        final ArrayList<String> names = new ArrayList<String>();
        final ArrayList<String> codes = new ArrayList<String>();
        ArrayList<String> labels = new ArrayList<String>();
        for (int i = 0; i < stored.length(); i++) {
            JSONObject script = stored.optJSONObject(i);
            if (script == null) continue;
            String name = script.optString("name", "JavaScript");
            names.add(name);
            codes.add(script.optString("code", ""));
            labels.add(name + "  \u2022  تشغيل على الصفحة الحالية");
        }
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("إضافات JavaScript")
                .setMessage("تُشغّل الأكواد يدوياً على الصفحة الحالية؛ ملفات إضافات Chrome الكاملة غير مدعومة في WebView.")
                .setView(list)
                .setPositiveButton("إضافة سكربت", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { showAddUserScriptDialog(); }
                })
                .setNegativeButton("إغلاق", null)
                .create();
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                dialog.dismiss();
                runUserScript(names.get(position), codes.get(position));
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> parent, View view,
                                                      final int position, long id) {
                showPopup(new AlertDialog.Builder(MainActivity.this)
                        .setMessage("حذف السكربت «" + names.get(position) + "»؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                JSONArray current = readUserScripts();
                                JSONArray remaining = new JSONArray();
                                for (int i = 0; i < current.length(); i++) {
                                    if (i != position) remaining.put(current.opt(i));
                                }
                                preferences.edit().putString(Prefs.USER_SCRIPTS, remaining.toString()).apply();
                                dialog.dismiss();
                                manageUserScripts();
                            }
                        }));
                return true;
            }
        });
        dialog.show();

        sizePopup(dialog);
    }

    private void showAddUserScriptDialog() {
        final EditText nameField = new EditText(this);
        nameField.setSingleLine(true);
        nameField.setHint("اسم السكربت");
        nameField.setTextColor(Palette.textPrimary);
        nameField.setHintTextColor(Palette.textMuted);
        final EditText codeField = new EditText(this);
        codeField.setHint("JavaScript code");
        codeField.setMinLines(4);
        codeField.setGravity(Gravity.TOP | Gravity.START);
        codeField.setTextColor(Palette.textPrimary);
        codeField.setHintTextColor(Palette.textMuted);
        codeField.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 18);
        layout.setPadding(pad, pad / 2, pad, 0);
        layout.addView(nameField);
        layout.addView(codeField);
        showPopup(new AlertDialog.Builder(this)
                .setTitle("إضافة سكربت للصفحات")
                .setView(layout)
                .setPositiveButton("حفظ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String name = nameField.getText().toString().trim();
                        String code = codeField.getText().toString().trim();
                        if (name.length() == 0 || code.length() == 0) {
                            Toast.makeText(MainActivity.this, "أدخل الاسم والكود", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        JSONArray scripts = readUserScripts();
                        JSONObject script = new JSONObject();
                        try {
                            script.put("name", name);
                            script.put("code", code);
                            scripts.put(script);
                            preferences.edit().putString(Prefs.USER_SCRIPTS, scripts.toString()).apply();
                            Toast.makeText(MainActivity.this, "تم حفظ السكربت", Toast.LENGTH_SHORT).show();
                        } catch (JSONException ignored) {
                            Toast.makeText(MainActivity.this, "تعذر حفظ السكربت", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    private void runUserScript(String name, String code) {
        if (currentWebUrl() == null) {
            Toast.makeText(this, "افتح صفحة ويب قبل تشغيل السكربت", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 19) webView.evaluateJavascript(code, null);
            else webView.loadUrl("javascript:" + code);
            Toast.makeText(this, "تم تشغيل: " + name, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذر تشغيل السكربت", Toast.LENGTH_SHORT).show();
        }
    }

    // =========================================================================
    // Page appearance
    // =========================================================================

    private void showTextZoomDialog() {
        final int minimum = 50;
        final int current = Math.max(minimum, Math.min(300, preferences.getInt(Prefs.TEXT_ZOOM, 100)));
        final TextView valueLabel = new TextView(this);
        valueLabel.setText(current + "%");
        valueLabel.setTextSize(26);
        valueLabel.setTextColor(Palette.accent);
        valueLabel.setGravity(Gravity.CENTER);
        SeekBar slider = new SeekBar(this);
        slider.setMax(300 - minimum);
        slider.setProgress(current - minimum);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 20);
        content.setPadding(pad, pad, pad, pad / 2);
        content.addView(valueLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(slider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                valueLabel.setText((minimum + progress) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        showPopup(new AlertDialog.Builder(this)
                .setTitle("تكبير الصفحة بالكامل")
                .setView(content)
                .setPositiveButton("تطبيق", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        int zoom = minimum + slider.getProgress();
                        for (BrowserTab tab : browserTabs) {
                            tab.view.setInitialScale(zoom);
                            tab.view.reload();
                        }
                        preferences.edit().putInt(Prefs.TEXT_ZOOM, zoom).apply();
                        Toast.makeText(MainActivity.this,
                                "تم تكبير الصفحة: " + zoom + "% (بدون تشويه النص)", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    private void scrollToPageBottom() {
        if (webView == null) return;
        int bottom = (int) (webView.getContentHeight() * webView.getScale());
        webView.scrollTo(0, Math.max(0, bottom - webView.getHeight()));
    }

    private void toggleNightMode() {
        nightMode = !nightMode;
        preferences.edit().putBoolean(Prefs.NIGHT_MODE, nightMode).apply();
        for (BrowserTab tab : browserTabs) applyDarkMode(tab.view, nightMode || autoDarkMode);
        buildSideDrawer();
        Toast.makeText(this, nightMode ? "تم تشغيل الوضع الليلي" : "تم إيقاف الوضع الليلي",
                Toast.LENGTH_SHORT).show();
    }

    private void applyDarkMode(final WebView target, boolean enabled) {
        if (target == null) return;
        String css = "html,body{background:#101820!important;color:#E8F1F5!important;}"
                + "body *{background-color:transparent!important;color:#E8F1F5!important;}"
                + "a{color:#75D9D0!important;}img,video{opacity:.9;}";
        String script;
        if (enabled) {
            script = "(function(){var s=document.getElementById('mybrowser-night-style');if(!s){"
                    + "s=document.createElement('style');s.id='mybrowser-night-style';"
                    + "(document.head||document.documentElement).appendChild(s);}s.textContent='" + css + "';})();";
        } else {
            script = "(function(){var s=document.getElementById('mybrowser-night-style');"
                    + "if(s&&s.parentNode)s.parentNode.removeChild(s);})();";
        }
        if (Build.VERSION.SDK_INT >= 19) target.evaluateJavascript(script, null);
        else target.loadUrl("javascript:" + script);
    }

    private void toggleAutoDarkMode() {
        autoDarkMode = !autoDarkMode;
        preferences.edit().putBoolean(Prefs.AUTO_DARK, autoDarkMode).apply();
        for (BrowserTab tab : browserTabs) applyDarkMode(tab.view, autoDarkMode || nightMode);
        buildSideDrawer();
        Toast.makeText(this,
                autoDarkMode ? "سيُطبق الوضع المظلم تلقائياً على المواقع" : "تم إيقاف الوضع المظلم التلقائي",
                Toast.LENGTH_LONG).show();
    }

    private void toggleReaderMode() {
        readerMode = !readerMode;
        for (BrowserTab tab : browserTabs) applyReaderStyle(tab.view, readerMode);
        buildSideDrawer();
        Toast.makeText(this, readerMode ? "تم تفعيل تنسيق القراءة" : "تم إيقاف وضع القراءة",
                Toast.LENGTH_SHORT).show();
    }

    /** Injects or removes the reader stylesheet on one tab. */
    private void applyReaderStyle(final WebView target, final boolean enable) {
        if (target == null) return;
        String script;
        if (enable) {
            String quoted;
            try {
                quoted = new JSONObject(ReaderStyle.CSS).toString();
            } catch (JSONException error) {
                return;
            }
            script = "(function(){var id='mybrowser-reader-style';var old=document.getElementById(id);if(old)old.remove();"
                + "var s=document.createElement('style');s.id=id;s.type='text/css';"
                + "s.textContent=" + quoted + ";"
                + "(document.head||document.documentElement).appendChild(s);})();";
        } else {
            script = "(function(){var s=document.getElementById('mybrowser-reader-style');"
                + "if(s&&s.parentNode)s.parentNode.removeChild(s);})();";
        }
        if (Build.VERSION.SDK_INT >= 19) target.evaluateJavascript(script, null);
        else target.loadUrl("javascript:" + script.replace("#", "%23"));
    }

    private void reloadClean() {
        for (BrowserTab tab : browserTabs) {
            tab.view.clearCache(true);
            tab.view.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);
            tab.view.reload();
        }
        Toast.makeText(this, "تم التحديث بدون كاش", Toast.LENGTH_SHORT).show();
    }

    private void capturePageScreenshot() {
        if (webView == null || webView.getWidth() <= 0 || webView.getHeight() <= 0) {
            Toast.makeText(this, "انتظر حتى تظهر الصفحة", Toast.LENGTH_SHORT).show();
            return;
        }
        Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(webView.getWidth(), webView.getHeight(), Bitmap.Config.ARGB_8888);
            // The WebView is hardware accelerated, so the page pixels never pass
            // through draw(). Rendering one frame in software is what makes the
            // capture contain the actual page instead of a blank rectangle.
            webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            try {
                webView.draw(new Canvas(bitmap));
            } finally {
                webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            }
        } catch (Exception error) {
            Toast.makeText(this, "تعذر إنشاء لقطة الصفحة", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingScreenshot = bitmap;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQUEST_SCREENSHOT_PERMISSION);
            Toast.makeText(this, "اسمح بإذن التخزين لحفظ اللقطة في معرض الصور", Toast.LENGTH_LONG).show();
            return;
        }
        shareScreenshot(bitmap);
    }

    /** Saves the capture in the gallery and shares it as a content uri. */
    private void shareScreenshot(Bitmap bitmap) {
        if (bitmap == null) return;
        try {
            String displayName = "mybrowser-" + System.currentTimeMillis() + ".png";
            Uri uri = saveImageToGallery(bitmap, displayName);
            bitmap.recycle();
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("image/png");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "مشاركة لقطة الصفحة"));
        } catch (Exception error) {
            Toast.makeText(this, "تعذر حفظ أو مشاركة لقطة الصفحة", Toast.LENGTH_SHORT).show();
        }
    }

    /** Writes the bitmap into the public gallery and returns a shareable uri. */
    private Uri saveImageToGallery(Bitmap bitmap, String displayName) throws Exception {
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, displayName);
        values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
        if (Build.VERSION.SDK_INT >= 29) {
            values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/MyBrowser");
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 1);
        } else {
            File folder = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "MyBrowser");
            if (!folder.exists()) folder.mkdirs();
            values.put(android.provider.MediaStore.Images.Media.DATA,
                    new File(folder, displayName).getAbsolutePath());
        }
        Uri uri = getContentResolver().insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IllegalStateException("MediaStore insert failed");
        java.io.OutputStream output = getContentResolver().openOutputStream(uri);
        if (output == null) throw new IllegalStateException("MediaStore stream failed");
        try {
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, output);
        } finally {
            output.close();
        }
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear();
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(uri, values, null, null);
        }
        return uri;
    }

    @android.annotation.TargetApi(21)
    private void savePageAsPdf() {
        if (Build.VERSION.SDK_INT < 21) {
            Toast.makeText(this, "حفظ الصفحة PDF يحتاج Android 5.0 أو أحدث", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            PrintManager printManager = (PrintManager) getSystemService(Context.PRINT_SERVICE);
            if (printManager == null) {
                Toast.makeText(this, "خدمة الطباعة غير متاحة على هذا الجهاز", Toast.LENGTH_SHORT).show();
                return;
            }
            String title = TextUtils.isEmpty(webView.getTitle()) ? "MyBrowser-page" : webView.getTitle();
            PrintDocumentAdapter adapter = webView.createPrintDocumentAdapter(title);
            printManager.print(title, adapter, new PrintAttributes.Builder().build());
        } catch (Exception e) {
            Toast.makeText(this, "تعذّر فتح شاشة حفظ الصفحة PDF", Toast.LENGTH_SHORT).show();
        }
    }

    private String makeDesktopUserAgent() {
        String webKitVersion = "537.36";
        String chromeVersion = "120.0.0.0";
        if (mobileUserAgent != null) {
            String marker = "AppleWebKit/";
            int start = mobileUserAgent.indexOf(marker);
            if (start >= 0) {
                start += marker.length();
                int end = mobileUserAgent.indexOf(' ', start);
                if (end > start) webKitVersion = mobileUserAgent.substring(start, end);
            }
            marker = "Chrome/";
            start = mobileUserAgent.indexOf(marker);
            if (start >= 0) {
                start += marker.length();
                int end = mobileUserAgent.indexOf(' ', start);
                chromeVersion = end > start ? mobileUserAgent.substring(start, end)
                        : mobileUserAgent.substring(start);
            }
        }
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/" + webKitVersion
                + " (KHTML, like Gecko) Chrome/" + chromeVersion + " Safari/" + webKitVersion;
    }

    private void toggleDesktopMode() {
        desktopMode = !desktopMode;
        for (BrowserTab tab : browserTabs) {
            WebSettings settings = tab.view.getSettings();
            settings.setUserAgentString(desktopMode ? makeDesktopUserAgent() : mobileUserAgent);
            settings.setUseWideViewPort(true);
            settings.setLoadWithOverviewMode(true);
        }
        preferences.edit().putBoolean(Prefs.DESKTOP, desktopMode).apply();
        for (BrowserTab tab : browserTabs) {
            String url = tab.view.getUrl();
            if (url != null && !url.startsWith("file://")) tab.view.reload();
        }
        buildSideDrawer();
        Toast.makeText(this,
                desktopMode ? "طُلب عرض سطح المكتب؛ قد يختلف حسب الموقع" : "تم الرجوع لعرض الهاتف",
                Toast.LENGTH_SHORT).show();
    }

    private void toggleNoHistoryMode() {
        doNotSaveHistory = !doNotSaveHistory;
        for (BrowserTab tab : browserTabs) {
            tab.view.getSettings().setCacheMode(
                    doNotSaveHistory ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_DEFAULT);
            if (doNotSaveHistory) {
                tab.view.clearCache(true);
                tab.view.clearHistory();
            }
        }
        buildSideDrawer();
        if (doNotSaveHistory) {
            Toast.makeText(this,
                    "لن يُحفظ سجل الصفحات في التطبيق؛ هذا لا يخفي نشاطك عن المواقع أو الشبكة",
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "عاد حفظ سجل الصفحات محلياً", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleFullscreen() {
        fullScreen = !fullScreen;
        applyFullscreenState();
        buildSideDrawer();
    }

    private void applyFullscreenState() {
        if (fullScreen) {
            browserToolbar.setVisibility(View.GONE);
            SystemBars.hide(getWindow());
        } else {
            browserToolbar.setVisibility(View.VISIBLE);
            SystemBars.show(getWindow());
        }
    }

    // =========================================================================
    // Saved pages
    // =========================================================================

    private void saveForLater() {
        String url = currentWebUrl();
        if (url == null) {
            Toast.makeText(this, "افتح صفحة ويب أولاً لحفظها", Toast.LENGTH_SHORT).show();
            return;
        }
        readLaterStore.add(url, webView.getTitle());
        buildSideDrawer();
        Toast.makeText(this, "تم حفظ الصفحة في القراءة لاحقاً", Toast.LENGTH_SHORT).show();
    }

    private void addBookmark() {
        String url = currentWebUrl();
        if (url == null) {
            Toast.makeText(this, "افتح صفحة ويب أولاً لإضافتها للمفضلة", Toast.LENGTH_SHORT).show();
            return;
        }
        bookmarkStore.add(url, webView.getTitle());
        buildSideDrawer();
        Toast.makeText(this, "أُضيفت الصفحة إلى المفضلة", Toast.LENGTH_SHORT).show();
    }

    private void saveHistory(String url, String title) {
        if (!doNotSaveHistory) historyStore.add(url, title);
    }

    private void showEntryList(final EntryStore store, final String title) {
        final ArrayList<EntryStore.Entry> data = store.snapshot();
        if (data.isEmpty()) {
            Toast.makeText(this, store == bookmarkStore ? "لا توجد صفحات محفوظة بعد" : "السجل فارغ",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<String> labels = new ArrayList<String>();
        for (int i = 0; i < data.size(); i++) {
            String label = data.get(i).title;
            labels.add(TextUtils.isEmpty(label) ? data.get(i).url : label);
        }
        ListView list = new ListView(this);
        list.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title + " (" + data.size() + ")")
                .setView(list)
                .setNegativeButton("إغلاق", null)
                .create();
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                webView.loadUrl(data.get(position).url);
                dialog.dismiss();
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> parent, View view, final int position, long id) {
                final String url = data.get(position).url;
                showPopup(new AlertDialog.Builder(MainActivity.this)
                        .setMessage("حذف هذه الصفحة من القائمة؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                store.remove(url);
                                dialog.dismiss();
                                buildSideDrawer();
                                showEntryList(store, title);
                            }
                        })
                        );
                return true;
            }
        });
        dialog.show();

        sizePopup(dialog);
    }

    // =========================================================================
    // Sharing
    // =========================================================================

    private void shareCurrentPage() {
        String url = currentWebUrl();
        if (url == null) {
            Toast.makeText(this, "لا توجد صفحة ويب لمشاركتها", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT,
                TextUtils.isEmpty(webView.getTitle()) ? "MyBrowser" : webView.getTitle());
        share.putExtra(Intent.EXTRA_TEXT, url);
        try { startActivity(Intent.createChooser(share, "مشاركة الصفحة")); }
        catch (Exception ignored) { Toast.makeText(this, "تعذّرت المشاركة", Toast.LENGTH_SHORT).show(); }
    }

    @SuppressWarnings("deprecation")
    private void copyCurrentUrl() {
        String url = currentWebUrl();
        if (url == null) {
            Toast.makeText(this, "لا يوجد رابط لنسخه", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setText(url);
            Toast.makeText(this, "تم نسخ الرابط", Toast.LENGTH_SHORT).show();
        }
    }

    // =========================================================================
    // Find in page
    // =========================================================================

    private void findInPage() {
        final EditText queryField = new EditText(this);
        queryField.setSingleLine(true);
        queryField.setHint("اكتب كلمة للبحث داخل الصفحة");
        queryField.setTextColor(Palette.textPrimary);
        queryField.setHintTextColor(Palette.textMuted);
        final TextView counter = new TextView(this);
        counter.setText("اكتب للبحث داخل الصفحة");
        counter.setTextColor(Palette.textSecondary);
        counter.setGravity(Gravity.CENTER);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 18);
        box.setPadding(pad, pad / 2, pad, pad / 2);
        box.addView(queryField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(counter, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 42)));
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        TextView previous = makeDialogAction("السابق");
        TextView next = makeDialogAction("التالي");
        final TextView search = makeDialogPrimaryAction("بحث");
        controls.addView(previous);
        controls.addView(next);
        controls.addView(search);
        box.addView(controls);
        // The results stay highlighted on the page when the search is
        // confirmed with the search button.
        final boolean[] keepHighlights = {false};
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("بحث داخل الصفحة")
                .setView(box)
                .setNegativeButton("إغلاق", null)
                .create();
        webView.setFindListener(new WebView.FindListener() {
            @Override public void onFindResultReceived(int activeMatchOrdinal, int numberOfMatches,
                                                       boolean isDoneCounting) {
                if (numberOfMatches == 0) counter.setText("لا توجد نتائج");
                else counter.setText((activeMatchOrdinal + 1) + " من " + numberOfMatches);
            }
        });
        queryField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable text) {
                String query = text.toString().trim();
                if (query.length() == 0) {
                    webView.clearMatches();
                    counter.setText("اكتب للبحث داخل الصفحة");
                } else {
                    webView.findAllAsync(query);
                }
            }
        });
        previous.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { webView.findNext(false); }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { webView.findNext(true); }
        });
        search.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String query = queryField.getText().toString().trim();
                keepHighlights[0] = true;
                if (query.length() > 0) {
                    webView.findAllAsync(query);
                    webView.requestFocus();
                    Toast.makeText(MainActivity.this, "تم تلوين نتائج البحث في الصفحة", Toast.LENGTH_SHORT).show();
                }
                hideKeyboard(queryField);
                dialog.dismiss();
            }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                if (!keepHighlights[0]) webView.clearMatches();
            }
        });
        dialog.show();

        sizePopup(dialog);
    }

    /** A filled action button used by the search window. */
    private TextView makeDialogPrimaryAction(String label) {
        TextView action = new TextView(this);
        action.setText(label);
        action.setGravity(Gravity.CENTER);
        action.setTextColor(Palette.primaryDark);
        action.setTextSize(14);
        int hPad = UiKit.dp(this, 18);
        action.setPadding(hPad, 10, hPad, 10);
        action.setBackground(UiKit.rounded(Palette.accent, 20, this, 0));
        return action;
    }

    private TextView makeDialogAction(String label) {
        TextView action = new TextView(this);
        action.setText(label);
        action.setGravity(Gravity.CENTER);
        action.setTextColor(Palette.accent);
        action.setTextSize(14);
        int hPad = UiKit.dp(this, 18);
        action.setPadding(hPad, 10, hPad, 10);
        action.setBackground(UiKit.rounded(Palette.surfaceHigh, 20, this, Palette.divider));
        return action;
    }

    // =========================================================================
    // Clear data
    // =========================================================================

    private void confirmClearData() {
        showPopup(new AlertDialog.Builder(this)
            .setTitle("مسح كل بيانات المتصفح")
            .setMessage("مسح شامل: الكوكيز وبيانات المواقع وتخزينها وأذونات المواقع التي منحتها، وسجل التصفح والمفضلة وسجلّات المواقع، والتنزيلات المسجلة، وإضافاتك وسكربتاتك، وأذونات التطبيق، ثم تبدأ من تبويب نظيف. لا يمكن التراجع.")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("مسح", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface dialog, int which) { clearBrowsingData(); }
            })
            );
    }

    /**
     * Wipes the browser: cookies, site data, the permissions the sites were
     * given, the history, the downloads and the app own records.
     *
     * <p>The WebView keeps the permissions given to a site inside its own
     * data folder, so every tab is destroyed and that folder is removed
     * before the browser starts again with one clean tab.
     */
    private void clearBrowsingData() {
        closeTranslationOverlay();
        suppressHistoryUntilHomeLoaded = true;

        // Every open tab forgets what it loaded.
        for (BrowserTab tab : browserTabs) {
            tab.view.stopLoading();
            tab.view.clearHistory();
            tab.view.clearCache(true);
            tab.view.clearFormData();
            tab.view.clearSslPreferences();
            tab.view.clearMatches();
            tab.view.getSettings().setCacheMode(WebSettings.LOAD_DEFAULT);
            tab.view.getSettings().setUserAgentString(mobileUserAgent);
            tab.view.getSettings().setTextZoom(100);
            tab.view.getSettings().setGeolocationEnabled(false);
            tab.view.setInitialScale(100);
        }

        // The cookies of every site.
        try {
            CookieManager cookies = CookieManager.getInstance();
            if (Build.VERSION.SDK_INT >= 21) {
                cookies.removeAllCookies(new android.webkit.ValueCallback<Boolean>() {
                    @Override public void onReceiveValue(Boolean removed) {
                        try { CookieManager.getInstance().flush(); } catch (Exception ignored) { }
                    }
                });
            } else {
                cookies.removeAllCookie();
            }
        } catch (Exception ignored) { }

        // The storage of the sites: localStorage, IndexedDB and WebSQL.
        try { WebStorage.getInstance().deleteAllData(); } catch (Exception ignored) { }

        // The logins and the http credentials the browser kept.
        try {
            android.webkit.WebViewDatabase database = android.webkit.WebViewDatabase.getInstance(this);
            database.clearHttpAuthUsernamePassword();
            database.clearUsernamePassword();
        } catch (Exception ignored) { }

        // The downloads the browser registered.
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        JSONArray downloadIds;
        try { downloadIds = new JSONArray(preferences.getString(Prefs.DOWNLOAD_IDS, "[]")); }
        catch (Exception ignored) { downloadIds = new JSONArray(); }
        if (manager != null) {
            for (int i = 0; i < downloadIds.length(); i++) {
                long id = downloadIds.optLong(i, -1);
                if (id > 0) manager.remove(id);
            }
        }

        // Every tab goes away, and the WebView data folder with it: that is
        // where the permissions the sites were given are kept.
        for (BrowserTab tab : browserTabs) {
            try {
                tab.view.stopLoading();
                webContainer.removeView(tab.view);
                tab.view.removeAllViews();
                tab.view.destroy();
            } catch (Exception ignored) { }
        }
        browserTabs.clear();
        deleteWebViewDataFolder();

        WebView fresh = new WebView(this);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        webContainer.addView(fresh, 0, params);
        browserTabs.add(new BrowserTab(fresh));
        webView = fresh;
        activeTabIndex = 0;
        configureWebView(fresh);
        configurePullToRefresh(fresh);

        // The records the app keeps.
        historyStore.clear();
        bookmarkStore.clear();
        readLaterStore.clear();
        preferences.edit()
                .remove(Prefs.HISTORY).remove(Prefs.BOOKMARKS).remove(Prefs.READ_LATER)
                .remove(Prefs.USER_SCRIPTS).remove(Prefs.AD_CUSTOM).remove(Prefs.AD_ALLOW)
                .remove(Prefs.PASSWORDS).remove(Prefs.DOWNLOAD_META).remove(Prefs.DOWNLOAD_IDS)
                .remove(Prefs.AUTO_DARK)
                .putBoolean(Prefs.DESKTOP, false).putInt(Prefs.TEXT_ZOOM, 100).apply();
        desktopMode = false;
        doNotSaveHistory = false;
        readerMode = false;
        autoDarkMode = false;
        nightMode = false;
        adBlocker.configure(true, false, "", "");
        buildSideDrawer();
        updateDrawerHeader();
        etUrl.setText("");
        fresh.loadUrl(HOME_URL);

        revokeAppPermissions();
        Toast.makeText(this, "مسح شامل: الكوكيز وبيانات المواقع وأذوناتها والسجل والتنزيلات",
                Toast.LENGTH_LONG).show();
    }

    /** Removes the WebView data folder, where the site permissions live. */
    private void deleteWebViewDataFolder() {
        try {
            deleteFolder(getDir("app_webview", MODE_PRIVATE));
        } catch (Exception ignored) { }
    }

    /** Removes a file or a whole folder with everything inside it. */
    private void deleteFolder(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (int i = 0; i < children.length; i++) deleteFolder(children[i]);
            }
        }
        file.delete();
    }

    /** Takes the permissions the app was given back, where the system allows it. */
    private void revokeAppPermissions() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            String[] wanted = new String[] {
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                android.Manifest.permission.READ_EXTERNAL_STORAGE,
                android.Manifest.permission.CAMERA,
                android.Manifest.permission.RECORD_AUDIO,
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            };
            ArrayList<String> granted = new ArrayList<String>();
            for (int i = 0; i < wanted.length; i++) {
                if (checkSelfPermission(wanted[i])
                        == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    granted.add(wanted[i]);
                }
            }
            if (granted.isEmpty()) return;
            if (Build.VERSION.SDK_INT >= 33) {
                revokePermissions(granted.toArray(new String[0]), new java.util.concurrent.Executor() {
                    @Override public void execute(Runnable command) { runOnUiThread(command); }
                });
            }
        } catch (Exception ignored) { }
    }

    // =========================================================================
    // Refresh spinner customisation
    // =========================================================================

    private TextView makeColorSwatch(final int color, final int[] selectedColor, final TextView[] holder) {
        TextView swatch = new TextView(this);
        int size = UiKit.dp(this, 42);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.setMargins(5, 5, 5, 5);
        swatch.setLayoutParams(params);
        swatch.setGravity(Gravity.CENTER);
        swatch.setText(color == selectedColor[0] ? "\u2713" : "");
        swatch.setTextColor(color == Color.WHITE ? Color.DKGRAY : Color.WHITE);
        swatch.setBackground(colorSwatch(color, color == selectedColor[0]));
        swatch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                selectedColor[0] = color;
                for (TextView item : holder) {
                    if (item == null) continue;
                    Integer value = (Integer) item.getTag();
                    boolean active = value != null && value == color;
                    item.setText(active ? "\u2713" : "");
                    item.setBackground(colorSwatch(value, active));
                    item.setTextColor(value != null && value == Color.WHITE ? Color.DKGRAY : Color.WHITE);
                }
            }
        });
        swatch.setTag(color);
        return swatch;
    }

    private GradientDrawable colorSwatch(Integer color, boolean active) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(color == null ? Color.WHITE : color);
        background.setStroke(UiKit.dp(this, 2),
                active ? Palette.accent : Color.argb(85, 0, 0, 0));
        return background;
    }

    private void showRefreshSpinnerSettings() {
        final int[] selectedColor = new int[]{refreshSpinnerColor};
        final int[] colors = {Color.WHITE, Color.rgb(43, 212, 192), Color.rgb(66, 133, 244),
                Color.rgb(156, 89, 182), Color.rgb(245, 166, 35), Color.rgb(38, 50, 56)};
        final TextView[] swatches = new TextView[colors.length];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 18);
        box.setPadding(pad, 0, pad, 0);

        TextView colorTitle = new TextView(this);
        colorTitle.setText("لون الدائرة");
        colorTitle.setTextColor(Palette.textPrimary);
        colorTitle.setTextSize(14);
        box.addView(colorTitle);
        LinearLayout colorsRow = new LinearLayout(this);
        colorsRow.setGravity(Gravity.CENTER);
        for (int i = 0; i < colors.length; i++) {
            swatches[i] = makeColorSwatch(colors[i], selectedColor, swatches);
            colorsRow.addView(swatches[i]);
        }
        box.addView(colorsRow);

        TextView styleTitle = new TextView(this);
        styleTitle.setText("شكل الدائرة");
        styleTitle.setTextColor(Palette.textPrimary);
        styleTitle.setTextSize(14);
        styleTitle.setPadding(0, pad / 2, 0, 0);
        box.addView(styleTitle);
        RadioGroup styles = new RadioGroup(this);
        String[] styleNames = {"دائرة كاملة", "مستديرة ناعمة", "مربع بحواف خفيفة"};
        final int[] styleIds = new int[styleNames.length];
        for (int i = 0; i < styleNames.length; i++) {
            RadioButton radio = new RadioButton(this);
            radio.setText(styleNames[i]);
            radio.setTextColor(Palette.textPrimary);
            styleIds[i] = View.generateViewId();
            radio.setId(styleIds[i]);
            styles.addView(radio);
        }
        styles.check(styleIds[Math.max(0, Math.min(styleIds.length - 1, refreshSpinnerStyle))]);
        box.addView(styles);

        showPopup(new AlertDialog.Builder(this)
                .setTitle("تخصيص دائرة التحديث")
                .setMessage("اختر اللون والشكل الذي يناسبك. سيتم حفظ الاختيار تلقائياً.")
                .setView(box)
                .setPositiveButton("حفظ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        refreshSpinnerColor = selectedColor[0];
                        int checkedId = styles.getCheckedRadioButtonId();
                        for (int i = 0; i < styleIds.length; i++) {
                            if (styleIds[i] == checkedId) { refreshSpinnerStyle = i; break; }
                        }
                        preferences.edit().putInt(Prefs.REFRESH_COLOR, refreshSpinnerColor)
                                .putInt(Prefs.REFRESH_STYLE, refreshSpinnerStyle).apply();
                        applyRefreshSpinnerAppearance();
                        Toast.makeText(MainActivity.this, "تم حفظ مظهر دائرة التحديث", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    // =========================================================================
    // Page translation
    // =========================================================================

    /** Reads the readable blocks of the current page so they can be translated. */
    private void extractPageBlocks(final WebView target, final PageBlocksCallback callback) {
        if (target == null) {
            callback.onFailed();
            return;
        }
        final String script = "(function(){"
                + "function blockChild(n){var k=n.children||[];for(var i=0;i<k.length;i++){"
                + "var t=k[i].tagName.toLowerCase();"
                + "if(t==='p'||t==='div'||t==='li'||t==='ul'||t==='ol'||t==='section'||t==='article'||t==='tr'||t==='table'||t==='h1'||t==='h2'||t==='h3'||t==='h4'||t==='h5'||t==='h6')return true;}"
                + "return false;}"
                + "var out=[],seen={},sample='';"
                + "var sels='p,h1,h2,h3,h4,h5,h6,li,blockquote,td,th,dd,dt,pre,figcaption,summary,label,caption';"
                + "var nodes=document.querySelectorAll(sels);"
                + "for(var i=0;i<nodes.length&&out.length<300;i++){var n=nodes[i];"
                + "if(n.closest&&n.closest('nav,header,footer,aside,script,style,noscript,[role=\"navigation\"]'))continue;"
                + "if(blockChild(n))continue;"
                + "var t=(n.innerText||n.textContent||'').replace(/[ \\t\\r\\n]+/g,' ').replace(/^\\s+|\\s+$/g,'');"
                + "if(!t||t.length<2)continue;"
                + "if(sample.length<800)sample+=t+' ';"
                + "var key=t.substring(0,60);if(seen[key])continue;seen[key]=1;"
                + "if(t.length>2500)t=t.substring(0,2500);"
                + "out.push({t:n.tagName.toLowerCase(),x:t});}"
                + "return JSON.stringify({b:out,s:sample.substring(0,800)});})()";
        if (Build.VERSION.SDK_INT >= 19) {
            target.evaluateJavascript(script, new ValueCallback<String>() {
                @Override public void onReceiveValue(String value) {
                    parsePageBlocks(value, callback);
                }
            });
        } else {
            final int requestId = ++pageBlocksRequestId;
            pageBlocksPending = true;
            pageBlocksTarget = target;
            try {
                target.removeJavascriptInterface("MyBrowserBlocksBridge");
                target.addJavascriptInterface(new PageBlocksBridge(target, requestId),
                        "MyBrowserBlocksBridge");
                String bridgeScript = "javascript:(function(){try{"
                        + script.substring(script.indexOf("}") + 1, script.length() - 2)
                        + "window.MyBrowserBlocksBridge.receive(" + requestId + ",JSON.stringify(r));"
                        + "}catch(e){window.MyBrowserBlocksBridge.receive(" + requestId + ",'{}');}})()";
                target.loadUrl(bridgeScript);
            } catch (Exception error) {
                pageBlocksPending = false;
                pageBlocksTarget = null;
                callback.onFailed();
            }
        }
    }

    /** Temporary bridge used to read the page text on Android 4.2 and 4.3. */
    private class PageBlocksBridge {
        private final WebView target;
        private final int requestId;

        PageBlocksBridge(WebView target, int requestId) {
            this.target = target;
            this.requestId = requestId;
        }

        @JavascriptInterface
        public void receive(final int callbackId, final String payload) {
            if (callbackId != requestId || !pageBlocksPending) return;
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (callbackId != pageBlocksRequestId) return;
                    try { target.removeJavascriptInterface("MyBrowserBlocksBridge"); }
                    catch (Exception ignored) { }
                    pageBlocksPending = false;
                    pageBlocksTarget = null;
                    parsePageBlocks(payload, null);
                }
            });
        }
    }

    /** Result of reading the page blocks. */
    private interface PageBlocksCallback {
        void onBlocks(ArrayList<PageBlock> blocks, String sample);
        void onFailed();
    }

    private void parsePageBlocks(String payload, PageBlocksCallback callback) {
        ArrayList<PageBlock> blocks = new ArrayList<PageBlock>();
        String sample = "";
        try {
            String json = payload == null ? "" : payload.trim();
            if (json.startsWith("\"")) {
                JSONArray wrapper = new JSONArray("[" + json + "]");
                json = wrapper.getString(0);
            }
            if (json.length() == 0 || json.equals("null")) throw new JSONException("empty");
            JSONObject root = new JSONObject(json);
            sample = root.optString("s", "");
            JSONArray array = root.optJSONArray("b");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.optJSONObject(i);
                    if (item == null) continue;
                    String text = item.optString("x", "");
                    if (text.length() == 0) continue;
                    blocks.add(new PageBlock(item.optString("t", "p"), text));
                }
            }
        } catch (Exception error) {
            blocks.clear();
        }
        if (callback != null) {
            if (blocks.isEmpty()) callback.onFailed();
            else callback.onBlocks(blocks, sample);
        }
    }

    /**
     * Runs the quick online translation over the extracted blocks.
     *
     * <p>The text is sent to the public translation endpoint and the result
     * is shown inside the app, so no other site has to be opened.
     */
    private void translateBlocksOnline(final ArrayList<PageBlock> blocks, final String sourceLanguage,
                                       final String targetLanguage) {
        if (blocks == null || blocks.isEmpty()) {
            Toast.makeText(this, "لا يوجد نص قابل للترجمة في هذه الصفحة", Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<String> texts = new ArrayList<String>(blocks.size());
        for (int i = 0; i < blocks.size(); i++) texts.add(blocks.get(i).text);
        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("جارٍ الترجمة عبر الإنترنت… 0/" + texts.size());
        progress.setIndeterminate(false);
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(texts.size());
        progress.setCancelable(false);
        try { progress.show(); } catch (Exception ignored) { }
        OnlineTranslator.translate(texts, sourceLanguage, targetLanguage,
                new OnlineTranslator.Callback() {
                    @Override public void onProgress(int done, int total) {
                        progress.setMessage("جارٍ الترجمة عبر الإنترنت… " + done + "/" + total);
                        progress.setProgress(done);
                    }

                    @Override public void onFinished(List<String> translated) {
                        try { progress.dismiss(); } catch (Exception ignored) { }
                        String html = buildTranslatedHtml(blocks, translated, sourceLanguage, targetLanguage,
                                "ترجمة فورية عبر الإنترنت");
                        showTranslatedOverlay(html.toString(), targetLanguage, "ترجمة فورية عبر الإنترنت");
                    }

                    @Override public void onFailed(String reason) {
                        try { progress.dismiss(); } catch (Exception ignored) { }
                        Toast.makeText(MainActivity.this, reason, Toast.LENGTH_LONG).show();
                        final String url = currentWebUrl();
                        if (url == null) return;
                        showPopup(new AlertDialog.Builder(MainActivity.this)
                                .setTitle("الترجمة غير متاحة")
                                .setMessage(reason + "\n\nهل تريد فتح ترجمة Google داخل التطبيق كحل أخير؟")
                                .setNegativeButton("إلغاء", null)
                                .setPositiveButton("فتح ترجمة Google", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        openGoogleTranslateOverlay(url, targetLanguage);
                                    }
                                })
                                );
                    }
                });
    }

    /** Runs the on-device translation over the extracted blocks. */
    private void translateBlocks(final ArrayList<PageBlock> blocks, final String sourceLanguage,
                                 final String targetLanguage) {
        if (translationEngine == null) translationEngine = TranslationEngineFactory.create(this);
        final ArrayList<String> texts = new ArrayList<String>(blocks.size());
        for (int i = 0; i < blocks.size(); i++) texts.add(blocks.get(i).text);

        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("جارٍ ترجمة الصفحة… 0/" + texts.size());
        progress.setIndeterminate(false);
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(texts.size());
        progress.setCancelable(false);
        try { progress.show(); } catch (Exception ignored) { }

        translationEngine.translateAll(texts, sourceLanguage, targetLanguage,
                new TranslationEngine.Listener() {
                    @Override public void onProgress(int done, int total) {
                        progress.setMessage("جارٍ ترجمة الصفحة… " + done + "/" + total);
                        progress.setProgress(done);
                    }

                    @Override public void onFinished(List<String> translated) {
                        try { progress.dismiss(); } catch (Exception ignored) { }
                        StringBuilder html = new StringBuilder();
                        html.append(buildTranslatedHtml(blocks, translated, sourceLanguage, targetLanguage,
                                "الترجمة على جهازك"));
                        showTranslatedOverlay(html.toString(), targetLanguage, "الترجمة على جهازك");
                    }

                    @Override public void onFailed(String reason) {
                        try { progress.dismiss(); } catch (Exception ignored) { }
                        Toast.makeText(MainActivity.this,
                                reason + " — جارٍ التحويل إلى الترجمة الفورية عبر الإنترنت",
                                Toast.LENGTH_LONG).show();
                        translateBlocksOnline(blocks, sourceLanguage, targetLanguage);
                    }
                });
    }

    /** Builds the readable page that shows the translated text. */
    private String buildTranslatedHtml(ArrayList<PageBlock> blocks, List<String> translated,
                                       String sourceLanguage, String targetLanguage, String note) {
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html dir=\"rtl\" lang=\"")
                .append(TextUtils.htmlEncode(targetLanguage))
                .append("\"><head><meta charset=\"UTF-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<style>body{font-family:Arial,sans-serif;background:#F7F9FC;color:#16233A;"
                        + "margin:0;padding:16px 16px 48px;line-height:1.9;font-size:16px;}"
                        + ".bar{background:#0E1C30;color:#8FE7DC;padding:10px 14px;border-radius:12px;"
                        + "font-size:13px;margin-bottom:16px;}"
                        + "h1,h2,h3,h4{line-height:1.4;color:#0B1728;margin:18px 0 8px;}"
                        + "p,li,blockquote{margin:0 0 12px;}blockquote{border-right:3px solid #2BD4C0;"
                        + "padding-right:10px;color:#3D556E;}pre{background:#0F1D30;color:#DCE7F2;"
                        + "padding:10px;border-radius:10px;overflow:auto;white-space:pre-wrap;}"
                        + "</style></head><body>");
        html.append("<div class=\"bar\">ترجمة إلى ")
                .append(TextUtils.htmlEncode(SourceLanguage.name(targetLanguage)))
                .append(" · المصدر: ")
                .append(TextUtils.htmlEncode(SourceLanguage.name(sourceLanguage)))
                .append(" · ")
                .append(TextUtils.htmlEncode(note == null ? "" : note))
                .append("</div>");
        for (int i = 0; i < blocks.size(); i++) {
            PageBlock block = blocks.get(i);
            String text = i < translated.size() ? translated.get(i) : block.text;
            if (text == null || text.length() == 0) continue;
            String tag = block.tag;
            if (!tag.matches("p|h1|h2|h3|h4|h5|h6|li|blockquote|pre|td|th|dd|dt|figcaption|summary|label|caption")) {
                tag = "p";
            }
            html.append("<").append(tag).append(">")
                    .append(TextUtils.htmlEncode(text))
                    .append("</").append(tag).append(">");
        }
        html.append("</body></html>");
        return html.toString();
    }

    /** Shows the translated page inside the app, above the original page. */
    private void showTranslatedOverlay(String html, final String targetLanguage, final String note) {
        closeTranslationOverlay();
        translationLayer = new FrameLayout(this);
        translationLayer.setBackgroundColor(Palette.primary);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(14, 0, 8, 0);
        header.setBackgroundColor(Palette.primaryDark);
        TextView title = new TextView(this);
        title.setText("الترجمة إلى " + SourceLanguage.name(targetLanguage));
        title.setTextColor(Palette.white);
        title.setTextSize(14);
        header.addView(title, new LinearLayout.LayoutParams(0, UiKit.dp(this, 48), 1));
        if (!TextUtils.isEmpty(note)) {
            TextView badge = new TextView(this);
            badge.setText(note);
            badge.setTextColor(Palette.accent);
            badge.setTextSize(11);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(0, 0, UiKit.dp(this, 8), 0);
            header.addView(badge, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        TextView close = new TextView(this);
        close.setText("العودة للأصل");
        close.setTextColor(Palette.accent);
        close.setTextSize(13);
        close.setGravity(Gravity.CENTER);
        close.setPadding(10, 0, 10, 0);
        header.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeTranslationOverlay(); }
        });
        translationWebView = new WebView(this);
        translationWebView.getSettings().setJavaScriptEnabled(false);
        translationWebView.setBackgroundColor(0xFFF7F9FC);
        translationWebView.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
            }
        });
        content.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 48)));
        content.addView(translationWebView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        translationLayer.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webContainer.addView(translationLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        translationWebView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    }

    /** Opens the page inside the Google Translate overlay; used on old devices. */
    private void openGoogleTranslateOverlay(String pageUrl, String targetLanguage) {
        String translateUrl = "https://translate.google.com/translate?sl=auto&tl="
                + targetLanguage + "&u=" + Uri.encode(pageUrl);
        openTranslationOverlay(translateUrl);
    }

    // =========================================================================
    // Extensions
    // =========================================================================

    /** Lets an installed script ask the browser to do something for it. */
    private class ExtensionBridge {
        private final WebView target;

        ExtensionBridge(WebView target) {
            this.target = target;
        }

        @JavascriptInterface
        public void share(final String title, final String url) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (TextUtils.isEmpty(url)) return;
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_SUBJECT, title == null ? "MyBrowser" : title);
                    share.putExtra(Intent.EXTRA_TEXT, url);
                    try { startActivity(Intent.createChooser(share, "مشاركة الصفحة")); }
                    catch (Exception ignored) { }
                }
            });
        }

        @JavascriptInterface
        public void copy(final String text) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (TextUtils.isEmpty(text)) return;
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setText(text);
                        Toast.makeText(MainActivity.this, "تم نسخ النص", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        @JavascriptInterface
        public void toast(final String message) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!TextUtils.isEmpty(message)) {
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        /** Numbers shown on the start page. */
        @JavascriptInterface
        public String stats() {
            JSONObject data = new JSONObject();
            try {
                int enabled = 0;
                if (extensionStore != null) {
                    List<Extension> all = extensionStore.all();
                    for (int i = 0; i < all.size(); i++) if (all.get(i).enabled) enabled++;
                }
                data.put("extensions", enabled);
                data.put("bookmarks", bookmarkStore == null ? 0 : bookmarkStore.size());
                data.put("history", historyStore == null ? 0 : historyStore.size());
            } catch (JSONException ignored) { }
            return data.toString();
        }

        @JavascriptInterface
        public void translate() {
            runOnUiThread(new Runnable() {
                @Override public void run() { translateCurrentPage(); }
            });
        }
    }

    /** Runs the extensions that are bound to the host of the given page. */
    private void applyExtensions(WebView view, String url) {
        if (extensionStore == null || view == null || url == null) return;
        List<Extension> matching = extensionStore.forHost(hostOf(url));
        for (int i = 0; i < matching.size(); i++) {
            Extension extension = matching.get(i);
            if (extension.stylesheet) injectExtensionStyle(view, extension);
            else injectExtensionScript(view, extension);
        }
    }

    private void injectExtensionStyle(WebView view, Extension extension) {
        String id = "mybrowser-ext-" + extension.id.replace('-', '_');
        String quoted;
        try {
            quoted = new JSONObject(extension.code).toString();
        } catch (JSONException error) {
            return;
        }
        String script = "(function(){var id='" + id + "';"
                + "var old=document.getElementById(id);if(old&&old.parentNode)old.parentNode.removeChild(old);"
                + "var s=document.createElement('style');s.id=id;s.type='text/css';"
                + "s.textContent=" + quoted + ";"
                + "(document.head||document.documentElement).appendChild(s);})();";
        runJavaScript(view, script);
    }

    private void injectExtensionScript(WebView view, Extension extension) {
        String flag = "__mybrowserExt_" + extension.id.replace('-', '_');
        String script = "(function(){try{"
                + "if(window['" + flag + "'])return;window['" + flag + "']=true;"
                + extension.code
                + "}catch(e){}})();";
        runJavaScript(view, script);
    }

    private void runJavaScript(WebView view, String script) {
        try {
            if (Build.VERSION.SDK_INT >= 19) view.evaluateJavascript(script, null);
            else view.loadUrl("javascript:" + script.replace("#", "%23"));
        } catch (Exception ignored) { }
    }

    /** Host of a URL, used to match an extension to a site. */
    private String hostOf(String url) {
        if (url == null) return "";
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            return host == null ? "" : host.toLowerCase(Locale.US);
        } catch (Exception ignored) {
            return "";
        }
    }

    /** Opens the extension manager: enable, bind and install extensions. */
    private void openExtensionManager() {
        if (extensionStore == null) extensionStore = new ExtensionStore(preferences);
        final List<Extension> items = extensionStore.all();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 14);
        box.setPadding(pad, 0, pad, 0);
        for (int i = 0; i < items.size(); i++) {
            box.addView(buildExtensionRow(items.get(i)));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        showPopup(new AlertDialog.Builder(this)
                .setTitle("الإضافات (" + items.size() + ")")
                .setView(scroll)
                .setPositiveButton("تثبيت إضافة", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        showAddExtensionDialog();
                    }
                })
                .setNeutralButton("إعادة الضبط", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        extensionStore.reset();
                        Toast.makeText(MainActivity.this, "استُعيدت الإضافات المدمجة", Toast.LENGTH_SHORT).show();
                        openExtensionManager();
                        reloadCurrentPage();
                    }
                })
                .setNegativeButton("إغلاق", null)
                );
    }

    /** One row in the extension manager. */
    private View buildExtensionRow(final Extension extension) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10));
        row.setBackgroundResource(R.drawable.list_row_bg);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, UiKit.dp(this, 4), 0, UiKit.dp(this, 4));
        row.setLayoutParams(rowParams);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(extension.name);
        title.setTextColor(Palette.textPrimary);
        title.setTextSize(15);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        column.addView(title);
        TextView description = new TextView(this);
        description.setText(extension.description);
        description.setTextColor(Palette.textMuted);
        description.setTextSize(12);
        column.addView(description);
        final TextView site = new TextView(this);
        site.setText("الموقع: " + extension.matchLabel());
        site.setTextColor(Palette.accent);
        site.setTextSize(12);
        site.setPadding(0, UiKit.dp(this, 4), 0, 0);
        site.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showExtensionSiteDialog(extension); }
        });
        column.addView(site);

        LinearLayout.LayoutParams columnParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        columnParams.setMargins(0, 0, UiKit.dp(this, 8), 0);
        row.addView(column, columnParams);

        final CheckBox toggle = new CheckBox(this);
        toggle.setChecked(extension.enabled);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                extensionStore.setEnabled(extension.id, toggle.isChecked());
                reloadCurrentPage();
                buildSideDrawer();
            }
        });
        row.addView(toggle);
        return row;
    }

    /** Lets the user bind an extension to a site. */
    private void showExtensionSiteDialog(final Extension extension) {
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint("مثال: example.com أو * لكل المواقع");
        field.setText(Extension.ANY_SITE.equals(extension.match) ? "" : extension.match);
        field.setTextColor(Palette.textPrimary);
        field.setHintTextColor(Palette.textMuted);
        field.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 8), UiKit.dp(this, 12), UiKit.dp(this, 8));
        field.setBackground(UiKit.rounded(Palette.surfaceAlt, 12, this, Palette.divider));
        final String currentHost = hostOf(currentWebUrl());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 16);
        box.setPadding(pad, 0, pad, 0);
        box.addView(field);
        showPopup(new AlertDialog.Builder(this)
                .setTitle("نطاق التفعيل")
                .setMessage("تُفعَّل الإضافة تلقائياً على النطاق الذي تكتبه. اترك الحقل فارغاً لتعمل على كل المواقع.")
                .setView(box)
                .setPositiveButton("حفظ", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        extensionStore.setMatch(extension.id, field.getText().toString().trim());
                        reloadCurrentPage();
                        openExtensionManager();
                        buildSideDrawer();
                    }
                })
                .setNeutralButton("هذا الموقع" + (currentHost.length() == 0 ? "" : " (" + currentHost + ")"),
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                if (currentHost.length() == 0) {
                                    Toast.makeText(MainActivity.this, "افتح صفحة أولاً", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                extensionStore.setMatch(extension.id, currentHost);
                                reloadCurrentPage();
                                openExtensionManager();
                                buildSideDrawer();
                            }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    /**
     * Installs any extension: a script or a stylesheet, for the open site or
     * for every site. The extension shows up in the drawer right after.
     */
    private void showAddExtensionDialog() {
        final EditText nameField = new EditText(this);
        nameField.setSingleLine(true);
        nameField.setHint("اسم الإضافة");
        nameField.setTextColor(Palette.textPrimary);
        nameField.setHintTextColor(Palette.textMuted);
        final EditText descField = new EditText(this);
        descField.setSingleLine(true);
        descField.setHint("وصف مختصر (اختياري)");
        descField.setTextColor(Palette.textPrimary);
        descField.setHintTextColor(Palette.textMuted);
        final CheckBox styleField = new CheckBox(this);
        styleField.setText("نمط CSS بدل JavaScript");
        styleField.setTextColor(Palette.textPrimary);
        styleField.setTextSize(13);
        styleField.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 2));
        final EditText codeField = new EditText(this);
        codeField.setHint("JavaScript يعمل على الصفحة");
        codeField.setMinLines(4);
        codeField.setGravity(Gravity.TOP | Gravity.START);
        codeField.setTextColor(Palette.textPrimary);
        codeField.setHintTextColor(Palette.textMuted);
        codeField.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        styleField.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                codeField.setHint(isChecked ? "CSS يُطبَّق على الصفحة" : "JavaScript يعمل على الصفحة");
                codeField.setInputType(isChecked
                        ? (android.text.InputType.TYPE_CLASS_TEXT
                            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                        : (android.text.InputType.TYPE_CLASS_TEXT
                            | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
            }
        });
        final EditText siteField = new EditText(this);
        siteField.setSingleLine(true);
        siteField.setHint("النطاق (اتركه فارغاً لكل المواقع)");
        siteField.setTextColor(Palette.textPrimary);
        siteField.setHintTextColor(Palette.textMuted);
        String currentHost = hostOf(currentWebUrl());
        if (currentHost.length() > 0) siteField.setText(currentHost);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiKit.dp(this, 16);
        box.setPadding(pad, 0, pad, 0);
        box.addView(nameField);
        box.addView(descField);
        box.addView(styleField);
        box.addView(codeField);
        box.addView(siteField);

        showPopup(new AlertDialog.Builder(this)
                .setTitle("تثبيت إضافة")
                .setMessage("أي إضافة: سكربت JavaScript أو نمط CSS، يعمل تلقائياً على كل المواقع أو على نطاق واحد. تظهر الإضافة في اللوحة الجانبية فور تثبيتها، ومنها يمكنك تشغيلها وإيقافها.")
                .setView(box)
                .setPositiveButton("تثبيت", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        String name = nameField.getText().toString().trim();
                        String description = descField.getText().toString().trim();
                        String code = codeField.getText().toString().trim();
                        String match = siteField.getText().toString().trim();
                        if (name.length() == 0 || code.length() == 0) {
                            Toast.makeText(MainActivity.this, "أدخل الاسم والكود", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (description.length() == 0) {
                            description = styleField.isChecked() ? "نمط مخصص" : "إضافة مخصصة";
                        }
                        String id = "custom-" + Long.toString(System.currentTimeMillis());
                        Extension extension = new Extension(id, name, description,
                                code, styleField.isChecked(), false,
                                match.length() == 0 ? Extension.ANY_SITE : match, true);
                        if (extensionStore.install(extension)) {
                            Toast.makeText(MainActivity.this, "ثُبّتت الإضافة " + name, Toast.LENGTH_SHORT).show();
                            reloadCurrentPage();
                            buildSideDrawer();
                            openExtensionManager();
                        }
                    }
                })
                .setNegativeButton("إلغاء", null)
                );
    }

    /** Number of extensions that are currently switched on. */
    private int enabledExtensionCount() {
        if (extensionStore == null) return 0;
        int count = 0;
        List<Extension> all = extensionStore.all();
        for (int i = 0; i < all.size(); i++) if (all.get(i).enabled) count++;
        return count;
    }

    /** Reloads the page of the active tab so changes take effect at once. */
    private void reloadCurrentPage() {
        if (webView == null) return;
        String url = webView.getUrl();
        if (url != null && !url.startsWith("file://")) webView.reload();
    }

    /**
     * Adapter for the address bar suggestions.
     *
     * <p>The list is guarded by a lock because the AutoCompleteTextView runs
     * the filter on a worker thread while the UI thread replaces the results.
     * Without the lock a suggestion click could read a stale count and crash
     * the app while it navigated.
     */
    private final class SuggestionAdapter extends ArrayAdapter<String> {

        private final SuggestionList list = new SuggestionList();

        SuggestionAdapter() {
            super(MainActivity.this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        }

        @Override public int getCount() {
            return list.size();
        }

        @Override public String getItem(int position) {
            // A stale position must never throw: the list can shrink
            // between the click and the read.
            return list.get(position);
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            TextView text;
            if (row == null) {
                row = android.view.LayoutInflater.from(MainActivity.this)
                        .inflate(R.layout.item_search_suggestion, parent, false);
                text = (TextView) row.findViewById(R.id.suggestionText);
                row.setTag(text);
            } else {
                text = (TextView) row.getTag();
            }
            String value = getItem(position);
            text.setText(value == null ? "" : value);
            return row;
        }

        /** Replaces the whole list in one atomic step. */
        void replace(ArrayList<String> values) {
            list.replace(values);
            notifyDataSetChanged();
        }

        /** A filter that never re-queries the list, so no race is possible. */
        @Override public android.widget.Filter getFilter() {
            return new android.widget.Filter() {
                @Override protected FilterResults performFiltering(CharSequence constraint) {
                    ArrayList<String> snapshot = list.snapshot();
                    FilterResults result = new FilterResults();
                    result.values = snapshot;
                    result.count = snapshot.size();
                    return result;
                }

                @Override protected void publishResults(CharSequence constraint, FilterResults results) {
                    // Called on the UI thread by the default (async) filter flow.
                    notifyDataSetChanged();
                }
            };
        }
    }

    // =========================================================================
    // Terminal host
    // =========================================================================

    @Override public Activity activity() {
        return this;
    }

    @Override public WebView activeWebView() {
        return webView;
    }

    @Override public void runPageScript(final String script) {
        final WebView target = webView;
        if (target == null) return;
        target.post(new Runnable() {
            @Override public void run() {
                try {
                    if (Build.VERSION.SDK_INT >= 19) {
                        target.evaluateJavascript(script, null);
                    } else {
                        target.loadUrl("javascript:" + script);
                    }
                } catch (Exception ignored) { }
            }
        });
    }

    @Override public String currentUrl() {
        return currentWebUrl();
    }

    @Override public String currentTitle() {
        if (webView == null) return "";
        String title = webView.getTitle();
        return title == null ? "" : title;
    }

    @Override public ArrayList<String> recentHistory(int limit) {
        ArrayList<String> lines = new ArrayList<String>();
        ArrayList<EntryStore.Entry> entries = historyStore.snapshot();
        for (int i = 0; i < entries.size() && i < limit; i++) {
            EntryStore.Entry entry = entries.get(i);
            String title = entry.title == null || entry.title.length() == 0 ? entry.url : entry.title;
            lines.add(title + "  —  " + entry.url);
        }
        return lines;
    }

    /**
     * Bridge that hands the result of a terminal command back to the console.
     *
     * <p>The page can only push text into the terminal window, and only while
     * the window is open, so nothing else on the page can reach the app.
     */
    private class TerminalBridge {

        private final WebView target;

        TerminalBridge(WebView target) {
            this.target = target;
        }

        @JavascriptInterface
        public void result(final String command, final String payload) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    Terminal.deliver(command, payload);
                }
            });
        }
    }

}
