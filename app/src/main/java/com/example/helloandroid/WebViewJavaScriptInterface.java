package com.example.helloandroid;

import android.app.Activity;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.widget.Toast;

import com.example.helloandroid.api.RetrofitAPI;
import com.example.helloandroid.security.HmacUtil;
import com.example.helloandroid.storage.StorageUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import ru.rustore.sdk.billingclient.RuStoreBillingClient;
import ru.rustore.sdk.billingclient.RuStoreBillingClientFactory;
import ru.rustore.sdk.billingclient.model.purchase.PaymentResult;
import ru.rustore.sdk.billingclient.usecase.PurchasesUseCase;
import ru.rustore.sdk.review.RuStoreReviewManager;
import ru.rustore.sdk.review.RuStoreReviewManagerFactory;
import ru.rustore.sdk.review.model.ReviewInfo;

/*
 * JavaScript Interface. Web code can access methods in here
 * (as long as they have the @JavascriptInterface annotation)
 */
public class WebViewJavaScriptInterface{
    private static final String TAG = "RuStoreBillingClient";
    private final Activity activity;
    private final StartupTiming startupTiming;

    @JavascriptInterface
    public String getStartupTiming() {
        return startupTiming.take();
    }

    RuStoreBillingClient billingClient;

    private RuStoreReviewManager reviewManager;
    private ReviewInfo reviewInfo = null;

    /*
     * Need a reference to the context in order to sent a post message
     */
    WebViewJavaScriptInterface(Activity activity, StartupTiming startupTiming) {
        final String consoleApplicationId = "5670079";
        final String deeplinkScheme = "zazer.mobi";

        final boolean debugLogs = false;

        this.activity = activity;
        this.startupTiming = startupTiming;

        billingClient = RuStoreBillingClientFactory.INSTANCE.create(
                activity.getApplicationContext(),
                consoleApplicationId,
                deeplinkScheme
                );

        List<Map<String, String>> failRequests = StorageUtil.getSavedQueries(activity.getApplicationContext());
        for (Map<String, String> failRequest : failRequests) {
            postRequest(Constants.GAME_URL, failRequest.get("productId"), failRequest.get("playerId"),
                    failRequest.get("invoiceId"), failRequest.get("purchaseId"));
        }

        reviewManager = RuStoreReviewManagerFactory.INSTANCE.create(activity.getApplicationContext());
    }

    /*
     * This method can be called from Android. @JavascriptInterface
     * required after SDK version 17.
     */
    @JavascriptInterface
    public void makeToast(String message, boolean lengthLong){
        android.util.Log.d("WebView", message);
    }
    @JavascriptInterface
    public void initiatePayment(String productId, String playerId) {
        PurchasesUseCase purchasesUseCase = billingClient.getPurchases();
        purchasesUseCase.purchaseProduct(productId)
                .addOnSuccessListener(result ->{
                    if (result instanceof PaymentResult.Success) {
                        confirmPurchase((PaymentResult.Success) result, playerId);
                    }
                })
                .addOnFailureListener(throwable -> {
                    Log.i("ERROR", throwable.getLocalizedMessage());
                    Toast.makeText(activity.getApplicationContext(),
                            "Покупка отменена или не удалась", Toast.LENGTH_SHORT).show();
                });
    }

    @JavascriptInterface
    public boolean isWebView() {
        return true;
    }

    @JavascriptInterface
    public void initRateApp() {
        if (reviewInfo != null) return;

        reviewManager.requestReviewFlow()
                .addOnSuccessListener(reviewInfo -> {
                    Log.i("requestReviewFlow", reviewInfo.toString());
                    this.reviewInfo = reviewInfo;
                    reviewManager.launchReviewFlow(reviewInfo)
                            .addOnSuccessListener(unit -> Log.w("ReviewFlow", "Review Flow started UNIT: " + unit.toString()))
                            .addOnFailureListener(throwable -> Log.e("launchReviewFlow", "Review Flow error" + throwable));
                })
                .addOnFailureListener(throwable -> {
                    Log.w("requestReviewFlow", throwable.toString());
                });
    }

    private void confirmPurchase(PaymentResult.Success purchase, String playerId) {
        // The server checks the invoice while it is still unpaid-confirmed. confirmPurchase
        // (RuStore consume) runs only after the server has granted the goods.
        postRequest(Constants.GAME_URL, purchase.getProductId(), playerId,
                purchase.getInvoiceId(), purchase.getPurchaseId());
    }

    private void postRequest(String url, String productId, String playerId, String invoiceId, String purchaseId) {
        if (productId == null || playerId == null || invoiceId == null) {
            return;
        }
        String signature = HmacUtil.generateSignature(productId + playerId + invoiceId);

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(url)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        RetrofitAPI retrofitAPI = retrofit.create(RetrofitAPI.class);

        Call call = retrofitAPI.createPost(signature, productId, playerId, invoiceId);

        call.enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (!response.isSuccessful()) {
                    savePending(productId, playerId, invoiceId, purchaseId);
                    Log.e("BILLING", "Server refused purchase: " + response.code());
                    return;
                }
                Map<String, String> params = pending(productId, playerId, invoiceId, purchaseId);
                StorageUtil.removeQuery(activity.getApplicationContext(), params);
                if (purchaseId != null && !purchaseId.isEmpty()) {
                    billingClient.getPurchases().confirmPurchase(purchaseId)
                            .addOnFailureListener(throwable ->
                                    Log.e("BILLING", "confirmPurchase failed: " + throwable.getLocalizedMessage()));
                }
                Log.i("BILLING", "Success buy");
            }

            @Override
            public void onFailure(Call<Void> call, Throwable throwable) {
                savePending(productId, playerId, invoiceId, purchaseId);
                Log.i("ERROR", throwable.getLocalizedMessage());
                Toast.makeText(activity.getApplicationContext(),
                        "Ошибка при подтверждении покупки: " + throwable.getLocalizedMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void savePending(String productId, String playerId, String invoiceId, String purchaseId) {
        StorageUtil.saveRequest(activity.getApplicationContext(), pending(productId, playerId, invoiceId, purchaseId));
    }

    private static Map<String, String> pending(String productId, String playerId, String invoiceId, String purchaseId) {
        Map<String, String> params = new HashMap<>();
        params.put("productId", productId);
        params.put("playerId", playerId);
        params.put("invoiceId", invoiceId);
        if (purchaseId != null) {
            params.put("purchaseId", purchaseId);
        }
        return params;
    }
}
