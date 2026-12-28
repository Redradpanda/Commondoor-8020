package com.nlevidev.webviewintent;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import java.util.Objects;

public class MainActivity extends AppCompatActivity {

    private static final int FILE_CHOOSER_REQUEST_CODE = 1001;

    private static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

    private static final String[] blacklistAny = {
        // Social media
        "instagram.com",
        "facebook.com",
        "fb.com",
        "fb.watch",
        "threads.net",
        "x.com",
        "twitter.com",
        "tiktok.com",
        "snapchat.com",
        "pinterest.com",
        "tumblr.com",
        "mastodon.social",
        "bsky.app",
        "bluesky.com",

        // Video and streaming social platforms
        "youtube.com",
        "youtu.be",
        "youtube-nocookie.com",
        "twitch.tv",
        "kick.com",
        "newgrounds.com",
        "bilibili.com",
        "bilibili.tv",
        "douyin.com",

        // Search engines
        "bing.com",
        "yahoo.com",
        "duckduckgo.com",
        "search.brave.com",
        "yandex.com",
        "yandex.ru",
        "baidu.com",
        "ecosia.org",
        "startpage.com",
        "qwant.com",
        "searx.org",
        "swisscows.com",
        "ask.com",
        "aol.com"
    };

    private static final String[] blacklistPrefixes = {"", "http://", "https://", "www.", "http://www.", "https://www."};
    private static final String[] blacklistStart = {};
    private static final String[] whitelistStart = {"google.com/url?q="};

