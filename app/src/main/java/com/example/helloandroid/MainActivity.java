package com.example.helloandroid;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;

import io.appmetrica.analytics.AppMetrica;
import io.appmetrica.analytics.AppMetricaConfig;
import ru.rustore.sdk.pay.IntentInteractor;
import ru.rustore.sdk.pay.RuStorePayClient;
import ru.rustore.sdk.pay.model.SdkTheme;

public class MainActivity extends AppCompatActivity {
    private static final String API_KEY = "58cceae9-e3aa-4099-b49b-3fab2c8a5b7f";
    private IntentInteractor intentInteractor;

    private final StartupTiming startupTiming = new StartupTiming();
    private WebView webView = null;
    private LinearLayout noInternetLayout;
    private Button retryButton;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (savedInstanceState == null) startupTiming.start(SystemClock.elapsedRealtime());
        super.onCreate(savedInstanceState);

        intentInteractor = RuStorePayClient.Companion.getInstance().getIntentInteractor();

        if (savedInstanceState == null) {
            intentInteractor.proceedIntent(getIntent(), SdkTheme.LIGHT);
        }

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        setContentView(R.layout.activity_main);

        this.webView = findViewById(R.id.webview);
        noInternetLayout = findViewById(R.id.no_internet_layout);
        retryButton = findViewById(R.id.btn_retry);

        View rootView = findViewById(R.id.root_layout);
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout()
                            | WindowInsetsCompat.Type.ime()
            );
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        WebSettings webSettings = webView.getSettings();
        webSettings.setJavaScriptEnabled(true);

        WebViewClientImpl webViewClient = new WebViewClientImpl(this);
        webView.setWebViewClient(webViewClient);

        retryButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                checkConnectionAndLoad();
            }
        });

        // Initializing the AppMetrica SDK.
        AppMetricaConfig config = AppMetricaConfig.newConfigBuilder(API_KEY).build();
        AppMetrica.activate(this, config);
        AppMetrica.enableActivityAutoTracking(getApplication());

        webView.getSettings().setJavaScriptEnabled(true);
        AppMetrica.initWebViewReporting(webView);
        webView.addJavascriptInterface(new WebViewJavaScriptInterface(this, webView, startupTiming), "app");
        checkConnectionAndLoad();

        boolean isFirstRun = PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("first_run", true);

        if (isFirstRun) {
            AppMetrica.reportEvent("first_launch");
            PreferenceManager.getDefaultSharedPreferences(this)
                    .edit().putBoolean("first_run", false).apply();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if ((keyCode == KeyEvent.KEYCODE_BACK) && this.webView.canGoBack()) {
            this.webView.goBack();
            return true;
        }

        return super.onKeyDown(keyCode, event);
    }
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        intentInteractor.proceedIntent(intent, SdkTheme.LIGHT);
    }
    private void checkConnectionAndLoad() {
        if (isConnected()) {
            webView.setVisibility(View.VISIBLE);
            noInternetLayout.setVisibility(View.GONE);
            startupTiming.beforeLoad(SystemClock.elapsedRealtime());
            webView.loadUrl(Constants.GAME_URL);
        } else {
            // Exclude the time spent waiting for a retry tap.
            startupTiming.cancel();
            webView.setVisibility(View.GONE);
            noInternetLayout.setVisibility(View.VISIBLE);
        }
    }

    private boolean isConnected() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            Network network = cm.getActiveNetwork();
            if (network != null) {
                NetworkCapabilities capabilities = cm.getNetworkCapabilities(network);
                return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
        }
        return false;
    }
}