    private WebView webView;
    private ProgressBar progressBar;
    private TextView titleView;
    private String currentUrl = "";
    private String defaultUserAgent = "";
    private boolean desktopMode = false;
    private ValueCallback<Uri[]> fileUploadCallback;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), true);
        Objects.requireNonNull(getSupportActionBar()).hide();

        titleView = findViewById(R.id.actionbar_title);
        titleView.setOnClickListener(v -> copyUrlToClipboard());
        progressBar = findViewById(R.id.actionbar_progress);

        ImageButton backButton = findViewById(R.id.btn_back);
        if (backButton != null) {
            backButton.setOnClickListener(v -> {
                if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finish();
                }
            });
        }

        ImageButton menuButton = findViewById(R.id.btn_more);
        if (menuButton != null) {
            menuButton.setOnClickListener(this::showOverflowMenu);
        }

        webView = findViewById(R.id.webview);
        WebSettings settings = webView.getSettings();
        defaultUserAgent = settings.getUserAgentString();

        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        // Pinch zoom in/out and wide viewport scaling for non-mobile pages
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> filePathCallback,
                    FileChooserParams fileChooserParams) {
                if (fileUploadCallback != null) {
                    fileUploadCallback.onReceiveValue(null);
                }
                fileUploadCallback = filePathCallback;
                try {
                    Intent intent = fileChooserParams.createIntent();
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST_CODE);
                } catch (Exception e) {
                    fileUploadCallback = null;
                    return false;
                }
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                updateTitle(url);
                if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                updateTitle(url);
                if (progressBar != null) progressBar.setVisibility(View.GONE);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String urlStr = uri.toString();

                if (isBlacklisted(urlStr)) {
                    showBlockedPage(urlStr);
                    return true;
                }

                String scheme = uri.getScheme();
                if (scheme != null && (scheme.equals("http") || scheme.equals("https"))) {
                    view.loadUrl(urlStr);
                    return true;
                }
                try {
                    if (urlStr.startsWith("intent://")) {
                        Intent intent = Intent.parseUri(urlStr, Intent.URI_INTENT_SCHEME);
                        startActivity(intent);
                    } else {
                        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                        startActivity(intent);
                    }
                } catch (Exception ignored) {}
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                if (progressBar != null) progressBar.setVisibility(View.GONE);

                String failingUrl = request.getUrl().toString();
                String reason = error.getDescription() != null
                        ? error.getDescription().toString()
                        : "Connection failed";
                showErrorPage(failingUrl, reason);
            }
        });

        handleIntent(getIntent());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST_CODE && fileUploadCallback != null) {
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileUploadCallback.onReceiveValue(results);
            fileUploadCallback = null;
        }
    }

    private void showOverflowMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, "Forward").setEnabled(webView.canGoForward());
        popup.getMenu().add(0, 2, 1, "Reload");
        popup.getMenu().add(0, 3, 2, desktopMode ? "Mobile version" : "Desktop version");

        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                if (webView.canGoForward()) webView.goForward();
                return true;
            } else if (id == 2) {
                webView.reload();
                return true;
            } else if (id == 3) {
                toggleDesktopMode();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void toggleDesktopMode() {
        desktopMode = !desktopMode;
        WebSettings settings = webView.getSettings();
        settings.setUserAgentString(desktopMode ? DESKTOP_USER_AGENT : defaultUserAgent);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        Toast.makeText(
                this,
                desktopMode ? "Desktop version enabled" : "Mobile version enabled",
                Toast.LENGTH_SHORT
        ).show();

        if (currentUrl != null && !currentUrl.isEmpty() && !currentUrl.startsWith("data:text/html")) {
            webView.reload();
        }
    }

    private void showBlockedPage(String url) {
        if (progressBar != null) progressBar.setVisibility(View.GONE);
        String safeUrl = escapeHtml(url);
        String html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{font-family:sans-serif;background:#111318;color:#eef1f6;padding:32px;text-align:center;}"
                + ".card{max-width:440px;margin:40px auto;background:#1b1f27;border-radius:14px;padding:24px;border:1px solid #2e3542;}"
                + "h2{margin:0 0 10px;color:#ff6b6b;}p{color:#b8c0cc;word-break:break-word;}</style></head>"
                + "<body><div class='card'><h2>Blocked Link</h2>"
                + "<p>This URL matches your blacklist rules:</p><p><code>" + safeUrl + "</code></p>"
                + "</div></body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    }

    private void showErrorPage(String url, String reason) {
        String safeUrl = escapeHtml(url);
        String safeReason = escapeHtml(reason);
        String html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{font-family:sans-serif;background:#111318;color:#eef1f6;padding:32px;text-align:center;}"
                + ".card{max-width:440px;margin:40px auto;background:#1b1f27;border-radius:14px;padding:24px;border:1px solid #2e3542;}"
                + "h2{margin:0 0 10px;color:#ffd166;}p{color:#b8c0cc;word-break:break-word;}"
                + "button{margin-top:16px;padding:10px 18px;border:0;border-radius:8px;background:#4ea8de;color:#0b1017;font-weight:bold;}</style></head>"
                + "<body><div class='card'><h2>Page Failed to Load</h2>"
                + "<p>" + safeReason + "</p><p><code>" + safeUrl + "</code></p>"
                + "<button onclick='location.reload()'>Retry</button></div></body></html>";
        webView.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null);
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private void updateTitle(String url) {
        currentUrl = url;
        if (titleView != null) {
            titleView.setText(url);
        }
    }

    private void copyUrlToClipboard() {
        if (currentUrl == null || currentUrl.isEmpty()) return;

        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("URL", currentUrl);
        clipboard.setPrimaryClip(clip);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private boolean isBlacklisted(String url) {
        url = url.toLowerCase();
        String urlBeforeQuery = url.split("\\?")[0];
        for (String black : blacklistAny) {
            black = black.toLowerCase();
            if (!black.isEmpty() && urlBeforeQuery.contains(black)) {
                return true;
            }
        }
        for (String prefix : blacklistPrefixes) {
            for (String blackStart : blacklistStart) {
                boolean whitelisted = false;
                for (String whiteStart : whitelistStart) {
                    String white = (prefix + whiteStart).toLowerCase();
                    if (url.startsWith(white)) {
                        whitelisted = true;
                        break;
                    }
                }
                if (whitelisted) continue;
                String black = (prefix + blackStart).toLowerCase();
                if (url.startsWith(black)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void handleIntent(Intent intent) {
        Uri data = intent.getData();
        if (data != null) {
            String urlStr = data.toString();
            if (isBlacklisted(urlStr)) {
                showBlockedPage(urlStr);
                return;
            }
            webView.loadUrl(urlStr);
        } else {
            webView.loadUrl("https://example.com");
        }
    }

    @SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
